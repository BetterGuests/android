package com.betterguests.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant

val tabBarClearance = 104.dp

@Composable
fun EmptyState(
    @DrawableRes art: Int,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().heightIn(min = 360.dp).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(art), contentDescription = null, modifier = Modifier.size(160.dp))
        Text(
            title,
            style = type(28.sp, weight = FontWeight.Medium, lineHeight = 31.sp)
                .copy(letterSpacing = (-0.06).em, textAlign = TextAlign.Center),
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        Text(
            message,
            style = type(16.sp, BG.colors.ink2, lineHeight = 24.sp).copy(textAlign = TextAlign.Center),
            modifier = Modifier.widthIn(max = 340.dp),
        )
        if (actionLabel != null) {
            BGButton(
                actionLabel,
                onAction,
                Modifier.padding(top = 20.dp),
                variant = BGButtonVariant.Secondary,
                size = BGButtonSize.Md,
            )
        }
    }
}

@Composable
fun StubNote(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        style = type(13.sp, BG.colors.ink3).copy(textAlign = TextAlign.Center),
        modifier = modifier.fillMaxWidth(),
    )
}
