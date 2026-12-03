package com.betterguests.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import org.json.JSONObject

data class BookedRange(val start: LocalDate, val end: LocalDate) {
    fun covers(night: LocalDate): Boolean = night >= start && night < end

    fun overlaps(from: LocalDate, to: LocalDate): Boolean = from < end && to > start
}

fun parseBookedDates(json: JSONObject): List<BookedRange> = json.optJSONArray("booked").objects().mapNotNull {
    val start = parseDay(it.text("starts_on"))
    val end = parseDay(it.text("ends_on"))
    if (start == null || end == null) null else BookedRange(start, end)
}

fun parseDay(iso: String): LocalDate? = runCatching { LocalDate.parse(iso.take(10)) }.getOrNull()

private val shortDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)

fun formatShortDay(day: LocalDate): String = shortDay.format(day)

data class DateSelection(val start: LocalDate? = null, val end: LocalDate? = null) {
    val nights: Int = if (start != null && end != null) ChronoUnit.DAYS.between(start, end).toInt() else 0

    val summary: String = when {
        start == null -> ""
        end == null -> formatShortDay(start)
        else -> "${formatShortDay(start)} – ${formatShortDay(end)}"
    }

    private fun completesStay(day: LocalDate, booked: List<BookedRange>): Boolean =
        start != null && end == null && day > start && booked.none { it.overlaps(start, day) }

    fun isUnavailable(day: LocalDate, booked: List<BookedRange>): Boolean =
        booked.any { it.covers(day) } && !completesStay(day, booked)

    fun isTooShort(day: LocalDate, minimumNights: Int): Boolean =
        start != null && end == null && day > start && ChronoUnit.DAYS.between(start, day) < minimumNights

    fun picking(day: LocalDate, booked: List<BookedRange>): DateSelection = when {
        completesStay(day, booked) -> DateSelection(start, day)
        booked.any { it.covers(day) } -> this
        else -> DateSelection(day, null)
    }
}

data class GuestCounts(val adults: Int = 0, val children: Int = 0, val infants: Int = 0, val pets: Int = 0) {
    val seated: Int = adults + children

    val summary: String = listOfNotNull(
        counted(seated, "guest"),
        counted(infants, "infant"),
        counted(pets, "pet"),
    ).joinToString(", ")

    private fun counted(count: Int, word: String): String? =
        if (count > 0) "$count $word${if (count == 1) "" else "s"}" else null
}
