package com.betterguests.app.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.betterguests.ui.BG
import com.betterguests.ui.BGRadius
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val peekHeight = 88.dp
private val topGap = 8.dp
private val fadeDistance = 80.dp
private val creditLift = 28.dp
private const val HALF_SHARE = 0.56f
private const val THROW_SECONDS = 0.2f
private const val SETTLE_DAMPING = 0.86f

enum class TripSheetDetent(val spoken: String) {
    Peek("Collapsed"),
    Half("Half open"),
    Full("Open"),
}

data class TripSheetFrame(val containerHeight: Dp, val statusBar: Dp) {
    fun visibleHeight(detent: TripSheetDetent): Dp {
        val collapsed = tabBarClearance + peekHeight
        val room = containerHeight - statusBar - tabBarClearance
        return when (detent) {
            TripSheetDetent.Peek -> collapsed
            TripSheetDetent.Half -> max(collapsed, tabBarClearance + room * HALF_SHARE)
            TripSheetDetent.Full -> max(collapsed, containerHeight - statusBar - topGap)
        }
    }
}

@Composable
fun TripSheet(
    detent: TripSheetDetent,
    onDetent: (TripSheetDetent) -> Unit,
    frame: TripSheetFrame,
    above: @Composable () -> Unit,
    header: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val containerPx = with(density) { frame.containerHeight.toPx() }
    val topOf = { target: TripSheetDetent -> containerPx - with(density) { frame.visibleHeight(target).toPx() } }
    val fullTop = topOf(TripSheetDetent.Full)
    val peekTop = topOf(TripSheetDetent.Peek)

    var top by remember(frame) { mutableFloatStateOf(topOf(detent)) }
    var settling by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val changeDetent by rememberUpdatedState(onDetent)

    val moveTo = { target: TripSheetDetent, velocity: Float ->
        settling?.cancel()
        changeDetent(target)
        settling = scope.launch {
            animate(
                initialValue = top,
                targetValue = topOf(target),
                initialVelocity = velocity,
                animationSpec = spring(SETTLE_DAMPING, Spring.StiffnessMediumLow),
            ) { value, _ -> top = value.coerceIn(fullTop, peekTop) }
        }
    }
    val release = { velocity: Float ->
        val thrown = top + velocity * THROW_SECONDS
        moveTo(TripSheetDetent.entries.minBy { abs(topOf(it) - thrown) }, velocity)
    }
    val dragBy = { delta: Float ->
        settling?.cancel()
        val next = (top + delta).coerceIn(fullTop, peekTop)
        val used = next - top
        top = next
        used
    }

    val handOff = remember(frame) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y < 0) {
                    Offset(0f, dragBy(available.y))
                } else {
                    Offset.Zero
                }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0) {
                    Offset(0f, dragBy(available.y))
                } else {
                    Offset.Zero
                }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (top <= fullTop) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }

    val shape = RoundedCornerShape(topStart = BGRadius.sheet, topEnd = BGRadius.sheet)
    Box(Modifier.fillMaxWidth().offset { IntOffset(0, top.roundToInt()) }) {
        Box(
            Modifier
                .offset(y = -creditLift)
                .graphicsLayer { alpha = ((top - fullTop) / fadeDistance.toPx()).coerceIn(0f, 1f) },
        ) { above() }
        Column(
            Modifier
                .fillMaxWidth()
                .height(frame.visibleHeight(TripSheetDetent.Full))
                .shadow(16.dp, shape, ambientColor = Color(0x551F1B16), spotColor = Color(0x551F1B16))
                .clip(shape)
                .background(BG.colors.ground)
                .pointerInput(Unit) { detectTapGestures() }
                .draggable(
                    rememberDraggableState { dragBy(it) },
                    Orientation.Vertical,
                    onDragStopped = { release(it) },
                ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.semantics {
                        contentDescription = "Trips panel"
                        stateDescription = detent.spoken
                        customActions = TripSheetDetent.entries.filter { it != detent }.map { target ->
                            CustomAccessibilityAction("Show ${target.spoken.lowercase()}") {
                                moveTo(target, 0f)
                                true
                            }
                        }
                    },
                ) { SheetPill() }
                header()
            }
            Box(
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val shown = containerPx - top - (containerPx - peekTop)
                        alpha = (shown / fadeDistance.toPx()).coerceIn(0f, 1f)
                    }
                    .nestedScroll(handOff),
            ) { content() }
        }
    }
}
