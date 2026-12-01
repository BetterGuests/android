package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.MAX_DECLINE_REASON
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGRadius

@Composable
fun DenyReason(guestName: String, reason: String, enabled: Boolean, onChange: (String) -> Unit) {
    val question = "Why are you denying $guestName?"
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            reason,
            { onChange(it.take(MAX_DECLINE_REASON)) },
            enabled = enabled,
            textStyle = type(16.sp),
            cursorBrush = SolidColor(BG.colors.ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            decorationBox = { input ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(question, style = type(15.sp, weight = FontWeight.Medium))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 118.dp)
                            .background(BG.colors.sunken, RoundedCornerShape(BGRadius.input))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        input()
                    }
                }
            },
        )
        Text("$guestName will see this. Their card hold is released.", style = type(15.sp, BG.colors.ink2))
    }
}

@Composable
fun Problem(message: String, modifier: Modifier = Modifier) {
    Text(
        message,
        style = type(14.sp, BG.colors.error),
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
fun IdLapsed(onVerify: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Problem("Verify your ID again to approve bookings.")
        BGButton("Verify my ID", onVerify, fullWidth = true)
    }
}
