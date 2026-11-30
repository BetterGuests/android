package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant

@Composable
fun type(
    size: TextUnit,
    color: Color = BG.colors.ink,
    weight: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextStyle = TextStyle(
    fontFamily = BG.fonts.sans,
    fontSize = size,
    color = color,
    fontWeight = weight,
    lineHeight = lineHeight,
)

@Composable
fun RemotePhoto(url: String?, modifier: Modifier = Modifier, description: String? = null) {
    Box(modifier.background(BG.colors.sunken)) {
        if (url != null) {
            AsyncImage(url, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
fun StatusBarScrim(visible: Boolean, modifier: Modifier = Modifier) {
    if (visible) {
        Box(modifier.fillMaxWidth().background(BG.colors.ground).statusBarsPadding())
    }
}

@Composable
fun StateScreen(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = type(24.sp, weight = FontWeight.Medium).copy(textAlign = TextAlign.Center))
        Text(message, style = type(15.sp, BG.colors.ink2).copy(textAlign = TextAlign.Center))
        if (actionLabel != null) {
            BGButton(actionLabel, onAction, variant = BGButtonVariant.Secondary, size = BGButtonSize.Md)
        }
    }
}
