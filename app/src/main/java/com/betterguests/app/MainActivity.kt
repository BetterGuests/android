package com.betterguests.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import com.betterguests.app.data.ApiClient
import com.betterguests.app.data.HttpStaysSource
import com.betterguests.app.ui.AppShell
import com.betterguests.ui.BGTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val baseUrl = BuildConfig.API_BASE_URL
        val fixtures = if (baseUrl.isEmpty()) DebugTools.fixtures(this) else null
        val source = fixtures ?: HttpStaysSource(ApiClient(baseUrl))
        val sessions = DebugTools.preview(this, intent) ?: (application as BetterGuestsApp).sessions
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                BGTheme { AppShell(source, sessions, DebugTools.authPreviewRequested(intent)) }
            }
        }
    }
}
