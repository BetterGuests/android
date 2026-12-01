package com.betterguests.app.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG

private const val VIEW_WIDTH = 300f
private const val VIEW_HEIGHT = 400f
private const val THIN_ALPHA = 0.8f
private const val DEGREES_SIZE = 40f
private const val DEGREES_BASELINE = 214f

private class Outline(val strong: String, val thin: String = "", val label: String = "")

private fun box(x: Int, y: Int, width: Int, height: Int, radius: Int) =
    "M${x + radius} ${y}h${width - 2 * radius}a$radius $radius 0 0 1 $radius ${radius}v${height - 2 * radius}" +
        "a$radius $radius 0 0 1 -$radius ${radius}h-${width - 2 * radius}a$radius $radius 0 0 1 -$radius -$radius" +
        "v-${height - 2 * radius}a$radius $radius 0 0 1 $radius -${radius}z"

private fun ring(x: Int, y: Int, radius: Int) =
    "M${x - radius} ${y}a$radius $radius 0 1 0 ${2 * radius} 0a$radius $radius 0 1 0 -${2 * radius} 0z"

private val outlines = mapOf(
    "run_dishwasher" to Outline(
        "M30 70h240" + box(50, 78, 200, 190, 8) + "M50 268l-26 96h252l-26-96M66 128h168M66 210h168",
        (80..224 step 24).joinToString("") { "M$it 128v-26M$it 210v-30" } +
            ring(104, 104, 12) + ring(190, 186, 16) + "M60 330h180",
    ),
    "empty_fridge" to Outline(
        box(48, 30, 150, 340, 10) + "M198 34l70 26v290l-70 20M60 110h126M60 180h126M60 250h126M60 310h126",
        "M212 120l42 12M212 200l42 10M212 280l42 8" + ring(122, 52, 6),
    ),
    "wipe_counters" to Outline(
        "M20 120h260M20 210l40-50h180l40 50zM20 210v150h260V210",
        "M20 150h260M100 220v140M200 220v140M84 290h8M208 290h8M200 120v-40h40",
    ),
    "strip_beds" to Outline(
        box(70, 52, 160, 60, 12) + "M64 112h172l34 190H30zM214 318l10 64h52l10-64z",
        "M30 302v40M270 302v40M30 342h240M84 150h132M76 200h148M68 250h164" +
            "M220 318c10-18 26-6 34-20 8 10 20 4 30 20",
    ),
    "towels_in_hamper" to Outline(
        "M66 150h168l-24 220H90zM80 150c10-40 50-50 70-22 22-36 64-24 72 22",
        "M70 186h160M110 150c8-20 30-24 40-10M160 150c6-14 26-18 36-4M108 200v150M150 200v150M192 200v150",
    ),
    "take_out_trash" to Outline(
        "M70 140h160l-16 230H86zM64 128h172v12H64zM64 128l20-92h160l-8 92",
        "M104 140c10 24 82 24 92 0M136 128c4-14 24-14 28 0" + ring(98, 376, 10) + ring(202, 376, 10),
    ),
    "lights_thermostat" to Outline(
        box(60, 90, 180, 220, 24) + ring(150, 200, 70),
        ring(150, 200, 52) + "M110 290h80",
        "72°",
    ),
)

private val corners = Outline("M30 80V40h40M230 40h40v40M270 320v40h-40M70 360H30v-40")

@Composable
fun TaskGhost(taskKey: String, modifier: Modifier = Modifier) {
    val outline = outlines[taskKey] ?: corners
    val strong = remember(outline) { PathParser().parsePathString(outline.strong).toPath() }
    val thin = remember(outline) { PathParser().parsePathString(outline.thin).toPath() }
    val ink = BG.colors.sandInk
    Canvas(modifier) {
        val scale = minOf(size.width / VIEW_WIDTH, size.height / VIEW_HEIGHT)
        val placed = Matrix().apply {
            translate((size.width - VIEW_WIDTH * scale) / 2, (size.height - VIEW_HEIGHT * scale) / 2)
            scale(scale, scale)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
        fun line(path: Path, width: Float, alpha: Float) {
            drawPath(
                Path().apply {
                    addPath(path)
                    transform(placed)
                },
                ink,
                alpha = alpha,
                style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dash),
            )
        }
        line(strong, 1.6.dp.toPx(), 1f)
        line(thin, 1.1.dp.toPx(), THIN_ALPHA)
        if (outline.label.isNotEmpty()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.toArgb()
                textSize = DEGREES_SIZE * scale
                textAlign = Paint.Align.CENTER
            }
            drawIntoCanvas {
                it.nativeCanvas.drawText(
                    outline.label,
                    size.width / 2,
                    (size.height - VIEW_HEIGHT * scale) / 2 + DEGREES_BASELINE * scale,
                    paint,
                )
            }
        }
    }
}
