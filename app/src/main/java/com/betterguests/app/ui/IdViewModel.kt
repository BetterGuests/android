package com.betterguests.app.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.ApiException
import com.betterguests.app.data.IdDocument
import com.betterguests.app.data.IdOpening
import com.betterguests.app.data.IdSession
import com.betterguests.app.data.IdSide
import com.betterguests.app.data.IdStep
import com.betterguests.app.data.IdTerm
import com.betterguests.app.data.IdentityGateway
import com.betterguests.app.data.idIssuers
import com.betterguests.app.data.idOpening
import com.betterguests.app.data.idPhotoTips
import com.betterguests.app.data.idSides
import com.betterguests.app.data.idSteps
import com.betterguests.app.data.idTermsFor
import com.betterguests.app.data.nextOpenStep
import com.betterguests.app.data.passportOnly
import com.betterguests.app.data.readsBarcode
import com.betterguests.app.data.readyToSend
import com.betterguests.app.data.toastMessage
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_EDGE = 2560
private const val MAX_BYTES = 10 shl 20
private const val JPEG_QUALITY = 86

enum class IdPhase { Loading, Disclosure, Capture, Result, AlreadyVerified }

data class IdUiState(
    val phase: IdPhase = IdPhase.Loading,
    val policyVersion: String? = null,
    val termsFailure: String? = null,
    val session: IdSession? = null,
    val replacing: Boolean = false,
    val busy: Boolean = false,
    val uploading: IdSide? = null,
    val previews: Map<IdSide, Bitmap> = emptyMap(),
    val tips: Map<IdSide, List<String>> = emptyMap(),
    val consented: Boolean = false,
    val message: String? = null,
    val kind: IdDocument = IdDocument.DriversLicense,
    val issuer: String = "",
    val skipBarcode: Boolean = false,
    val wanted: IdStep = IdStep.Kind,
) {
    val document: IdDocument get() = session?.document ?: kind
    val locked: Boolean get() = session?.document != null
    val askIssuer: Boolean get() = document.needsIssuer
    val frontOnly: Boolean get() = askIssuer && !readsBarcode(issuer, skipBarcode)
    val needsPassport: Boolean get() = askIssuer && passportOnly(issuer)
    val issuerBlocks: Boolean get() = askIssuer && (issuer.isEmpty() || needsPassport)
    val issuerName: String get() = idIssuers.firstOrNull { it.first == issuer }?.second.orEmpty()
    val sides: List<IdSide> get() = idSides(document, session?.selfieRequired == true, frontOnly)
    val steps: List<IdStep> get() = idSteps(askIssuer, sides)
    val terms: List<IdTerm>? get() = policyVersion?.let(::idTermsFor)
    val ready: Boolean get() = session?.let { readyToSend(it, frontOnly) } == true && !issuerBlocks

    val step: IdStep
        get() = when {
            issuerBlocks && wanted != IdStep.Kind -> IdStep.Issuer
            wanted in steps -> wanted
            else -> IdStep.Review
        }

    val previous: IdStep?
        get() = steps.getOrNull(steps.indexOf(step) - 1)?.takeUnless { locked && it == IdStep.Kind }
}

private fun jpegOf(photo: Bitmap): ByteArray? {
    val scale = min(1f, MAX_EDGE.toFloat() / max(photo.width, photo.height))
    val fitted = if (scale == 1f) {
        photo
    } else {
        Bitmap.createScaledBitmap(photo, (photo.width * scale).roundToInt(), (photo.height * scale).roundToInt(), true)
    }
    val bytes = ByteArrayOutputStream()
    fitted.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bytes)
    return bytes.toByteArray().takeIf { it.size <= MAX_BYTES }
}

private fun reason(failure: IOException, fallback: String): String {
    val refusal = failure as? ApiException ?: return fallback
    if (refusal.status == ApiException.UNREACHABLE) return toastMessage(failure)
    val explained = refusal.status in HttpURLConnection.HTTP_BAD_REQUEST until HttpURLConnection.HTTP_INTERNAL_ERROR
    return refusal.message?.takeIf { explained && it.isNotEmpty() } ?: fallback
}

private suspend fun <T> attempt(request: suspend () -> T): T? = try {
    request()
} catch (_: IOException) {
    null
}

class IdViewModel(private val identity: IdentityGateway, private val updating: Boolean) : ViewModel() {
    private val mutableState = MutableStateFlow(IdUiState())
    val state: StateFlow<IdUiState> = mutableState

    private val current: IdUiState get() = mutableState.value

    init {
        load()
    }

    private fun change(edit: (IdUiState) -> IdUiState) = mutableState.update(edit)

    fun load() {
        mutableState.value = IdUiState()
        viewModelScope.launch {
            val standing = attempt { identity.standing() }
            val latest = attempt { identity.latest() }
            change { it.copy(replacing = updating && standing?.verified == true) }
            when (val opening = idOpening(standing, latest, updating)) {
                IdOpening.Leave -> change { it.copy(phase = IdPhase.AlreadyVerified) }
                is IdOpening.Result -> change { it.copy(session = opening.session, phase = IdPhase.Result) }
                IdOpening.Disclosure -> showDisclosure()
            }
        }
    }

    private suspend fun showDisclosure(message: String? = null) {
        var policy: String? = null
        val failure = try {
            val requirements = identity.requirements()
            policy = requirements.policyVersion
            when {
                requirements.askState -> "This ID check isn’t available in the app right now."
                idTermsFor(requirements.policyVersion) == null -> "Update the app to see the latest ID check terms."
                else -> null
            }
        } catch (error: IOException) {
            toastMessage(error)
        }
        change {
            it.copy(
                phase = IdPhase.Disclosure,
                policyVersion = policy,
                termsFailure = failure,
                consented = false,
                message = message,
            )
        }
    }

    fun consent(agreed: Boolean) = change { it.copy(consented = agreed) }

    fun start() {
        val policy = current.policyVersion ?: return
        if (!current.consented || current.busy) return
        change { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                apply(identity.start(policy))
                change { it.copy(phase = IdPhase.Capture, wanted = IdStep.Kind) }
            } catch (error: IOException) {
                val latest = attempt { identity.requirements() }
                if (latest != null && latest.policyVersion != policy) {
                    showDisclosure("The ID check terms changed. Review them again.")
                } else {
                    change { it.copy(message = reason(error, "We couldn’t start the check. Try again.")) }
                }
            } finally {
                change { it.copy(busy = false) }
            }
        }
    }

    fun go(step: IdStep) = change { it.copy(wanted = step, message = null) }

    fun goBack() {
        current.previous?.let(::go)
    }

    fun advance() = go(nextOpenStep(current.sides, current.session?.uploaded.orEmpty()))

    fun chooseKind(kind: IdDocument) = change {
        it.copy(kind = kind, issuer = if (kind.needsIssuer) it.issuer else "")
    }

    fun chooseIssuer(code: String) = change { it.copy(issuer = code) }

    fun skipBarcode(skip: Boolean) = change { it.copy(skipBarcode = skip) }

    fun usePassport() {
        change { it.copy(kind = IdDocument.Passport, issuer = "") }
        go(IdStep.Photo(IdSide.Passport))
    }

    fun report(message: String) = change { it.copy(message = message) }

    fun messageShown() = change { it.copy(message = null) }

    fun upload(photo: Bitmap, side: IdSide) {
        val session = current.session ?: return
        if (current.uploading != null) return
        change { it.copy(uploading = side, message = null) }
        viewModelScope.launch {
            try {
                val jpeg = withContext(Dispatchers.Default) { jpegOf(photo) }
                if (jpeg == null) {
                    report("That photo is too large. Take another.")
                    return@launch
                }
                val snapshot = current
                val result = identity.upload(
                    session.id,
                    snapshot.document,
                    side,
                    if (snapshot.askIssuer) snapshot.issuer else "",
                    snapshot.skipBarcode,
                    jpeg,
                )
                change {
                    it.copy(
                        previews = it.previews + (side to photo),
                        tips = it.tips + (side to idPhotoTips(result.problems, side)),
                    )
                }
                apply(result.session)
                advance()
            } catch (error: IOException) {
                report(reason(error, "We couldn’t send that photo. Try again."))
            } finally {
                change { it.copy(uploading = null) }
            }
        }
    }

    fun send() {
        val session = current.session ?: return
        if (current.busy) return
        change { it.copy(busy = true, message = null) }
        val issuer = if (current.askIssuer) current.issuer else ""
        val skip = current.skipBarcode
        viewModelScope.launch {
            try {
                apply(identity.submit(session.id, issuer, skip))
            } catch (error: IOException) {
                val found = attempt { identity.status(session.id) }
                if (found?.state?.isBeingChecked == true) {
                    apply(found)
                } else {
                    report(reason(error, "We couldn’t send your ID. Try again."))
                }
            } finally {
                change { it.copy(busy = false) }
            }
        }
    }

    fun cancel(onCancelled: () -> Unit) {
        val session = current.session ?: return
        if (current.busy) return
        change { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                apply(identity.cancel(session.id))
                onCancelled()
            } catch (error: IOException) {
                report(reason(error, "We couldn’t cancel the check. Try again."))
            } finally {
                change { it.copy(busy = false) }
            }
        }
    }

    suspend fun refreshResult() {
        val id = current.session?.id?.takeIf { it.isNotEmpty() } ?: return
        attempt { identity.status(id) }?.let(::apply)
    }

    private fun apply(session: IdSession) = change {
        val updated = it.copy(session = session, kind = session.document ?: it.kind)
        if (session.state.isCapturing) {
            updated
        } else {
            updated.copy(phase = IdPhase.Result, previews = emptyMap(), tips = emptyMap())
        }
    }
}
