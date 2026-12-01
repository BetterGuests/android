package com.betterguests.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.rememberBGErrorToast

@Composable
fun OneShotErrorToast(message: String?, onShown: () -> Unit) {
    val toast = rememberBGErrorToast()
    LaunchedEffect(message) {
        if (message != null) {
            toast.show(message)
            onShown()
        }
    }
    BGErrorToast(toast)
}
