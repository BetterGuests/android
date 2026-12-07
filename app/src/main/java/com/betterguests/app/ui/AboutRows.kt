package com.betterguests.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.betterguests.ui.BGRow

@Composable
fun AboutRows(onPage: (String) -> Unit, onFeedback: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        onFeedback?.let { BGRow("Send feedback or report a bug", onClick = it) }
        BGRow("Help center", onClick = { onPage("help") })
        BGRow("Trust and safety", onClick = { onPage("trust") })
        BGRow("Terms", onClick = { onPage("terms") })
        BGRow("Privacy", onClick = { onPage("privacy") })
        BGRow("Cookies", onClick = { onPage("cookies") })
        BGRow("Copyright", onClick = { onPage("dmca") })
        BGRow("Accessibility", onClick = { onPage("accessibility") })
        BGRow("Identity verification", onClick = { onPage("identity-verification") })
        BGRow("Email preferences", onClick = { onPage("email-preferences") })
    }
}
