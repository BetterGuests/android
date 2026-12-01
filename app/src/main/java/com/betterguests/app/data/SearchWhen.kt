package com.betterguests.app.data

import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private const val MONTHS_OFFERED = 12L

enum class DateMode(val label: String) {
    Exact("Dates"),
    Flexible("Flexible"),
}

enum class DateFlex(val label: String, val days: Int) {
    Exact("Exact dates", 0),
    One("± 1 day", 1),
    Two("± 2 days", 2),
    Three("± 3 days", 3),
    Week("± 7 days", 7),
}

enum class StayLength(val label: String) {
    Weekend("Weekend"),
    Week("Week"),
    Month("Month"),
}

data class MonthTile(val month: Month, val year: Int) {
    val label: String = month.getDisplayName(TextStyle.FULL, Locale.US)
}

fun upcomingMonthTiles(today: LocalDate): List<MonthTile> {
    val first = YearMonth.from(today)
    return (0 until MONTHS_OFFERED).map { offset ->
        val next = first.plusMonths(offset)
        MonthTile(next.month, next.year)
    }
}

data class SearchWhen(
    val mode: DateMode = DateMode.Exact,
    val dates: DateSelection = DateSelection(),
    val flex: DateFlex = DateFlex.Exact,
    val length: StayLength = StayLength.Weekend,
    val months: List<Month> = emptyList(),
) {
    val chosenDates: DateSelection get() = if (mode == DateMode.Exact) dates else DateSelection()

    val text: String
        get() = when {
            mode == DateMode.Flexible -> {
                val stay = "A ${length.label.lowercase()}"
                val names = months.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.US) }
                if (names.isEmpty()) stay else "$stay in $names"
            }
            dates.start == null -> ""
            flex == DateFlex.Exact -> dates.summary
            else -> "${dates.summary} (± ${flex.days})"
        }

    fun toggling(month: Month): SearchWhen =
        copy(months = if (month in months) months - month else months + month)
}
