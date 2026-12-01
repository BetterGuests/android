package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG

private val contactShadow = Shadow(radius = 2.dp, color = Color(0x0F1F1B16), offset = DpOffset(0.dp, 1.dp))
private val liftShadow =
    Shadow(radius = 32.dp, color = Color(0x2E1F1B16), spread = (-12).dp, offset = DpOffset(0.dp, 12.dp))
private val darkLiftShadow =
    Shadow(radius = 50.dp, color = Color(0x99000000), spread = (-20).dp, offset = DpOffset(0.dp, 20.dp))
private val darkRing = Color(0x0FFAF8F3)

@Composable
fun Modifier.restingPanel(shape: Shape): Modifier = if (BG.colors.isDark) {
    background(BG.colors.card, shape).border(1.dp, darkRing, shape)
} else {
    dropShadow(shape, contactShadow).background(BG.colors.card, shape)
}

@Composable
fun Modifier.raisedPanel(shape: Shape): Modifier = if (BG.colors.isDark) {
    dropShadow(shape, darkLiftShadow).background(BG.colors.card, shape).border(1.dp, darkRing, shape)
} else {
    dropShadow(shape, liftShadow).dropShadow(shape, contactShadow).background(BG.colors.card, shape)
}
