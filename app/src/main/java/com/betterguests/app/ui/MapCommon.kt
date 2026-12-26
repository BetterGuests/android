package com.betterguests.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.coet.map.COETMapPalette

const val STAY_ZOOM = 14.5
const val STAY_PITCH = 0.55
private const val PIN_GRID = 24f
private const val PIN_PATH =
    "M12 22.2s-7.6-6.7-7.6-12.6a7.6 7.6 0 0 1 15.2 0c0 5.9-7.6 12.6-7.6 12.6z"

val mapPalette = COETMapPalette(
    sky = Color(0xFFDBE9F6),
    horizon = Color(0xFFF1F5F8),
    land = Color(0xFFF4F5F3),
    residential = Color(0xFFECEEEC),
    park = Color(0xFFC8E8BD),
    water = Color(0xFF9FD0F3),
    waterLabel = Color(0xFF3B729F),
    shade = Color(0xFFAEB5B9),
    paper = Color(0xFFFFFFFF),
    roadMajor = Color(0xFFFBE0A0),
    roadMinor = Color(0xFFFFFFFF),
    casing = Color(0xFFD3D6D6),
    boundary = Color(0xFFB9AEBD),
    building = Color(0xFFE2E4E3),
    label = Color(0xFF4A4A4C),
    labelStrong = Color(0xFF1C1C1E),
    halo = Color(0xFFFFFFFF),
)

@Composable
fun HousePin(label: String) {
    Box(
        Modifier
            .size(44.dp)
            .shadow(8.dp, CircleShape)
            .background(BG.colors.primary, CircleShape)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        BGIcon(BGGlyph.House, size = 22.dp, color = BG.colors.onPrimary, strokeWidth = 2.2f)
    }
}

@Composable
fun PlacePin(label: String, active: Boolean, onClick: () -> Unit) {
    val size = if (active) 46.dp else 36.dp
    Box(
        Modifier
            .size(size)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.BottomCenter,
    ) {
        PinShape(BG.colors.accent, BG.colors.onAccent, size)
    }
}

@Composable
private fun PinShape(body: Color, hole: Color, size: Dp) {
    val shape = remember { PathParser().parsePathString(PIN_PATH).toPath() }
    Canvas(Modifier.size(size)) {
        val unit = this.size.minDimension / PIN_GRID
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(shape, body)
            drawPath(shape, hole, style = Stroke(1.4f))
            drawCircle(hole, radius = 2.8f, center = Offset(12f, 9.6f))
        }
    }
}

@Composable
fun MapPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, glyph: BGGlyph? = null) {
    Row(
        modifier
            .height(44.dp)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(BG.colors.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) BGIcon(glyph, size = 16.dp)
        Text(label, style = type(14.sp, weight = FontWeight.Medium), maxLines = 1)
    }
}
