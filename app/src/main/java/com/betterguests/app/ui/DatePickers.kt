package com.betterguests.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.GuestCounts
import com.betterguests.ui.BG
import com.betterguests.ui.BGDivider
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MONTH_COUNT = 12
private const val DAYS_PER_WEEK = 7
private const val MAX_PARTY = 16
private const val MAX_INFANTS = 5
private const val MAX_PETS = 5

private val weekdays = listOf("S", "M", "T", "W", "T", "F", "S")
private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
private val spokenDay = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

@Composable
fun RangeCalendar(
    selection: DateSelection,
    onSelect: (DateSelection) -> Unit,
    modifier: Modifier = Modifier,
    booked: List<BookedRange> = emptyList(),
    minimumNights: Int = 1,
) {
    val today = remember { LocalDate.now() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            weekdays.forEach {
                Text(
                    it,
                    style = type(12.sp, BG.colors.ink3, FontWeight.Medium).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            items(MONTH_COUNT) { offset ->
                val first = today.withDayOfMonth(1).plusMonths(offset.toLong())
                Month(first, today, selection, booked, minimumNights, onSelect)
            }
        }
    }
}

@Composable
private fun Month(
    first: LocalDate,
    today: LocalDate,
    selection: DateSelection,
    booked: List<BookedRange>,
    minimumNights: Int,
    onSelect: (DateSelection) -> Unit,
) {
    val leading = first.dayOfWeek.value % DAYS_PER_WEEK
    val days = List<LocalDate?>(leading) { null } + List(first.lengthOfMonth()) { first.plusDays(it.toLong()) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            monthTitle.format(first),
            style = type(16.sp, weight = FontWeight.Medium),
            modifier = Modifier.padding(bottom = 6.dp).semantics { heading() },
        )
        days.chunked(DAYS_PER_WEEK).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        DayCell(day, today, selection, booked, minimumNights, onSelect, Modifier.weight(1f))
                    }
                }
                repeat(DAYS_PER_WEEK - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    today: LocalDate,
    selection: DateSelection,
    booked: List<BookedRange>,
    minimumNights: Int,
    onSelect: (DateSelection) -> Unit,
    modifier: Modifier,
) {
    val isStart = selection.start == day
    val isEnd = selection.end == day
    val isEdge = isStart || isEnd
    val isBetween = selection.start != null && selection.end != null && day > selection.start && day < selection.end
    val isDisabled = day < today ||
        (!isEdge && selection.isUnavailable(day, booked)) ||
        selection.isTooShort(day, minimumNights)
    val inRange = selection.end != null && (isBetween || isEdge)
    val colors = BG.colors
    Box(
        modifier
            .height(44.dp)
            .clickable(enabled = !isDisabled, role = Role.Button) { onSelect(selection.picking(day, booked)) }
            .semantics {
                contentDescription = spokenDay.format(day) + if (isDisabled) ", unavailable" else ""
                selected = isEdge || isBetween
            },
        contentAlignment = Alignment.Center,
    ) {
        if (inRange) {
            Row(Modifier.fillMaxWidth().height(44.dp)) {
                Box(Modifier.weight(1f).height(44.dp).background(if (isStart) colors.card.copy(alpha = 0f) else colors.sunken))
                Box(Modifier.weight(1f).height(44.dp).background(if (isEnd) colors.card.copy(alpha = 0f) else colors.sunken))
            }
        }
        if (isEdge) Box(Modifier.size(44.dp).clip(CircleShape).background(colors.primary))
        Text(
            "${day.dayOfMonth}",
            style = type(
                15.sp,
                if (isEdge) colors.onPrimary else if (isDisabled) colors.ink3 else colors.ink,
                if (isEdge) FontWeight.SemiBold else FontWeight.Normal,
            ).copy(textDecoration = if (isDisabled && day >= today) TextDecoration.LineThrough else null),
            modifier = Modifier.alpha(if (isDisabled) 0.55f else 1f),
        )
    }
}

@Composable
fun GuestSteppers(
    party: GuestCounts,
    onChange: (GuestCounts) -> Unit,
    maximum: Int = MAX_PARTY,
    minimumAdults: Int = 0,
    petsAllowed: Boolean = true,
) {
    Column {
        StepperRow("Adults", "13 or older", party.adults, minimumAdults, party.seated < maximum, false) {
            onChange(party.copy(adults = it))
        }
        StepperRow("Children", "2 to 12", party.children, 0, party.seated < maximum) {
            onChange(party.copy(children = it))
        }
        StepperRow("Infants", "Under 2", party.infants, 0, party.infants < MAX_INFANTS) {
            onChange(party.copy(infants = it))
        }
        StepperRow("Pets", "Service animals welcome", party.pets, 0, petsAllowed && party.pets < MAX_PETS) {
            onChange(party.copy(pets = it))
        }
    }
}

@Composable
private fun StepperRow(
    title: String,
    hint: String,
    value: Int,
    minimum: Int,
    canAdd: Boolean,
    divider: Boolean = true,
    onChange: (Int) -> Unit,
) {
    if (divider) BGDivider()
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = type(15.sp, weight = FontWeight.Medium))
            Text(hint, style = type(13.sp, BG.colors.ink2))
        }
        RoundStep("−", "Fewer ${title.lowercase()}", value > minimum) { onChange(value - 1) }
        Text(
            "$value",
            style = type(15.sp).copy(textAlign = TextAlign.Center),
            modifier = Modifier.widthIn(min = 24.dp),
        )
        RoundStep("+", "More ${title.lowercase()}", canAdd) { onChange(value + 1) }
    }
}

@Composable
internal fun RoundStep(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).border(1.dp, BG.colors.secondaryBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(symbol, style = type(18.sp))
        }
    }
}
