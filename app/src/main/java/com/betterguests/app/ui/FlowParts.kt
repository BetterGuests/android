package com.betterguests.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCelebration
import com.betterguests.ui.BGCelebrationLayer
import com.betterguests.ui.BGCelebrationRequest
import com.betterguests.ui.BGDivider
import com.betterguests.ui.BGRadius
import com.betterguests.ui.rememberBGCelebrationState

val flowCardShape = RoundedCornerShape(BGRadius.card)

@Composable
fun FlowPage(dock: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = dock,
        )
    }
}

@Composable
fun FlowTitle(text: String) {
    Text(
        text,
        style = type(36.sp, weight = FontWeight.Medium, lineHeight = 38.sp).copy(letterSpacing = (-0.05).em),
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
fun FlowLede(text: String) {
    Text(text, style = type(16.sp, BG.colors.ink2, lineHeight = 23.sp))
}

@Composable
fun FlowRows(rows: List<Pair<String, String>>, earnedRow: Int? = null) {
    Column(Modifier.fillMaxWidth().restingPanel(flowCardShape).padding(horizontal = 16.dp, vertical = 4.dp)) {
        rows.forEachIndexed { index, (label, value) ->
            if (index > 0) BGDivider()
            Row(
                Modifier.fillMaxWidth().padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(label, style = type(15.sp, BG.colors.ink2), modifier = Modifier.weight(1f))
                Text(
                    value,
                    style = type(
                        15.sp,
                        if (index == earnedRow) BG.colors.verifiedInk else BG.colors.ink,
                        FontWeight.SemiBold,
                    ).copy(textAlign = TextAlign.End),
                )
            }
        }
    }
}

@Composable
fun FlowDock(label: String, onClick: () -> Unit, loading: Boolean = false) {
    BGButton(label, onClick, loading = loading, fullWidth = true)
}

@Composable
fun FlowQuiet(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    BGButton(label, onClick, variant = BGButtonVariant.Ghost, size = BGButtonSize.Sm, enabled = enabled)
}

@Composable
fun FlowMoneyRain() {
    val rain = rememberBGCelebrationState()
    LaunchedEffect(rain) { rain.play(BGCelebrationRequest(BGCelebration.MoneyRain)) }
    BGCelebrationLayer(rain)
}
