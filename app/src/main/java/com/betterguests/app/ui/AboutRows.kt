package com.betterguests.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.betterguests.ui.BGRow

@Composable
fun AboutRows(onPage: (String) -> Unit) {
    var showsGuide by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        BGRow("Help center", onClick = { onPage("help") })
        BGRow("How cashback works", onClick = { showsGuide = true })
        BGRow("Trust and safety", onClick = { onPage("trust") })
        BGRow("Terms", onClick = { onPage("terms") })
        BGRow("Privacy", onClick = { onPage("privacy") })
        BGRow("Cookies", onClick = { onPage("cookies") })
        BGRow("Task policy", onClick = { onPage("task-policy") })
        BGRow("Copyright", onClick = { onPage("dmca") })
        BGRow("Accessibility", onClick = { onPage("accessibility") })
        BGRow("Identity verification", onClick = { onPage("identity-verification") })
        BGRow("Email preferences", onClick = { onPage("email-preferences") })
    }
    if (showsGuide) GuideSheet(Guide.Cashback) { showsGuide = false }
}
