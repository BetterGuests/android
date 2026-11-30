package com.betterguests.app

import android.app.Application
import com.betterguests.app.data.ClerkSessionProvider
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.SignedOutSessionProvider
import com.clerk.api.Clerk

class BetterGuestsApp : Application() {
    val sessions: SessionProvider by lazy {
        val key = BuildConfig.CLERK_PUBLISHABLE_KEY
        if (key.isEmpty()) {
            DebugTools.sessions(this) ?: SignedOutSessionProvider
        } else {
            Clerk.initialize(this, key)
            ClerkSessionProvider(this, BuildConfig.API_BASE_URL)
        }
    }
}
