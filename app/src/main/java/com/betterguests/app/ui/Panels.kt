package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.betterguests.ui.BG

private val edgeShadow = Shadow(radius = 0.dp, color = Color(0x121F1B16), spread = 1.dp)
private val contactShadow = Shadow(radius = 3.dp, color = Color(0x1A1F1B16), offset = DpOffset(0.dp, 1.dp))
private val liftShadow =
    Shadow(radius = 36.dp, color = Color(0x471F1B16), spread = (-12).dp, offset = DpOffset(0.dp, 16.dp))

@Composable
fun Modifier.raisedPanel(shape: Shape): Modifier =
    dropShadow(shape, liftShadow)
        .dropShadow(shape, contactShadow)
        .dropShadow(shape, edgeShadow)
        .background(BG.colors.card, shape)
