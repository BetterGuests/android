package com.betterguests.app.data

import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val dates = DateSelection(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 13))

class SearchWhenTest {
    @Test
    fun exactDatesReadAsARangeWithTheirFlexibility() {
        assertEquals("", SearchWhen().text)
        assertEquals("Dec 11 – Dec 13", SearchWhen(dates = dates).text)
        assertEquals("Dec 11 – Dec 13 (± 2)", SearchWhen(dates = dates, flex = DateFlex.Two).text)
    }

    @Test
    fun flexibleStaysNameTheLengthAndMonthsInPickOrder() {
        val flexible = SearchWhen(mode = DateMode.Flexible)

        assertEquals("A weekend", flexible.text)
        val picked = flexible.copy(length = StayLength.Week).toggling(Month.MARCH).toggling(Month.APRIL)
        assertEquals("A week in Mar, Apr", picked.text)
        assertEquals("A week in Apr", picked.toggling(Month.MARCH).text)
    }

    @Test
    fun flexibleStaysCarryNoDatesIntoAListing() {
        assertNull(SearchWhen(mode = DateMode.Flexible, dates = dates).chosenDates.start)
        assertEquals(dates, SearchWhen(dates = dates).chosenDates)
    }

    @Test
    fun twelveMonthsStartFromThisOne() {
        val tiles = upcomingMonthTiles(LocalDate.of(2026, 12, 31))

        assertEquals(12, tiles.size)
        assertEquals(MonthTile(Month.DECEMBER, 2026), tiles.first())
        assertEquals(MonthTile(Month.NOVEMBER, 2027), tiles.last())
    }
}
