package com.betterguests.app

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.StaysSource

object DebugTools {
    val gallery: (@Composable () -> Unit)? = { ComponentGallery() }

    fun fixtures(context: Context): StaysSource? = FixtureStaysSource(context.applicationContext)

    fun sessions(context: Context): SessionProvider? = SampleSessionProvider(context.applicationContext)

    fun preview(context: Context, intent: Intent): SessionProvider? =
        intent.getStringExtra(AUTH_PREVIEW)?.let(::PreviewSessionProvider)

    fun authPreviewRequested(intent: Intent): Boolean = intent.hasExtra(AUTH_PREVIEW)

    private const val AUTH_PREVIEW = "authPreview"
}
