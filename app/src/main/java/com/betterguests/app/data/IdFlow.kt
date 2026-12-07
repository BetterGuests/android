package com.betterguests.app.data

sealed interface IdStep {
    data object Kind : IdStep

    data object Issuer : IdStep

    data object Review : IdStep

    data class Photo(val side: IdSide) : IdStep
}

sealed interface IdOpening {
    data object Leave : IdOpening

    data object Disclosure : IdOpening

    data class Result(val session: IdSession) : IdOpening
}

private val passportOnlyIssuers = setOf("NH", "RI")
private val noBarcodeIssuers = setOf("NE", "NH", "OR", "RI", "TX", "VA")

fun idOpening(standing: IdStanding?, latest: IdSession?, updating: Boolean): IdOpening {
    if (standing != null && standing.verified && standing.status != "needs_review" && !updating) return IdOpening.Leave
    if (latest != null && latest.state.isBeingChecked) return IdOpening.Result(latest)
    val lapsed = standing?.verified == false
    if (latest != null && latest.state == IdState.Verified && !lapsed && !updating) return IdOpening.Result(latest)
    return IdOpening.Disclosure
}

fun idSides(document: IdDocument, selfieRequired: Boolean = false, frontOnly: Boolean = false): List<IdSide> {
    val pages = when {
        document == IdDocument.Passport -> listOf(IdSide.Passport)
        frontOnly -> listOf(IdSide.Front)
        else -> listOf(IdSide.Front, IdSide.Back)
    }
    return if (selfieRequired) pages + IdSide.Selfie else pages
}

fun passportOnly(issuer: String): Boolean = issuer in passportOnlyIssuers

fun readsBarcode(issuer: String, skip: Boolean): Boolean = !skip && issuer !in noBarcodeIssuers

fun readyToSend(session: IdSession, frontOnly: Boolean = false): Boolean {
    val document = session.document ?: return false
    return session.uploaded.containsAll(idSides(document, session.selfieRequired, frontOnly))
}

fun idSteps(askIssuer: Boolean, sides: List<IdSide>): List<IdStep> =
    listOfNotNull(IdStep.Kind, IdStep.Issuer.takeIf { askIssuer }) + sides.map(IdStep::Photo) + IdStep.Review

fun nextOpenStep(sides: List<IdSide>, uploaded: List<IdSide>): IdStep =
    sides.firstOrNull { it !in uploaded }?.let(IdStep::Photo) ?: IdStep.Review

fun idPhotoTips(problems: List<String>, side: IdSide): List<String> = problems.mapNotNull { problem ->
    val selfie = side == IdSide.Selfie
    when (problem) {
        "blurry" -> if (selfie) {
            "It looks a little blurry. Hold still and try again."
        } else {
            "It looks a little blurry. Hold still or tap to focus."
        }
        "glare" -> if (selfie) {
            "There’s glare. Turn away from the bright light."
        } else {
            "There’s glare. Tilt the ID away from the light."
        }
        "too_dark" -> "It’s a bit dark. Try somewhere brighter."
        else -> null
    }
}

val idDecisionCopy = mapOf(
    "unreadable" to "We couldn’t read your ID clearly.",
    "expired" to "That ID has expired.",
    "mismatch" to "The details on the ID didn’t match each other.",
    "suspected_tampering" to "We couldn’t accept that ID.",
    "unsupported_document" to "We can’t accept that type of document yet.",
    "review_window_closed" to "We didn’t review your photos in time, so we deleted them.",
    "revoked_by_team" to "Our team withdrew this check.",
)

val idIssuers: List<Pair<String, String>> = listOf(
    "AL" to "Alabama",
    "AK" to "Alaska",
    "AZ" to "Arizona",
    "AR" to "Arkansas",
    "CA" to "California",
    "CO" to "Colorado",
    "CT" to "Connecticut",
    "DE" to "Delaware",
    "DC" to "District of Columbia",
    "FL" to "Florida",
    "GA" to "Georgia",
    "HI" to "Hawaii",
    "ID" to "Idaho",
    "IL" to "Illinois",
    "IN" to "Indiana",
    "IA" to "Iowa",
    "KS" to "Kansas",
    "KY" to "Kentucky",
    "LA" to "Louisiana",
    "ME" to "Maine",
    "MD" to "Maryland",
    "MA" to "Massachusetts",
    "MI" to "Michigan",
    "MN" to "Minnesota",
    "MS" to "Mississippi",
    "MO" to "Missouri",
    "MT" to "Montana",
    "NE" to "Nebraska",
    "NV" to "Nevada",
    "NH" to "New Hampshire",
    "NJ" to "New Jersey",
    "NM" to "New Mexico",
    "NY" to "New York",
    "NC" to "North Carolina",
    "ND" to "North Dakota",
    "OH" to "Ohio",
    "OK" to "Oklahoma",
    "OR" to "Oregon",
    "PA" to "Pennsylvania",
    "RI" to "Rhode Island",
    "SC" to "South Carolina",
    "SD" to "South Dakota",
    "TN" to "Tennessee",
    "TX" to "Texas",
    "UT" to "Utah",
    "VT" to "Vermont",
    "VA" to "Virginia",
    "WA" to "Washington",
    "WV" to "West Virginia",
    "WI" to "Wisconsin",
    "WY" to "Wyoming",
    "PR" to "Puerto Rico",
    "GU" to "Guam",
    "VI" to "U.S. Virgin Islands",
    "AS" to "American Samoa",
    "MP" to "Northern Mariana Islands",
    "AB" to "Alberta (Canada)",
    "BC" to "British Columbia (Canada)",
    "MB" to "Manitoba (Canada)",
    "NB" to "New Brunswick (Canada)",
    "NL" to "Newfoundland and Labrador (Canada)",
    "NS" to "Nova Scotia (Canada)",
    "ON" to "Ontario (Canada)",
    "PE" to "Prince Edward Island (Canada)",
    "QC" to "Quebec (Canada)",
    "SK" to "Saskatchewan (Canada)",
    "NT" to "Northwest Territories (Canada)",
    "NU" to "Nunavut (Canada)",
    "YT" to "Yukon (Canada)",
)
