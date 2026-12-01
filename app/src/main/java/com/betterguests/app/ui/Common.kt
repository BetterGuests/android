package com.betterguests.app.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import com.betterguests.ui.BG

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
fun RemotePhoto(
    url: String?,
    modifier: Modifier = Modifier,
    description: String? = null,
    onError: () -> Unit = {},
) {
    Box(modifier.background(BG.colors.sunken)) {
        if (url != null) {
            AsyncImage(
                url,
                description,
                Modifier.fillMaxSize(),
                onError = { onError() },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
fun StatusBarScrim(visible: Boolean, modifier: Modifier = Modifier) {
    if (visible) {
        Box(
            modifier
                .fillMaxWidth()
                .wrapContentHeight(Alignment.Top)
                .background(BG.colors.ground)
                .windowInsetsTopHeight(WindowInsets.statusBars),
        )
    }
}

@Composable
fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val darkIcons = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            if (darkIcons != null) controller.isAppearanceLightStatusBars = darkIcons
        }
    }
}

@Composable
fun SheetPill() {
    Box(
        Modifier
            .padding(top = 8.dp)
            .size(width = 36.dp, height = 5.dp)
            .background(BG.colors.clear, CircleShape),
    )
}
