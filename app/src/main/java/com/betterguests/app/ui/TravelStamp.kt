package com.betterguests.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.Booking
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stampMonth = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

private enum class StampShape(val glyph: BGGlyph, val tilt: Float) {
    Hexagon(BGGlyph.Mountain, -3f),
    Ticket(BGGlyph.House, 2f),
    Oval(BGGlyph.Sun, -1.5f),
    Arch(BGGlyph.Waves, 2.5f),
}

@Composable
fun TravelStamp(trip: Booking, index: Int, modifier: Modifier = Modifier) {
    val shape = StampShape.entries[index % StampShape.entries.size]
    val inks = listOf(BG.colors.accent, BG.colors.sandInk, BG.colors.error, BG.colors.ink2)
    val ink = inks[index % inks.size]
    val month = runCatching { stampMonth.format(LocalDate.parse(trip.endsOn)) }.getOrDefault("")
    val city = trip.listingPlace.substringBefore(',').trim().ifEmpty { trip.listingTitle }

    Column(
        modifier.width(168.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(Modifier.padding(bottom = 8.dp).size(168.dp, 132.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                rotate(shape.tilt) {
                    val inset = 6.dp.toPx()
                    drawPath(
                        outline(shape, size, inset),
                        ink,
                        style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round),
                    )
                }
            }
            Column(
                Modifier.padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    city,
                    style = type(17.sp, ink, FontWeight.SemiBold, 20.sp).copy(textAlign = TextAlign.Center),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                BGIcon(shape.glyph, size = 38.dp, color = ink, strokeWidth = 1.5f)
            }
        }
        Text(
            trip.listingPlace,
            style = type(13.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center),
            maxLines = 2,
        )
        Text(month, style = type(12.sp, BG.colors.ink3))
    }
}

private fun outline(shape: StampShape, size: Size, inset: Float): Path {
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    val shoulder = size.width * 0.18f
    return Path().apply {
        when (shape) {
            StampShape.Hexagon -> {
                moveTo(left + shoulder, top)
                lineTo(right - shoulder, top)
                lineTo(right, size.height / 2)
                lineTo(right - shoulder, bottom)
                lineTo(left + shoulder, bottom)
                lineTo(left, size.height / 2)
                close()
            }
            StampShape.Ticket -> addRoundRect(
                RoundRect(Rect(left, top, right, bottom), CornerRadius(inset * 2.5f)),
            )
            StampShape.Oval -> addOval(Rect(Offset(left, top), Offset(right, bottom)))
            StampShape.Arch -> {
                moveTo(left, bottom)
                lineTo(left, size.height * 0.45f)
                cubicTo(left, top - inset, right, top - inset, right, size.height * 0.45f)
                lineTo(right, bottom)
                close()
            }
        }
    }
}
