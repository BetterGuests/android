package com.betterguests.app.ui

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import com.betterguests.app.data.ChatMessage
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val LONG_PRESS_MS = 450L
private const val LONG_PRESS_SLOP = 8f
private const val POP_MS = 220f
private const val POP_SCALE = 1.08f
private const val POP_PEAK = 0.45f
private const val SWEEP_MS = 560f
private const val RELEASE_JITTER_MS = 80f
internal const val SWEEP_TOTAL_MS = 640
private const val SHRINK_TO = 0.86f
private const val MASK_SCALE = 2.5f
private const val MASK_CLEAR_UNTIL = 0.45f
private const val MASK_SOLID_FROM = 0.52f
private const val SWEEP_SPAN = MASK_SCALE - 1
private const val SWEEP_SOFT_EDGE = SWEEP_SPAN - MASK_SCALE * (MASK_CLEAR_UNTIL + MASK_SOLID_FROM) / 2
private const val LIFE_MIN_MS = 650f
private const val LIFE_MAX_MS = 1100f
private const val MIN_GRAIN_SPACING = 2.5f
private const val MAX_GRAINS = 2800
private const val GRAIN_SIZE_MIN = 1.2f
private const val GRAIN_SIZE_MAX = 2.6f
private const val DRIFT_ANGLE_DEG = -58f
private const val DRIFT_SPREAD_DEG = 38f
private const val SPEED_MIN = 0.03f
private const val SPEED_MAX = 0.13f
private const val LIFT = -0.00005f
private const val WOBBLE = 3f
private const val WOBBLE_PERIOD_MS = 140f
private const val INK_CHANCE = 0.45f
private const val MAX_FRAME_MS = 32f
private const val FADE_OUT_MS = 160f
private const val CLEAR_MS = 160f
private const val COLLAPSE_BASE_MS = 220f
private const val COLLAPSE_MAX_MS = 960f
private const val COLLAPSE_MS_PER_DP = 2.2f

private const val RESTORE_MS = 300f
private const val RESTORE_FROM = 0.86f
private const val RESTORE_LIFT = 10f

private val settleEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val popEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val clearEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
internal val closeGapEasing: Easing = CubicBezierEasing(0.37f, 0f, 0.23f, 1f)

private const val NOT_DELETED = "That message was not deleted. Try again."

class TextPiece {
    var coordinates: LayoutCoordinates? = null
    var layout: TextLayoutResult? = null
}

data class BubbleSnapshot(
    val bounds: Rect,
    val lines: List<Rect>,
    val surface: Color,
    val ink: Color,
    val radius: Float,
)

class BubbleGeometry {
    var bubble: LayoutCoordinates? = null
    val body = TextPiece()
    val time = TextPiece()

    fun bounds(): Rect? = bubble?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }

    fun snapshot(surface: Color, ink: Color, radius: Float): BubbleSnapshot? {
        val box = bubble?.takeIf { it.isAttached } ?: return null
        val lines = listOf(body, time).flatMap { piece ->
            val coordinates = piece.coordinates?.takeIf { it.isAttached }
            val layout = piece.layout
            if (coordinates == null || layout == null) {
                emptyList()
            } else {
                val origin = box.localPositionOf(coordinates, Offset.Zero)
                (0 until layout.lineCount).map { line ->
                    Rect(
                        layout.getLineLeft(line),
                        layout.getLineTop(line),
                        layout.getLineRight(line),
                        layout.getLineBottom(line),
                    ).translate(origin)
                }
            }
        }
        return BubbleSnapshot(bounds() ?: return null, lines, surface, ink, radius)
    }
}

data class MenuTarget(
    val message: ChatMessage,
    val mine: Boolean,
    val bounds: Rect,
    val snapshot: () -> BubbleSnapshot?,
)

private class Grain(
    val x: Float,
    val y: Float,
    val releaseAt: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val size: Float,
    val ink: Boolean,
    val phase: Float,
)

private fun between(min: Float, max: Float): Float = min + Random.nextFloat() * (max - min)

private fun shrinkAt(elapsed: Float): Float = 1 - (1 - SHRINK_TO) * (elapsed / SWEEP_MS).coerceIn(0f, 1f)

private fun insideRounded(x: Float, y: Float, width: Float, height: Float, radius: Float): Boolean {
    val cx = min(max(x, radius), width - radius)
    val cy = min(max(y, radius), height - radius)
    return (x - cx).pow(2) + (y - cy).pow(2) <= radius.pow(2)
}

private fun makeGrains(snapshot: BubbleSnapshot, density: Float): List<Grain> {
    val width = snapshot.bounds.width / density
    val height = snapshot.bounds.height / density
    val radius = min(snapshot.radius / density, height / 2)
    val spacing = max(MIN_GRAIN_SPACING, sqrt(width * height / MAX_GRAINS))
    val grains = mutableListOf<Grain>()
    var y = spacing / 2
    while (y < height) {
        var x = spacing / 2
        while (x < width) {
            if (insideRounded(x, y, width, height, radius)) {
                val angle = (DRIFT_ANGLE_DEG + between(-DRIFT_SPREAD_DEG, DRIFT_SPREAD_DEG)) * PI.toFloat() / 180
                val speed = between(SPEED_MIN, SPEED_MAX)
                val releaseAt = SWEEP_MS * (x / width + SWEEP_SOFT_EDGE) / SWEEP_SPAN + between(0f, RELEASE_JITTER_MS)
                val scale = shrinkAt(releaseAt)
                val onText = snapshot.lines.any { it.contains(Offset(x * density, y * density)) }
                grains += Grain(
                    x = width / 2 + (x + between(-spacing / 3, spacing / 3) - width / 2) * scale,
                    y = height / 2 + (y + between(-spacing / 3, spacing / 3) - height / 2) * scale,
                    releaseAt = releaseAt,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    life = between(LIFE_MIN_MS, LIFE_MAX_MS),
                    size = between(GRAIN_SIZE_MIN, GRAIN_SIZE_MAX),
                    ink = onText && Random.nextFloat() < INK_CHANCE,
                    phase = between(0f, 2 * PI.toFloat()),
                )
            }
            x += spacing
        }
        y += spacing
    }
    return grains
}

private suspend fun frames(duration: Float, onElapsed: (Float) -> Unit) {
    var elapsed = 0f
    var previous = withFrameNanos { it }
    while (elapsed < duration) {
        val now = withFrameNanos { it }
        elapsed = min(duration, elapsed + min(MAX_FRAME_MS, (now - previous) / 1_000_000f))
        previous = now
        onElapsed(elapsed)
    }
}

private class SandCloud(val snapshot: BubbleSnapshot, val grains: List<Grain>) {
    var elapsed by mutableFloatStateOf(-1f)
}

@Stable
class Collapse(val atLeast: Float, val still: Boolean) {
    var progress by mutableFloatStateOf(0f)
    var duration = 0f
}

fun Modifier.collapsing(collapse: Collapse?, fades: Boolean = false): Modifier {
    if (collapse == null) return this
    val faded = if (fades) {
        graphicsLayer {
            alpha = 1 - collapse.progress
            clip = true
        }
    } else {
        this
    }
    return faded.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val height = (placeable.height * (1 - collapse.progress)).roundToInt()
        layout(placeable.width, height) { placeable.place(0, 0) }
    }
}

@Stable
class MessageRemoval {
    var menu by mutableStateOf<MenuTarget?>(null)
    var vanishing by mutableStateOf(emptySet<String>())
        private set
    var extrasGone by mutableFloatStateOf(0f)
        private set
    var sweeping by mutableStateOf(false)
        private set
    var collapse by mutableStateOf<Collapse?>(null)
        private set
    var viewport = Rect.Zero
    val targets = mutableMapOf<String, () -> MenuTarget?>()
    var controller: MessageRemovalController? = null
    var restored by mutableStateOf<String?>(null)
    internal var scale by mutableFloatStateOf(1f)
    internal var mask by mutableFloatStateOf(-1f)
    internal var opacity by mutableFloatStateOf(1f)
    private var cloud by mutableStateOf<SandCloud?>(null)

    @Composable
    internal fun Sand(origin: Offset) {
        val current = cloud ?: return
        val density = LocalDensity.current.density
        Canvas(Modifier.fillMaxSize()) {
            val elapsed = current.elapsed
            val corner = current.snapshot.bounds.topLeft - origin
            for (grain in current.grains) {
                val age = elapsed - grain.releaseAt
                if (elapsed < 0 || age < 0 || age > grain.life) continue
                val progress = age / grain.life
                val x = grain.x + grain.vx * age + sin(grain.phase + age / WOBBLE_PERIOD_MS) * WOBBLE * progress
                val y = grain.y + grain.vy * age + 0.5f * LIFT * age * age
                val side = grain.size * (1 - progress * 0.5f) * density
                drawRect(
                    color = if (grain.ink) current.snapshot.ink else current.snapshot.surface,
                    topLeft = corner + Offset(x * density - side / 2, y * density - side / 2),
                    size = Size(side, side),
                    alpha = (1 - progress).pow(1.6f),
                )
            }
        }
    }

    private suspend fun close(atLeast: Float, still: Boolean) {
        val closing = Collapse(atLeast, still)
        closing.duration = if (still) FADE_OUT_MS else max(atLeast, COLLAPSE_BASE_MS)
        collapse = closing
        sweeping = true
        frames(closing.duration) { elapsed ->
            val linear = elapsed / closing.duration
            closing.progress = closeGapEasing.transform(linear)
        }
    }

    suspend fun vanish(
        id: String,
        snapshot: BubbleSnapshot?,
        rowHeight: Float,
        density: Float,
        still: Boolean,
        sound: SandSound?,
    ) = coroutineScope {
        extrasGone = 0f
        sweeping = false
        collapse = null
        scale = 1f
        mask = -1f
        opacity = 1f
        vanishing = setOf(id)
        frames(if (still) FADE_OUT_MS else CLEAR_MS) {
            extrasGone = clearEasing.transform(it / if (still) FADE_OUT_MS else CLEAR_MS)
        }
        val visible = snapshot != null && snapshot.bounds.bottom > viewport.top &&
            snapshot.bounds.top < viewport.bottom && snapshot.bounds.width > 0
        val rowDp = rowHeight / density
        val forHeight = min(COLLAPSE_MAX_MS, COLLAPSE_BASE_MS + rowDp * COLLAPSE_MS_PER_DP)
        if (still || !visible) {
            frames(FADE_OUT_MS) { opacity = 1 - it / FADE_OUT_MS }
            close(forHeight, still)
            return@coroutineScope
        }
        val grains = makeGrains(snapshot!!, density)
        val end = max(grains.maxOfOrNull { it.releaseAt + it.life } ?: SWEEP_MS, SWEEP_MS)
        val prepared = sound?.let { async(Dispatchers.Default) { it.prepare(end / 1000) } }
        val dust = SandCloud(snapshot, grains)
        cloud = dust
        frames(POP_MS) {
            val eased = popEasing.transform(it / POP_MS)
            scale = if (eased < POP_PEAK) {
                1 + (POP_SCALE - 1) * eased / POP_PEAK
            } else {
                POP_SCALE + (1 - POP_SCALE) * (eased - POP_PEAK) / (1 - POP_PEAK)
            }
        }
        if (sound != null && prepared != null) launch { sound.play(prepared.await()) }
        val closing = max(SWEEP_TOTAL_MS.toFloat(), forHeight)
        val sweep = launch {
            frames(SWEEP_TOTAL_MS.toFloat()) {
                scale = shrinkAt(it)
                mask = it / SWEEP_TOTAL_MS
            }
        }
        val gap = launch { close(closing, false) }
        val fall = launch { frames(end) { dust.elapsed = it } }
        joinAll(sweep, gap)
        fall.join()
        cloud = null
    }

    fun finish() {
        vanishing = emptySet()
        collapse = null
        sweeping = false
        extrasGone = 0f
        mask = -1f
        scale = 1f
        opacity = 1f
        cloud = null
    }
}

fun Modifier.dissolving(removal: MessageRemoval): Modifier = this
    .graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        scaleX = removal.scale
        scaleY = removal.scale
        alpha = removal.opacity
    }
    .drawWithContent {
        val progress = removal.mask
        if (progress >= 1f) return@drawWithContent
        drawContent()
        if (progress >= 0f) {
            val offset = -SWEEP_SPAN * size.width * (1 - progress)
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.Black),
                    startX = offset + MASK_CLEAR_UNTIL * MASK_SCALE * size.width,
                    endX = offset + MASK_SOLID_FROM * MASK_SCALE * size.width,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
    }

fun Modifier.longPress(
    key: Any,
    holdMillis: Long = LONG_PRESS_MS,
    slopDp: Float = LONG_PRESS_SLOP,
    onLongPress: () -> Unit,
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val action by rememberUpdatedState(onLongPress)
    pointerInput(key) {
        val slop = slopDp * density
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val released = withTimeoutOrNull(holdMillis) {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed) break
                    if ((change.position - down.position).getDistance() > slop) break
                }
                true
            }
            if (released == null) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                action()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}

fun Modifier.poppingIn(removal: MessageRemoval, id: String, mine: Boolean): Modifier = composed {
    if (removal.restored != id) return@composed this
    val still = rememberStillMotion()
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(id) {
        val duration = if (still) FADE_OUT_MS else RESTORE_MS
        frames(duration) { progress = it / duration }
        removal.restored = null
    }
    graphicsLayer {
        val eased = settleEasing.transform(progress)
        alpha = eased
        if (!still) {
            val grown = RESTORE_FROM + (1 - RESTORE_FROM) * eased
            scaleX = grown
            scaleY = grown
            translationY = (1 - eased) * RESTORE_LIFT * density
            transformOrigin = TransformOrigin(if (mine) 1f else 0f, 1f)
        }
    }
}

class MessageRemovalController(
    val state: MessageRemoval,
    private val scope: CoroutineScope,
    private val store: MessageStore,
    private val run: suspend (MenuTarget, LeavingWay) -> Unit,
) {
    fun delete(target: MenuTarget) {
        if (state.vanishing.isNotEmpty()) return
        scope.launch { run(target, LeavingWay.DeletedHere) }
    }

    fun leave(messageId: String, leavesNote: Boolean) {
        if (messageId in state.vanishing) return
        if (state.menu?.message?.id == messageId) state.menu = null
        val target = state.targets[messageId]?.invoke()
        if (target == null || state.vanishing.isNotEmpty()) {
            store.removeDeleted(messageId, leavesNote)
            return
        }
        val way = if (leavesNote) LeavingWay.LeavesNote else LeavingWay.DeletedElsewhere
        scope.launch { run(target, way) }
    }
}

enum class LeavingWay { DeletedHere, DeletedElsewhere, LeavesNote }

@Composable
fun rememberStillMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
fun rememberMessageRemoval(store: MessageStore, onError: (String) -> Unit): MessageRemoval {
    val state = remember(store) { MessageRemoval() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val still = rememberStillMotion()
    val sound = remember { SandSound() }
    val report by rememberUpdatedState(onError)
    state.controller = remember(store, scope, still, density) {
        MessageRemovalController(state, scope, store) { target, way ->
            val id = target.message.id
            val request = if (way == LeavingWay.DeletedHere) {
                store.requestDelete(id)
            } else {
                CompletableDeferred(true)
            }
            val snapshot = target.snapshot()
            val rowHeight = (snapshot?.bounds?.height ?: 0f) + 3 * density
            val leavesNote = way == LeavingWay.LeavesNote
            var settled = false
            try {
                val audible = sound.takeIf { way == LeavingWay.DeletedHere }
                state.vanish(id, snapshot, rowHeight, density, still, audible)
                val deleted = request.await()
                settled = true
                if (deleted) store.removeDeleted(id, leavesNote) else state.restored = id
                state.finish()
                if (!deleted) report(NOT_DELETED)
            } finally {
                if (!settled) {
                    if (leavesNote) store.removeDeleted(id, true) else store.removeAfter(request, id)
                }
            }
        }
    }
    return state
}
