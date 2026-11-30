package com.betterguests.app

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.StaysSource

object DebugTools {
    val gallery: (@Composable () -> Unit)? = null

    @Suppress("UNUSED_PARAMETER")
    fun fixtures(context: Context): StaysSource? = null

    @Suppress("UNUSED_PARAMETER")
    fun sessions(context: Context): SessionProvider? = null

    @Suppress("UNUSED_PARAMETER")
    fun preview(context: Context, intent: Intent): SessionProvider? = null

    @Suppress("UNUSED_PARAMETER")
    fun authPreviewRequested(intent: Intent): Boolean = false
}
