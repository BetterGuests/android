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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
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
import com.betterguests.app.data.idPhotoTips
import com.betterguests.app.data.idSampleGuide
import com.betterguests.app.data.photoProblems
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGTopBar
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val SAMPLE_WIDTH = 320
private const val SAMPLE_EVERY_MS = 160L
private const val SETTLE_MS = 900L
private const val CROP_MARGIN = 0.08f
private const val CHECK_EDGE = 2400
private const val PHOTO_FAILED = "We couldn’t take that photo. Try again."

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
    var hint by remember { mutableStateOf(IdAutoCapture(side).hint) }
    var locked by remember { mutableStateOf(false) }
    var shutter by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        denied = !granted
    }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.CAMERA) }
    DarkSystemIconsOnLightGround()

    Column(
        Modifier.fillMaxSize().background(BG.colors.ground).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BGTopBar(title = side.title, heading = true, onBack = onClose, close = true)
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(BGRadius.card)).background(Color.Black),
        ) {
            val photo = taken
            if (photo != null) {
                Image(
                    photo.asImageBitmap(),
                    "Your ${side.label.lowercase()} photo",
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            } else if (allowed) {
                IdViewfinder(
                    side,
                    onReady = { shutter = it },
                    onSighting = { text, steady ->
                        hint = text
                        locked = steady
                    },
                    onPhoto = { taken = it },
                )
                GuideOutline(side, locked)
            }
        }
        val photo = taken
        if (photo != null) {
            BGButton("Use this photo", { onUse(photo) }, variant = BGButtonVariant.Accent, fullWidth = true)
            BGButton(
                "Retake",
                {
                    taken = null
                    locked = false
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
            Text(
                hint,
                style = type(15.sp, weight = FontWeight.Medium).copy(textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            )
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

@Composable
private fun DarkSystemIconsOnLightGround() {
    val view = LocalView.current
    val light = !BG.colors.isDark
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
    }
}

@Composable
private fun GuideOutline(side: IdSide, locked: Boolean) {
    val color = if (locked) BG.colors.accent else Color.White
    Canvas(Modifier.fillMaxSize()) {
        val guide = idGuide(size.width, size.height, side)
        val corner = if (side == IdSide.Selfie) guide.width / 2 else 12.dp.toPx()
        drawRoundRect(
            color,
            Offset(guide.x, guide.y),
            Size(guide.width, guide.height),
            CornerRadius(corner, corner),
            style = Stroke(3.dp.toPx()),
        )
    }
}

private class Shooter(
    private val side: IdSide,
    private val controller: LifecycleCameraController,
    private val onSighting: (String, Boolean) -> Unit,
    private val onPhoto: (Bitmap) -> Unit,
    private val post: (() -> Unit) -> Unit,
) {
    val worker = Executors.newSingleThreadExecutor()
    private val rules = IdAutoCapture(side)
    private val armedAt = SystemClock.elapsedRealtime() + SETTLE_MS
    private var sampledAt = 0L
    @Volatile private var busy = false
    @Volatile private var closed = false

    fun analyze(image: ImageProxy) {
        image.use {
            val now = SystemClock.elapsedRealtime()
            if (busy || closed || now < armedAt || now - sampledAt < SAMPLE_EVERY_MS) return
            sampledAt = now
            val ready = rules.see(sample(it, side))
            val hint = rules.hint
            val steady = rules.sighting == IdSighting.Steady
            post {
                onSighting(hint, steady)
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
                    val photo = image.use { runCatching { framed(it, side) }.getOrNull() }
                    val problems = if (automatic && photo != null) photoProblems(luma(photo)) else emptyList()
                    post {
                        when {
                            closed -> Unit
                            photo == null -> refuse(PHOTO_FAILED)
                            problems.isNotEmpty() -> refuse(idPhotoTips(problems, side).firstOrNull() ?: PHOTO_FAILED)
                            else -> onPhoto(photo)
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

    private fun refuse(reason: String) {
        busy = false
        onSighting(reason, false)
    }
}

@Composable
private fun IdViewfinder(
    side: IdSide,
    onReady: ((() -> Unit)?) -> Unit,
    onSighting: (String, Boolean) -> Unit,
    onPhoto: (Bitmap) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    AndroidView({ preview }, Modifier.fillMaxSize())
    DisposableEffect(side, owner) {
        val controller = LifecycleCameraController(context)
        controller.cameraSelector =
            if (side == IdSide.Selfie) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
        val shooter = Shooter(side, controller, onSighting, onPhoto) { preview.post(it) }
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

private fun sample(image: ImageProxy, side: IdSide): LumaFrame {
    val plane = image.planes[0]
    val crop = image.cropRect
    val turn = image.imageInfo.rotationDegrees
    val sideways = turn == 90 || turn == 270
    val uprightWidth = if (sideways) crop.height() else crop.width()
    val uprightHeight = if (sideways) crop.width() else crop.height()
    val area = idGuide(uprightWidth.toFloat(), uprightHeight.toFloat(), side).grown(ID_SAMPLE_MARGIN)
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

private fun framed(image: ImageProxy, side: IdSide): Bitmap {
    val full = image.toBitmap()
    val crop = image.cropRect
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    val upright = Bitmap.createBitmap(full, crop.left, crop.top, crop.width(), crop.height(), turn, true)
    val area: IdRect = idGuide(upright.width.toFloat(), upright.height.toFloat(), side)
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
