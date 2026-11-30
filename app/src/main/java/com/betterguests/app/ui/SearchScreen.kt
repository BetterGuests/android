package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.GuestCounts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.ui.BG
import com.betterguests.ui.BGButton
import com.betterguests.ui.BGButtonSize
import com.betterguests.ui.BGButtonVariant
import com.betterguests.ui.BGCloseButton
import com.betterguests.ui.BGGlyph
import com.betterguests.ui.BGIcon
import com.betterguests.ui.BGRadius
import com.betterguests.ui.BGRow
import com.betterguests.ui.BGSegment
import com.betterguests.ui.BGSegmented
import com.betterguests.ui.BGTextField

private const val WHERE = "where"
private const val WHEN = "when"
private const val WHO = "who"

private val destinations = listOf(
    "Anywhere in the US" to "",
    "Sedona" to "Sedona",
    "Scottsdale" to "Scottsdale",
    "Paradise Valley" to "Paradise Valley",
    "Lake Havasu City" to "Lake Havasu City",
    "Flagstaff" to "Flagstaff",
)

@Composable
fun SearchScreen(initial: SearchCriteria, onClose: () -> Unit, onSearch: (SearchCriteria) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(WHERE) }
    var where by rememberSaveable { mutableStateOf(initial.where) }
    var party by remember { mutableStateOf(initial.party) }
    var dates by remember { mutableStateOf(initial.dates) }
    var flex by rememberSaveable { mutableStateOf(initial.flex) }

    Column(
        Modifier.fillMaxSize().background(BG.colors.ground).statusBarsPadding().navigationBarsPadding().imePadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BGSegmented(
            options = listOf(BGSegment(WHERE, "Where"), BGSegment(WHEN, "When"), BGSegment(WHO, "Who")),
            value = tab,
            onValueChange = { tab = it },
            label = "Search",
        )
        val card = RoundedCornerShape(BGRadius.card)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .shadow(4.dp, card)
                .background(BG.colors.card, card)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (tab) {
                        WHERE -> "Where?"
                        WHEN -> "When’s your trip?"
                        else -> "Who’s coming?"
                    },
                    style = type(24.sp, weight = FontWeight.Medium),
                    modifier = Modifier.weight(1f),
                )
                BGCloseButton(onClose, label = "Close search")
            }
            when (tab) {
                WHERE -> Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BGTextField(value = where, onValueChange = { where = it }, label = "Search locations")
                    Text("Suggested destinations", style = type(13.sp, BG.colors.ink2))
                    Column {
                        destinations.forEach { (label, value) ->
                            BGRow(
                                label,
                                divider = false,
                                onClick = {
                                    where = value
                                    tab = WHEN
                                },
                                leading = { BGIcon(BGGlyph.Pin, color = BG.colors.ink2) },
                            )
                        }
                    }
                }
                WHEN -> {
                    RangeCalendar(dates, { dates = it }, Modifier.weight(1f))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DateFlex.entries.forEach { option ->
                            BGButton(
                                option.label,
                                { flex = option },
                                Modifier.semantics { selected = flex == option },
                                variant = if (flex == option) BGButtonVariant.Dark else BGButtonVariant.Secondary,
                                size = BGButtonSize.Sm,
                            )
                        }
                    }
                    StubNote("Dates carry into booking. They don't filter results yet.")
                }
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    GuestSteppers(party, { party = it })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BGButton(
                "Clear all",
                {
                    where = ""
                    party = GuestCounts()
                    dates = DateSelection()
                    flex = DateFlex.Exact
                    tab = WHERE
                },
                variant = BGButtonVariant.Ghost,
                size = BGButtonSize.Md,
            )
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                BGButton(
                    "Search",
                    { onSearch(SearchCriteria(where.trim(), party, dates = dates, flex = flex)) },
                    variant = BGButtonVariant.Accent,
                    size = BGButtonSize.Md,
                    leadingIcon = { BGIcon(BGGlyph.Search, color = BG.colors.onAccent) },
                )
            }
        }
    }
}
