package com.betterguests.app.data

import java.net.HttpURLConnection
import org.json.JSONObject

enum class IdDocument(val wire: String, val label: String) {
    DriversLicense("drivers_license", "Driver’s license"),
    StateId("state_id", "State ID"),
    Passport("passport", "Passport"),
    ;

    val needsIssuer: Boolean get() = this != Passport
}

enum class IdSide(val wire: String, val label: String, val title: String, val hint: String) {
    Front("front", "Front", "Front of your ID", "Fit the whole card inside the frame."),
    Back("back", "Back", "Back of your ID", "Make sure the barcode is sharp and not shiny."),
    Passport(
        "passport",
        "Photo page",
        "Passport photo page",
        "Include the two lines of letters and arrows at the bottom.",
    ),
    Selfie("selfie", "Selfie", "Take a selfie", "Look at the camera with your whole face inside the outline."),
}

enum class IdState(val wire: String) {
    NotStarted("not_started"),
    AwaitingDocument("awaiting_document"),
    DocumentReceived("document_received"),
    Processing("processing"),
    ManualReview("manual_review"),
    Verified("verified"),
    Rejected("rejected"),
    Expired("expired"),
    Cancelled("cancelled"),
    Revoked("revoked"),
    ;

    val isCapturing: Boolean get() = this == AwaitingDocument || this == DocumentReceived
    val isBeingChecked: Boolean get() = this == Processing || this == ManualReview
}

data class IdSession(
    val id: String = "",
    val state: IdState,
    val document: IdDocument? = null,
    val decisionReason: String = "",
    val uploaded: List<IdSide> = emptyList(),
    val selfieRequired: Boolean = false,
)

data class IdStanding(val status: String, val verified: Boolean)

data class IdRequirements(val policyVersion: String, val askState: Boolean = false)

data class IdUpload(val session: IdSession, val problems: List<String>)

fun parseIdSession(json: JSONObject): IdSession {
    val state = json.text("state").ifEmpty { IdState.NotStarted.wire }
    val sides = json.optJSONArray("sides_uploaded")
    val uploaded = if (sides == null) emptyList() else (0 until sides.length()).map { sides.optString(it) }
    return IdSession(
        id = json.text("id"),
        state = IdState.entries.firstOrNull { it.wire == state } ?: IdState.Expired,
        document = IdDocument.entries.firstOrNull { it.wire == json.text("document_type") },
        decisionReason = json.text("decision_reason"),
        uploaded = uploaded.mapNotNull { wire -> IdSide.entries.firstOrNull { it.wire == wire } },
        selfieRequired = json.optBoolean("selfie_required"),
    )
}

fun parseIdUpload(json: JSONObject): IdUpload {
    val problems = json.optJSONObject("quality")?.optJSONArray("Problems")
    return IdUpload(
        parseIdSession(json.getJSONObject("session")),
        if (problems == null) emptyList() else (0 until problems.length()).map { problems.optString(it) },
    )
}

fun idSubmitQuery(issuer: String, skipBarcode: Boolean): List<Pair<String, String>> = listOfNotNull(
    ("issuing_region" to issuer).takeIf { issuer.isNotEmpty() },
    ("barcode" to "skip").takeIf { skipBarcode },
)

private fun query(pairs: List<Pair<String, String>>): String =
    if (pairs.isEmpty()) "" else pairs.joinToString("&", "?") { "${it.first}=${encodeSegment(it.second)}" }

interface IdentityGateway {
    suspend fun standing(): IdStanding

    suspend fun requirements(): IdRequirements

    suspend fun latest(): IdSession

    suspend fun status(id: String): IdSession

    suspend fun start(policyVersion: String): IdSession

    suspend fun upload(
        sessionId: String,
        document: IdDocument,
        side: IdSide,
        issuer: String,
        skipBarcode: Boolean,
        jpeg: ByteArray,
    ): IdUpload

    suspend fun submit(id: String, issuer: String, skipBarcode: Boolean): IdSession

    suspend fun cancel(id: String): IdSession
}

private const val IDENTITY_PATH = "/api/v1/identity"

class HttpIdentityGateway(private val api: ApiClient) : IdentityGateway {
    override suspend fun standing(): IdStanding {
        val json = api.get("/api/v1/verification/status")
        return IdStanding(json.text("status"), json.optBoolean("verified"))
    }

    override suspend fun requirements(): IdRequirements = try {
        val json = api.get("$IDENTITY_PATH/requirements")
        IdRequirements(json.text("policy_version"), json.optBoolean("ask_state"))
    } catch (failure: ApiException) {
        if (failure.status != HttpURLConnection.HTTP_NOT_FOUND) throw failure
        IdRequirements(ID_POLICY_VERSION)
    }

    override suspend fun latest(): IdSession = parseIdSession(api.get("$IDENTITY_PATH/status"))

    override suspend fun status(id: String): IdSession = parseIdSession(api.get("${session(id)}/status"))

    override suspend fun start(policyVersion: String): IdSession {
        val body = JSONObject().put("consent", true).put("policy_version", policyVersion)
        return parseIdSession(api.post("$IDENTITY_PATH/sessions", body).getJSONObject("session"))
    }

    override suspend fun upload(
        sessionId: String,
        document: IdDocument,
        side: IdSide,
        issuer: String,
        skipBarcode: Boolean,
        jpeg: ByteArray,
    ): IdUpload {
        val pairs = listOf("side" to side.wire, "document_type" to document.wire) +
            idSubmitQuery(issuer, skipBarcode)
        return parseIdUpload(api.postBytes("${session(sessionId)}/upload${query(pairs)}", "image/jpeg", jpeg))
    }

    override suspend fun submit(id: String, issuer: String, skipBarcode: Boolean): IdSession =
        parseIdSession(api.post("${session(id)}/submit${query(idSubmitQuery(issuer, skipBarcode))}"))

    override suspend fun cancel(id: String): IdSession = parseIdSession(api.post("${session(id)}/cancel"))

    private fun session(id: String): String = "$IDENTITY_PATH/sessions/${encodeSegment(id)}"
}
