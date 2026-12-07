package com.betterguests.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.betterguests.app.data.IdSide
import com.betterguests.app.data.idGuide
import com.betterguests.ui.BG
import com.betterguests.ui.BGMotion
import kotlin.math.roundToInt

private const val ENTER_FROM = 1.08f
private const val LOCKED_SCALE = 0.97f
private const val SWEEP_MS = 1600
private const val SCRIM_ALPHA = 0.45f
private const val LOCKED_FILL_ALPHA = 0.16f
private const val GRID_ALPHA = 0.55f
private const val GRID_COLUMNS = 8

@Composable
fun IdScanOverlay(side: IdSide, locked: Boolean, captured: Boolean) {
    val still = rememberStillMotion()
    val accent = BG.colors.verified
    val fill by animateFloatAsState(if (captured) 1f else 0f, tween(BGMotion.CARD_MS), label = "idFill")
    val entrance = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { entrance.animateTo(1f, tween(BGMotion.CARD_MS * 2, easing = BGMotion.cardEasing)) }
    val squeeze by animateFloatAsState(
        if (locked && !still) LOCKED_SCALE else 1f,
        spring(dampingRatio = 0.6f, stiffness = 380f),
        label = "idLockScale",
    )
    val sweep by rememberInfiniteTransition(label = "idSweep").animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(SWEEP_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "idSweepAt",
    )

    Canvas(Modifier.fillMaxSize()) {
        val rect = idGuide(size.width, size.height, side)
        val guide = Rect(rect.x, rect.y, rect.x + rect.width, rect.y + rect.height)
        val corner = if (side == IdSide.Selfie) guide.width / 2 else 14.dp.toPx()
        val appear = entrance.value
        scale(squeeze * (ENTER_FROM - (ENTER_FROM - 1f) * appear), guide.center) {
            val window = Path().apply { addRoundRect(RoundRect(guide, CornerRadius(corner))) }
            val scrim = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(-size.width, -size.height, size.width * 2, size.height * 2))
                addPath(window)
            }
            drawPath(scrim, Color.Black.copy(alpha = SCRIM_ALPHA * appear))
            if (!locked && !still) drawSweep(window, guide, sweep, accent)
            drawPath(window, accent.copy(alpha = LOCKED_FILL_ALPHA * fill))
            if (fill > 0f) drawGrid(window, guide, accent.copy(alpha = GRID_ALPHA * fill))
            drawPath(window, Color.White.copy(alpha = 0.35f * appear), style = Stroke(1.dp.toPx()))
            val white = Color.White.copy(alpha = appear)
            if (side == IdSide.Selfie) {
                drawPath(window, white, style = Stroke(3.dp.toPx()))
            } else if (!locked) {
                drawBrackets(guide, corner, white)
            }
            if (locked) drawPath(window, accent, style = Stroke(5.dp.toPx()))
        }
    }
}

private fun DrawScope.drawSweep(window: Path, guide: Rect, at: Float, color: Color) {
    val band = guide.height * 0.18f
    val y = guide.top + (guide.height - band) * at
    clipPath(window) {
        drawRect(
            Brush.verticalGradient(
                listOf(color.copy(alpha = 0f), color.copy(alpha = 0.45f), color.copy(alpha = 0f)),
                startY = y,
                endY = y + band,
            ),
            Offset(guide.left, y),
            Size(guide.width, band),
        )
    }
}

private fun DrawScope.drawGrid(window: Path, guide: Rect, color: Color) {
    val cell = guide.width / GRID_COLUMNS
    val line = 1.dp.toPx()
    clipPath(window) {
        for (column in 1 until GRID_COLUMNS) {
            val x = guide.left + column * cell
            drawLine(color, Offset(x, guide.top), Offset(x, guide.bottom), line)
        }
        val rows = (guide.height / cell).roundToInt()
        for (row in 1 until rows) {
            val y = guide.top + row * guide.height / rows
            drawLine(color, Offset(guide.left, y), Offset(guide.right, y), line)
        }
    }
}

private fun DrawScope.drawBrackets(guide: Rect, corner: Float, color: Color) {
    val arm = guide.height * 0.18f
    val stroke = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
    listOf(
        Triple(guide.topLeft, 1f, 1f),
        Triple(guide.topRight, -1f, 1f),
        Triple(guide.bottomLeft, 1f, -1f),
        Triple(guide.bottomRight, -1f, -1f),
    ).forEach { (at, right, down) ->
        val bracket = Path().apply {
            moveTo(at.x, at.y + down * (corner + arm))
            lineTo(at.x, at.y + down * corner)
            quadraticTo(at.x, at.y, at.x + right * corner, at.y)
            lineTo(at.x + right * (corner + arm), at.y)
        }
        drawPath(bracket, color, style = stroke)
    }
}
