package com.betterguests.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.betterguests.app.data.ID_CONSENT_LABEL
import com.betterguests.app.data.IdDocument
import com.betterguests.app.data.IdSide
import com.betterguests.app.data.IdState
import com.betterguests.app.data.IdStep
import com.betterguests.app.data.idAspect
import com.betterguests.app.data.idDecisionCopy
import com.betterguests.app.data.idIssuers
import com.betterguests.app.data.readsBarcode
import com.betterguests.ui.BG
import com.betterguests.ui.BGBanner
import com.betterguests.ui.BGBannerTone
import com.betterguests.ui.BGBrandLoader
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCheckMark
import com.betterguests.ui.BGCheckbox
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGRow
import com.betterguests.ui.BGTopBar
import com.betterguests.ui.BGVerifiedStamp
import java.io.IOException
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REVIEW_POLL_MS = 5_000L
private const val PICKED_MAX_EDGE = 2560

@Composable
fun IdScreen(model: IdViewModel, onClose: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val capturing = state.phase == IdPhase.Capture
    val back = {
        if (capturing && state.previous != null) model.goBack() else onClose()
    }
    BackHandler(onBack = back)
    LaunchedEffect(state.phase) {
        if (state.phase == IdPhase.AlreadyVerified) onClose()
    }
    val title = when {
        capturing -> when (val step = state.step) {
            is IdStep.Photo -> step.side.title
            IdStep.Kind -> "Choose your ID"
            IdStep.Issuer -> "Where was it issued?"
            IdStep.Review -> "Check and send"
        }
        state.replacing -> "Update your ID"
        else -> "Verify your ID"
    }

    Column(Modifier.fillMaxSize().background(BG.colors.ground).safeDrawingPadding()) {
        BGTopBar(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            title = title,
            heading = true,
            onBack = back,
            close = !capturing || state.previous == null,
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.phase) {
                IdPhase.Loading, IdPhase.AlreadyVerified -> BGBrandLoader(Modifier.align(Alignment.CenterHorizontally))
                IdPhase.Disclosure -> Terms(state, model)
                IdPhase.Capture -> Capture(state, model, onClose)
                IdPhase.Result -> Outcome(state, model, onClose)
            }
        }
    }
    if (capturing) {
        OneShotErrorToast(state.message, model::messageShown)
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = type(14.sp, BG.colors.ink2, lineHeight = 20.sp))
}

@Composable
private fun Heading(text: String) {
    Text(text, style = type(22.sp, weight = FontWeight.Medium), modifier = Modifier.semantics { heading() })
}

@Composable
private fun ColumnScope.Terms(state: IdUiState, model: IdViewModel) {
    val failure = state.termsFailure
    val terms = state.terms
    if (failure != null || terms == null) {
        failure?.let { BGBanner(tone = BGBannerTone.Error, message = it) }
        BGButton("Try again", model::load, variant = BGButtonVariant.Secondary, fullWidth = true)
        return
    }
    Heading("Before you start")
    if (state.replacing) Muted("Your current ID stays verified during review.")
    terms.forEach { term ->
        Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(term.heading, style = type(15.sp, weight = FontWeight.SemiBold))
            Text(term.body, style = type(15.sp, BG.colors.ink2, lineHeight = 22.sp))
        }
    }
    BGDivider()
    BGCheckbox(state.consented, model::consent) { Text(ID_CONSENT_LABEL, style = type(15.sp)) }
    state.message?.let { BGBanner(tone = BGBannerTone.Error, message = it) }
    BGButton(
        "Continue",
        model::start,
        variant = BGButtonVariant.Accent,
        enabled = state.consented,
        loading = state.busy,
        fullWidth = true,
    )
    Muted("Agreeing here is separate from our Terms. You can cancel at any time before sending.")
}

@Composable
private fun ColumnScope.Capture(state: IdUiState, model: IdViewModel, onCancelled: () -> Unit) {
    Muted("Step ${state.steps.indexOf(state.step) + 1} of ${state.steps.size}")
    when (val step = state.step) {
        IdStep.Kind -> Kind(state, model)
        IdStep.Issuer -> Issuer(state, model)
        is IdStep.Photo -> Shot(state, model, step.side)
        IdStep.Review -> Review(state, model, onCancelled)
    }
}

@Composable
private fun Kind(state: IdUiState, model: IdViewModel) {
    Text("Which ID are you using?", style = type(16.sp, weight = FontWeight.SemiBold))
    IdDocument.entries.forEach { kind ->
        BGRow(
            kind.label,
            onClick = { model.chooseKind(kind) },
            enabled = !state.locked,
            trailing = { BGCheckMark(state.document == kind) },
        )
    }
    BGButton(
        "Continue",
        { if (state.askIssuer) model.go(IdStep.Issuer) else model.advance() },
        variant = BGButtonVariant.Accent,
        fullWidth = true,
    )
}

@Composable
private fun Issuer(state: IdUiState, model: IdViewModel) {
    var choosing by remember { mutableStateOf(false) }
    Text("State that issued it", style = type(15.sp, weight = FontWeight.SemiBold))
    Box {
        Box(
            Modifier
                .fillMaxWidth()
                .liftedCard(RoundedCornerShape(BGRadius.chip))
                .clickable(role = Role.DropdownList) { choosing = true }
                .padding(16.dp),
        ) {
            Text(state.issuerName.ifEmpty { "Choose a state" }, style = type(16.sp))
        }
        DropdownMenu(choosing, { choosing = false }, Modifier.heightIn(max = 360.dp)) {
            idIssuers.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name, style = type(16.sp)) },
                    onClick = {
                        model.chooseIssuer(code)
                        choosing = false
                    },
                )
            }
        }
    }
    if (state.needsPassport) {
        BGBanner(title = "Use your passport", message = "${state.issuerName} law limits recording driver’s licenses.")
        if (!state.locked) {
            BGButton("Switch to passport", model::usePassport, variant = BGButtonVariant.Accent, fullWidth = true)
        }
        return
    }
    if (state.issuer.isNotEmpty()) {
        if (readsBarcode(state.issuer, skip = false)) {
            BGCheckbox(state.skipBarcode, model::skipBarcode) {
                Text("Don’t read my barcode. Review the front instead.", style = type(15.sp))
            }
        } else {
            Muted("Front only. We don’t read ${state.issuerName} barcodes.")
        }
    }
    BGButton(
        "Continue",
        model::advance,
        variant = BGButtonVariant.Accent,
        enabled = !state.issuerBlocks,
        fullWidth = true,
    )
}

@Composable
private fun Shot(state: IdUiState, model: IdViewModel, side: IdSide) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var camera by rememberSaveable(side) { mutableStateOf(false) }
    val added = state.session?.uploaded?.contains(side) == true
    val sending = state.uploading == side
    val library = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            val photo = withContext(Dispatchers.IO) { openPhoto(context, picked) }
            if (photo == null) model.report("We couldn’t open that photo. Try another.") else model.upload(photo, side)
        }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(max(idAspect(side), 1f))
            .clip(RoundedCornerShape(BGRadius.card))
            .background(BG.colors.sand),
        contentAlignment = Alignment.Center,
    ) {
        val preview = state.previews[side]
        if (preview != null) {
            Image(
                preview.asImageBitmap(),
                "Your ${side.label.lowercase()} photo",
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else {
            BGIcon(BGGlyph.IdScan, size = 56.dp, color = BG.colors.sandInk)
        }
    }
    Muted(if (added) "Added" else side.hint)
    state.tips[side].orEmpty().forEach { tip ->
        Text(tip, style = type(14.sp, BG.colors.error, FontWeight.Medium))
    }
    if (added) {
        BGButton("Continue", model::advance, variant = BGButtonVariant.Accent, fullWidth = true)
    }
    BGButton(
        when {
            added -> "Retake"
            side == IdSide.Selfie -> "Take selfie"
            else -> "Take photo"
        },
        { camera = true },
        variant = if (added) BGButtonVariant.Secondary else BGButtonVariant.Accent,
        enabled = state.uploading == null,
        loading = sending,
        fullWidth = true,
    )
    BGButton(
        "Choose a photo instead",
        { library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        variant = BGButtonVariant.Ghost,
        size = BGButtonSize.Md,
        enabled = state.uploading == null,
        fullWidth = true,
    )

    if (camera) {
        Dialog(
            onDismissRequest = { camera = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            IdCamera(side, onClose = { camera = false }) { photo ->
                camera = false
                model.upload(photo, side)
            }
        }
    }
}

@Composable
private fun Review(state: IdUiState, model: IdViewModel, onCancelled: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    state.sides.forEach { side ->
        val added = state.session?.uploaded?.contains(side) == true
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            state.previews[side]?.let {
                Image(
                    it.asImageBitmap(),
                    null,
                    Modifier.size(width = 64.dp, height = 44.dp).clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(Modifier.weight(1f)) {
                Text(side.label, style = type(15.sp, weight = FontWeight.SemiBold))
                Text(
                    if (added) "Added" else "Needed",
                    style = type(13.sp, if (added) BG.colors.ink2 else BG.colors.error),
                )
            }
            BGButton(
                if (added) "Retake" else "Add",
                { model.go(IdStep.Photo(side)) },
                variant = BGButtonVariant.Ghost,
                size = BGButtonSize.Sm,
                enabled = !state.busy,
            )
        }
        BGDivider()
    }
    BGButton(
        "Send for review",
        model::send,
        variant = BGButtonVariant.Accent,
        enabled = state.ready,
        loading = state.busy,
        fullWidth = true,
    )
    BGButton(
        "Cancel check",
        { confirming = true },
        variant = BGButtonVariant.Ghost,
        size = BGButtonSize.Md,
        enabled = !state.busy,
        fullWidth = true,
    )
    Muted("Your photos are deleted after the check. We don’t keep your name, document number or birth date.")
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Cancel this ID check?") },
            text = { Text("Any photos you added are deleted.") },
            confirmButton = {
                TextButton({
                    confirming = false
                    model.cancel(onCancelled)
                }) { Text("Cancel check") }
            },
            dismissButton = { TextButton({ confirming = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun Outcome(state: IdUiState, model: IdViewModel, onClose: () -> Unit) {
    val session = state.session ?: return
    LaunchedEffect(session.state) {
        while (session.state.isBeingChecked) {
            delay(REVIEW_POLL_MS)
            model.refreshResult()
        }
    }
    when (session.state) {
        IdState.Verified -> {
            BGVerifiedStamp(size = 56.dp)
            Heading("ID reviewed")
            Muted("Your photos have been deleted.")
            BGButton("Continue", onClose, fullWidth = true)
        }
        IdState.ManualReview, IdState.Processing -> {
            Heading("Sent for review")
            Muted("Usually reviewed within a day.")
            if (state.replacing) Muted("Your current ID stays verified while we check.")
            BGButton("Done", onClose, variant = BGButtonVariant.Secondary, fullWidth = true)
        }
        IdState.Rejected, IdState.Revoked -> {
            Heading("ID not accepted")
            val why = idDecisionCopy[session.decisionReason] ?: "Your check wasn’t accepted."
            Muted("$why Your photos have been or will shortly be deleted.")
            if (state.replacing) Muted("Your current ID is still verified.")
            Muted("Try a clearer photo or a different ID.")
            BGButton("Try again", model::load, fullWidth = true)
            BGButton("Close", onClose, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md, fullWidth = true)
        }
        else -> {
            Heading("This check has ended")
            Muted("Any photos were deleted.")
            BGButton("Start again", model::load, fullWidth = true)
            BGButton("Close", onClose, variant = BGButtonVariant.Ghost, size = BGButtonSize.Md, fullWidth = true)
        }
    }
}

private fun openPhoto(context: Context, source: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, source)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > PICKED_MAX_EDGE) {
                decoder.setTargetSize(
                    info.size.width * PICKED_MAX_EDGE / longest,
                    info.size.height * PICKED_MAX_EDGE / longest,
                )
            }
        }
    } else {
        openRotated(context, source)
    }
} catch (_: IOException) {
    null
}

private fun openRotated(context: Context, source: Uri): Bitmap? {
    fun <T> read(use: (java.io.InputStream) -> T): T? = context.contentResolver.openInputStream(source)?.use(use)

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    read { BitmapFactory.decodeStream(it, null, bounds) }
    val sampling = BitmapFactory.Options().apply {
        inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / PICKED_MAX_EDGE)
    }
    val photo = read { BitmapFactory.decodeStream(it, null, sampling) } ?: return null
    val degrees = when (read { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return photo
    }
    return Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(degrees) }, true)
}
