package com.betterguests.app

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import com.betterguests.app.data.ListingReads
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.currentRoute

object DebugTools {
    val gallery: (@Composable () -> Unit)? = { ComponentGallery() }

    fun fixtures(context: Context): StaysSource? = FixtureStaysSource(context.applicationContext)

    fun listingReads(context: Context): ListingReads? = FixtureListingReads(context.applicationContext)

    fun sessions(context: Context): SessionProvider? = SampleSessionProvider(context.applicationContext)

    fun preview(context: Context, intent: Intent): SessionProvider? =
        intent.getStringExtra(AUTH_PREVIEW)?.let(::PreviewSessionProvider)

    fun authPreviewRequested(intent: Intent): Boolean = intent.hasExtra(AUTH_PREVIEW)

    fun startRoute(intent: Intent, sessions: SessionProvider): String? {
        val route = intent.getStringExtra(ROUTE) ?: return null
        (sessions as? SampleSessionProvider)?.signIn()
        return currentRoute(route)
    }

    private const val AUTH_PREVIEW = "authPreview"
    private const val ROUTE = "route"
}
