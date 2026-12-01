package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import com.betterguests.app.data.DateFlex
import com.betterguests.app.data.DateMode
import com.betterguests.app.data.MonthTile
import com.betterguests.app.data.SearchWhen
import com.betterguests.app.data.StayLength
import com.betterguests.app.data.upcomingMonthTiles
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
private const val WHO_DELAY_MS = 450L
private const val MONTHS_PER_ROW = 3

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
    var time by remember { mutableStateOf(initial.time) }
    val scope = rememberCoroutineScope()
    var advance by remember { mutableStateOf<Job?>(null) }
    val pickDates = { dates: DateSelection ->
        val completed = dates.end != null && time.dates.end == null
        time = time.copy(dates = dates)
        advance?.cancel()
        if (completed) {
            advance = scope.launch {
                delay(WHO_DELAY_MS)
                if (tab == WHEN) tab = WHO
            }
        }
    }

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
                        WHERE -> "Where"
                        WHEN -> "When"
                        else -> "Who"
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
                WHEN -> WhenSection(time, { time = it }, pickDates, Modifier.weight(1f))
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
                    time = SearchWhen()
                    tab = WHERE
                },
                variant = BGButtonVariant.Ghost,
                size = BGButtonSize.Md,
            )
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                BGButton(
                    "Search",
                    { onSearch(SearchCriteria(where.trim(), party, time = time)) },
                    variant = BGButtonVariant.Accent,
                    size = BGButtonSize.Md,
                    leadingIcon = { BGIcon(BGGlyph.Search, color = BG.colors.onAccent) },
                )
            }
        }
    }
}

@Composable
private fun WhenSection(
    time: SearchWhen,
    onChange: (SearchWhen) -> Unit,
    onDates: (DateSelection) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BGSegmented(
            options = DateMode.entries.map { BGSegment(it.name, it.label) },
            value = time.mode.name,
            onValueChange = { picked -> onChange(time.copy(mode = DateMode.valueOf(picked))) },
            label = "Date mode",
        )
        if (time.mode == DateMode.Exact) {
            RangeCalendar(time.dates, onDates, Modifier.weight(1f))
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DateFlex.entries.forEach { option ->
                    Choice(option.label, time.flex == option) { onChange(time.copy(flex = option)) }
                }
            }
        } else {
            FlexibleDates(time, onChange, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FlexibleDates(time: SearchWhen, onChange: (SearchWhen) -> Unit, modifier: Modifier = Modifier) {
    val tiles = remember { upcomingMonthTiles(LocalDate.now()) }
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BlockTitle("Stay for a")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StayLength.entries.forEach { length ->
                    Choice(length.label, time.length == length) { onChange(time.copy(length = length)) }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BlockTitle("Go any time in")
            tiles.chunked(MONTHS_PER_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { tile ->
                        MonthChoice(tile, tile.month in time.months, Modifier.weight(1f)) {
                            onChange(time.toggling(tile.month))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockTitle(text: String) {
    Text(text, style = type(14.sp, weight = FontWeight.Medium), modifier = Modifier.semantics { heading() })
}

@Composable
private fun Choice(label: String, picked: Boolean, onPick: () -> Unit) {
    BGButton(
        label,
        onPick,
        Modifier.semantics { selected = picked },
        variant = if (picked) BGButtonVariant.Dark else BGButtonVariant.Secondary,
        size = BGButtonSize.Sm,
    )
}

@Composable
private fun MonthChoice(tile: MonthTile, picked: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(BGRadius.chip)
    Column(
        modifier
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(if (picked) BG.colors.sunken else BG.colors.card)
            .border(if (picked) 2.dp else 1.dp, if (picked) BG.colors.ink else BG.colors.hairline, shape)
            .toggleable(picked, role = Role.Checkbox) { onToggle() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        BGIcon(BGGlyph.Calendar, size = 16.dp)
        Text(tile.label, style = type(13.sp, weight = FontWeight.Medium))
        Text("${tile.year}", style = type(11.sp, BG.colors.ink2))
    }
}
