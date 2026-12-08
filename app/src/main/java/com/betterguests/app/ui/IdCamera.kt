package com.betterguests.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.betterguests.app.data.ID_SAMPLE_MARGIN
import com.betterguests.app.data.IdAutoCapture
import com.betterguests.app.data.IdRect
import com.betterguests.app.data.IdSide
import com.betterguests.app.data.IdSighting
import com.betterguests.app.data.LumaFrame
import com.betterguests.app.data.OUTSIDE_PICTURE
import com.betterguests.app.data.idGuide
import com.betterguests.app.data.idGuideInPicture
import com.betterguests.app.data.idPhotoTips
import com.betterguests.app.data.photoProblems
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGMotion
import com.betterguests.ui.BGRadius
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.util.concurrent.Executors
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val HINT_TINT_ALPHA = 0.38f
private val HINT_GAP = 16.dp
private val HINT_EDGE = 8.dp
private const val SAMPLE_WIDTH = 320
private const val SAMPLE_EVERY_MS = 160L
private const val SETTLE_MS = 900L
private const val CROP_MARGIN = 0.08f
private const val CAPTURED_HOLD_MS = 700L
private const val CAPTURED_HINT = "Got it"
private const val CHECK_EDGE = 2400
private const val PHOTO_FAILED = "We couldn’t take that photo. Try again."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdCamera(side: IdSide, onClose: () -> Unit, onUse: (Bitmap) -> Unit) {
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var denied by remember { mutableStateOf(false) }
    var taken by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf(IdScanStatus(IdAutoCapture(side).hint)) }
    var shutter by remember { mutableStateOf<(() -> Unit)?>(null) }
    val backdrop = rememberHazeState()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        denied = !granted
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun dismiss(then: () -> Unit) {
        scope.launch { sheet.hide() }.invokeOnCompletion { then() }
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        modifier = Modifier.statusBarsPadding(),
        sheetState = sheet,
        containerColor = BG.colors.card,
        shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet),
        dragHandle = { SheetPill() },
    ) {
        Column(
            Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text(
                    side.title,
                    style = type(18.sp, weight = FontWeight.SemiBold).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 52.dp).semantics { heading() },
                )
                BGCloseButton({ dismiss(onClose) }, Modifier.align(Alignment.CenterEnd))
            }
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(BGRadius.card)).background(Color.Black),
            ) {
                val guideBottom = idGuide(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), side)
                    .let { it.y + it.height }
                val photo = taken
                if (photo != null) {
                    TakenPhoto(photo, "Your ${side.label.lowercase()} photo")
                } else if (allowed) {
                    IdViewfinder(
                        side,
                        onReady = { shutter = it },
                        onStatus = { status = it },
                        onPhoto = { taken = it },
                        modifier = Modifier.hazeSource(backdrop),
                    )
                    IdScanOverlay(side, status.locked, status.captured)
                    ScanHint(
                        status.hint,
                        backdrop,
                        Modifier.align(Alignment.TopCenter).padding(horizontal = 16.dp).belowOutline(guideBottom),
                    )
                }
            }
            val photo = taken
            if (photo != null) {
                BGButton("Use this photo", { dismiss { onUse(photo) } }, variant = BGButtonVariant.Accent, fullWidth = true)
                BGButton(
                    "Retake",
                    {
                        taken = null
                        status = IdScanStatus(IdAutoCapture(side).hint)
                    },
                    variant = BGButtonVariant.Secondary,
                    fullWidth = true,
                )
            } else if (denied) {
                Text("Allow the camera in Settings, or choose a photo instead.", style = type(15.sp))
                BGButton(
                    "Open Settings",
                    {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(Uri.fromParts("package", context.packageName, null)),
                        )
                    },
                    variant = BGButtonVariant.Accent,
                    fullWidth = true,
                )
            } else {
                BGButton(
                    "Take photo",
                    { shutter?.invoke() },
                    variant = BGButtonVariant.Accent,
                    enabled = shutter != null,
                    fullWidth = true,
                )
            }
        }
    }
}

private fun Modifier.belowOutline(outlineBottom: Float) = layout { measurable, constraints ->
    val hint = measurable.measure(constraints.copy(minHeight = 0))
    val wanted = outlineBottom.roundToInt() + HINT_GAP.roundToPx()
    val lowest = constraints.maxHeight - hint.height - HINT_EDGE.roundToPx()
    layout(hint.width, constraints.maxHeight) { hint.place(0, min(wanted, lowest)) }
}

@Composable
private fun TakenPhoto(photo: Bitmap, description: String) {
    val still = rememberStillMotion()
    val settle = remember(photo) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(photo) { settle.animateTo(1f, tween(BGMotion.CARD_MS * 2, easing = BGMotion.cardEasing)) }
    Image(
        photo.asImageBitmap(),
        description,
        Modifier.fillMaxSize().graphicsLayer {
            val zoom = 1.08f - 0.08f * settle.value
            scaleX = zoom
            scaleY = zoom
        },
        contentScale = ContentScale.Fit,
    )
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - settle.value }.background(Color.White))
}

@Composable
private fun ScanHint(hint: String, backdrop: HazeState, modifier: Modifier = Modifier) {
    val still = rememberStillMotion()
    val pill = CircleShape
    val frost = GlassStyle {
        tint(Color.Black.copy(alpha = HINT_TINT_ALPHA))
        shape(pill)
    }
    AnimatedContent(
        hint,
        modifier
            .clip(pill)
            .hazeGlass(input = HazeInput.Sources(backdrop), style = frost)
            .background(Color.Black.copy(alpha = HINT_TINT_ALPHA))
            .semantics { liveRegion = LiveRegionMode.Polite },
        transitionSpec = {
            val rise = if (still) 0 else 1
            (fadeIn(tween(BGMotion.CARD_MS)) + slideInVertically { rise * it / 2 }) togetherWith
                fadeOut(tween(BGMotion.HOVER_MS))
        },
        contentAlignment = Alignment.Center,
        label = "idHint",
    ) { text ->
        Text(
            text,
            style = type(15.sp, Color.White, FontWeight.Medium).copy(textAlign = TextAlign.Center),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

private data class IdScanStatus(val hint: String, val locked: Boolean = false, val captured: Boolean = false)

private class Shooter(
    private val side: IdSide,
    private val controller: LifecycleCameraController,
    private val onStatus: (IdScanStatus) -> Unit,
    private val onPhoto: (Bitmap) -> Unit,
    private val post: (() -> Unit) -> Unit,
    private val hold: (() -> Unit) -> Unit,
    private val stage: () -> Pair<Float, Float>,
) {
    val worker = Executors.newSingleThreadExecutor()
    private val rules = IdAutoCapture(side)
    private val armedAt = SystemClock.elapsedRealtime() + SETTLE_MS
    private var sampledAt = 0L
    @Volatile private var rejected: String? = null
    @Volatile private var busy = false
    @Volatile private var closed = false

    fun analyze(image: ImageProxy) {
        image.use {
            val now = SystemClock.elapsedRealtime()
            if (busy || closed || now < armedAt || now - sampledAt < SAMPLE_EVERY_MS) return
            sampledAt = now
            val ready = rules.see(sample(it, side, stage()))
            val status = if (ready) {
                IdScanStatus("Hold still", locked = true)
            } else {
                if (rules.sighting == IdSighting.Searching || rules.sighting == IdSighting.Dark) rejected = null
                IdScanStatus(rejected ?: rules.hint, rules.sighting == IdSighting.Steady)
            }
            post {
                onStatus(status)
                if (ready) shoot(automatic = true)
            }
        }
    }

    fun shoot(automatic: Boolean) {
        if (busy || closed) return
        busy = true
        controller.takePicture(
            worker,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val photo = image.use { runCatching { framed(it, side, stage()) }.getOrNull() }
                    val problems = if (automatic && photo != null) photoProblems(luma(photo)) else emptyList()
                    post {
                        when {
                            closed -> Unit
                            photo == null -> refuse(PHOTO_FAILED)
                            problems.isNotEmpty() -> refuse(idPhotoTips(problems, side).firstOrNull() ?: PHOTO_FAILED)
                            else -> reveal(photo)
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    post { if (!closed) refuse(PHOTO_FAILED) }
                }
            },
        )
    }

    fun close() {
        closed = true
        controller.clearImageAnalysisAnalyzer()
        controller.unbind()
        worker.shutdown()
    }

    private fun reveal(photo: Bitmap) {
        onStatus(IdScanStatus(CAPTURED_HINT, locked = true, captured = true))
        hold { if (!closed) onPhoto(photo) }
    }

    private fun refuse(reason: String) {
        rejected = reason
        busy = false
        onStatus(IdScanStatus(reason))
    }
}

@Composable
private fun IdViewfinder(
    side: IdSide,
    onReady: ((() -> Unit)?) -> Unit,
    onStatus: (IdScanStatus) -> Unit,
    onPhoto: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    AndroidView({ preview }, modifier.fillMaxSize())
    DisposableEffect(side, owner) {
        val controller = LifecycleCameraController(context)
        controller.cameraSelector =
            if (side == IdSide.Selfie) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        val shooter = Shooter(
            side,
            controller,
            onStatus,
            onPhoto,
            post = { preview.post(it) },
            hold = { preview.postDelayed(it, CAPTURED_HOLD_MS) },
            stage = { preview.width.toFloat() to preview.height.toFloat() },
        )
        controller.setImageAnalysisAnalyzer(shooter.worker, shooter::analyze)
        controller.bindToLifecycle(owner)
        preview.controller = controller
        onReady { shooter.shoot(automatic = false) }
        onDispose {
            onReady(null)
            preview.controller = null
            shooter.close()
        }
    }
}

private fun sample(image: ImageProxy, side: IdSide, stage: Pair<Float, Float>): LumaFrame {
    val plane = image.planes[0]
    val crop = image.cropRect
    val turn = image.imageInfo.rotationDegrees
    val sideways = turn == 90 || turn == 270
    val uprightWidth = if (sideways) crop.height() else crop.width()
    val uprightHeight = if (sideways) crop.width() else crop.height()
    val area = idGuideInPicture(stage.first, stage.second, uprightWidth.toFloat(), uprightHeight.toFloat(), side)
        .grown(ID_SAMPLE_MARGIN)
    val width = SAMPLE_WIDTH
    val height = max(1, (SAMPLE_WIDTH * area.height / area.width).roundToInt())
    val bytes = plane.buffer
    val step = area.width / width

    fun valueAt(x: Float, y: Float): Int {
        if (x < 0 || y < 0 || x >= uprightWidth || y >= uprightHeight) return OUTSIDE_PICTURE
        val column = x.toInt()
        val row = y.toInt()
        val sensorX = crop.left + when (turn) {
            90 -> row
            180 -> crop.width() - 1 - column
            270 -> crop.width() - 1 - row
            else -> column
        }
        val sensorY = crop.top + when (turn) {
            90 -> crop.height() - 1 - column
            180 -> crop.height() - 1 - row
            270 -> column
            else -> row
        }
        return bytes.get(sensorY * plane.rowStride + sensorX * plane.pixelStride).toInt() and 0xFF
    }

    val luma = IntArray(width * height) { at ->
        val x = area.x + (at % width + 0.25f) * step
        val y = area.y + (at / width + 0.25f) * step
        val near = valueAt(x, y)
        val far = valueAt(x + step / 2, y + step / 2)
        if (near == OUTSIDE_PICTURE || far == OUTSIDE_PICTURE) OUTSIDE_PICTURE else (near + far) / 2
    }
    return LumaFrame(width, height, luma)
}

private fun framed(image: ImageProxy, side: IdSide, stage: Pair<Float, Float>): Bitmap {
    val full = image.toBitmap()
    val crop = image.cropRect
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    val upright = Bitmap.createBitmap(full, crop.left, crop.top, crop.width(), crop.height(), turn, true)
    val area: IdRect = idGuideInPicture(stage.first, stage.second, upright.width.toFloat(), upright.height.toFloat(), side)
        .grown(CROP_MARGIN)
        .within(upright.width.toFloat(), upright.height.toFloat())
    return Bitmap.createBitmap(upright, area.x.toInt(), area.y.toInt(), area.width.toInt(), area.height.toInt())
}

private fun luma(photo: Bitmap): LumaFrame {
    val scale = min(1f, CHECK_EDGE.toFloat() / max(photo.width, photo.height))
    val width = (photo.width * scale).roundToInt()
    val height = (photo.height * scale).roundToInt()
    val shrunk = Bitmap.createScaledBitmap(photo, width, height, true)
    val pixels = IntArray(width * height)
    shrunk.getPixels(pixels, 0, width, 0, 0, width, height)
    return LumaFrame(
        width,
        height,
        IntArray(pixels.size) { at ->
            val pixel = pixels[at]
            (
                0.299f * android.graphics.Color.red(pixel) +
                    0.587f * android.graphics.Color.green(pixel) +
                    0.114f * android.graphics.Color.blue(pixel)
                ).roundToInt()
        },
    )
}
