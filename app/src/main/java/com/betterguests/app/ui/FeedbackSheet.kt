package com.betterguests.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.AuthFailure
import com.betterguests.app.data.FEEDBACK_MESSAGE_MAX
import com.betterguests.app.data.FEEDBACK_SCREENSHOT_MAX_BYTES
import com.betterguests.app.data.FeedbackKind
import com.betterguests.app.data.FeedbackRequest
import com.betterguests.app.data.FeedbackStep
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTextField
import com.betterguests.ui.rememberBGErrorToast
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SEND_FAILED = "We could not send your feedback. Try again."
private const val PICTURE_FAILED = "That picture could not be attached. Try another one."
private const val LONGEST_SIDE_START = 1600
private const val LONGEST_SIDE_FLOOR = 400
private const val LONGEST_SIDE_STEP = 400
private val JPEG_QUALITIES = listOf(80, 60, 40)

/** The server takes at most 2 MB. Shrinks the longest side, then the quality, until it fits. */
private fun screenshotBytes(context: Context, uri: Uri): ByteArray? {
    val original = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    var longest = LONGEST_SIDE_START
    while (longest >= LONGEST_SIDE_FLOOR) {
        val scale = minOf(1f, longest.toFloat() / maxOf(original.width, original.height))
        val resized = Bitmap.createScaledBitmap(
            original,
            maxOf(1, (original.width * scale).toInt()),
            maxOf(1, (original.height * scale).toInt()),
            true,
        )
        for (quality in JPEG_QUALITIES) {
            val out = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (out.size() <= FEEDBACK_SCREENSHOT_MAX_BYTES) return out.toByteArray()
        }
        longest -= LONGEST_SIDE_STEP
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    onSend: suspend (FeedbackRequest) -> Unit,
    onClose: () -> Unit,
    page: String = "/app",
    startingKind: FeedbackKind = FeedbackKind.Bug,
) {
    var kind by rememberSaveable { mutableStateOf(startingKind) }
    var step by rememberSaveable { mutableStateOf(FeedbackStep.General) }
    var message by rememberSaveable { mutableStateOf("") }
    var screenshot by remember { mutableStateOf<ByteArray?>(null) }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val toast = rememberBGErrorToast()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val close: () -> Unit = { scope.launch { sheet.hide() }.invokeOnCompletion { onClose() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val shrunk = withContext(Dispatchers.IO) { runCatching { screenshotBytes(context, uri) }.getOrNull() }
            if (shrunk == null) toast.show(PICTURE_FAILED) else screenshot = shrunk
        }
    }

    fun send() {
        val request = FeedbackRequest(kind, step, message, page, screenshot)
        if (!request.canSend) return
        sending = true
        scope.launch {
            try {
                onSend(request)
                sent = true
            } catch (failure: AuthFailure) {
                toast.show(failure.detail.ifEmpty { SEND_FAILED })
            } catch (_: IOException) {
                toast.show(SEND_FAILED)
            } finally {
                sending = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
        sheetGesturesEnabled = !sending,
    ) {
        Column(Modifier.fillMaxHeight(0.96f).imePadding()) {
            Box(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    "Send feedback",
                    style = type(18.sp, weight = FontWeight.SemiBold),
                    modifier = Modifier.align(Alignment.Center).semantics { heading() },
                )
                Box(Modifier.align(Alignment.CenterEnd)) { BGCloseButton(close) }
            }
            BGDivider()
            if (sent) {
                Column(
                    Modifier.weight(1f).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        "Thank you. We read every note.",
                        style = type(19.sp, weight = FontWeight.Medium),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    BGButton("Done", close, variant = BGButtonVariant.Secondary, fullWidth = true)
                }
            } else {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Choices(FeedbackKind.entries, kind, { it.label }) { kind = it }
                    Text("Where did it happen?", style = type(15.sp, weight = FontWeight.Medium))
                    Choices(FeedbackStep.entries, step, { it.label }) { step = it }
                    Text(kind.prompt, style = type(15.sp, weight = FontWeight.Medium))
                    BGTextField(
                        message,
                        { value -> message = value.take(FEEDBACK_MESSAGE_MAX) },
                        kind.prompt,
                        Modifier.fillMaxWidth(),
                        clearable = false,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        lines = 6,
                    )
                    if (screenshot == null) {
                        BGButton(
                            "Add a screenshot (optional)",
                            { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            variant = BGButtonVariant.Secondary,
                            fullWidth = true,
                        )
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Screenshot attached", style = type(15.sp))
                            BGButton(
                                "Remove",
                                { screenshot = null },
                                variant = BGButtonVariant.Ghost,
                                size = BGButtonSize.Sm,
                            )
                        }
                    }
                }
                BGDivider()
                Column(
                    Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BGErrorToast(toast)
                    BGButton(
                        "Send",
                        ::send,
                        variant = BGButtonVariant.Dark,
                        loading = sending,
                        enabled = message.isNotBlank(),
                        fullWidth = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .background(if (on) BG.colors.ink else BG.colors.sunken, RoundedCornerShape(BGRadius.input))
                    .border(1.dp, BG.colors.hairline, RoundedCornerShape(BGRadius.input))
                    .clickable(role = Role.RadioButton) { onPick(option) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(label(option), style = type(15.sp, if (on) BG.colors.card else BG.colors.ink))
            }
        }
    }
}
