package com.betterguests.app.data

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListingInsightsTest {
    private val today = LocalDate.of(2026, 12, 1)

    private fun review(rating: Int) = Review("r$rating", "Guest", rating, "", "")

    private fun reviews(count: Int, vararg scores: Pair<ReviewCategory, Double>) =
        ListingReviews(count, 5.0, emptyList(), scores.toMap())

    @Test
    fun reviewScoresSkipCategoriesTheServerLeftOut() {
        val parsed = parseListingReviews(
            JSONObject("""{"count":1,"average":5,"reviews":[],"categories":{"cleanliness":5,"check_in":4.5}}"""),
        )
        assertEquals(
            mapOf(ReviewCategory.Cleanliness to 5.0, ReviewCategory.CheckIn to 4.5),
            parsed.categories,
        )
    }

    @Test
    fun emptySummaryResponseHasNoTextAndNoDate() {
        val summary = parseListingReviewSummary(JSONObject("""{"review_count":0}"""))
        assertEquals("", summary.summary)
        assertEquals("", summary.updated)
    }

    @Test
    fun summaryShowsLabelAndUtcUpdateDay() {
        val summary = ListingReviewSummary("Clean.", 1, "2026-10-20T00:30:00Z")
        assertEquals("AI summary of 1 guest review", summary.label)
        assertEquals("Updated Oct 20", summary.updated)
    }

    @Test
    fun ratingSpreadIsHiddenWhenOnlySomeReviewsArrived() {
        assertTrue(ratingSpread(listOf(review(5)), 2).isEmpty())
        assertEquals(0.5f, ratingSpread(listOf(review(5), review(4)), 2).first().share)
    }

    @Test
    fun praiseNeedsThreeReviewsAndStopsAtTwo() {
        val high = arrayOf(
            ReviewCategory.Location to 5.0,
            ReviewCategory.Cleanliness to 4.9,
            ReviewCategory.Communication to 4.9,
        )
        assertTrue(reviewHighlights(reviews(2, *high)).isEmpty())
        assertEquals(
            listOf(ReviewHighlight.Hosting, ReviewHighlight.Clean),
            reviewHighlights(reviews(3, *high)),
        )
    }

    @Test
    fun rareFindStartsAtThirtySixOfSixtyNightsTaken() {
        assertFalse(isRareFind(listOf(BookedRange(today, today.plusDays(35))), today))
        assertTrue(isRareFind(listOf(BookedRange(today, today.plusDays(36))), today))
    }

    @Test
    fun suggestedDatesStartTomorrowOrAfterBookedNights() {
        val booked = listOf(BookedRange(today.plusDays(1), today.plusDays(4)))
        assertEquals(
            DateSelection(today.plusDays(4), today.plusDays(6)),
            defaultStayDates(DateSelection(), today, booked, 2),
        )
    }

    @Test
    fun chosenDatesStayWhileTheyAreStillOpen() {
        val chosen = DateSelection(today.plusDays(10), today.plusDays(12))
        assertEquals(chosen, defaultStayDates(chosen, today, emptyList(), 1))
    }

    @Test
    fun pastSearchDatesAreReplaced() {
        val past = DateSelection(today.minusDays(5), today.minusDays(2))
        assertEquals(
            DateSelection(today.plusDays(1), today.plusDays(2)),
            defaultStayDates(past, today, emptyList(), 1),
        )
    }

    @Test
    fun bedroomPhotoMatchesItsNumberAndFirstRoomFallsBack() {
        val alts = listOf("Exterior", "Bedroom", "Bedroom 2", "Bedroom 12")
        assertEquals(2, bedroomPhotoIndex(alts, 2))
        assertEquals(1, bedroomPhotoIndex(alts, 1))
        assertNull(bedroomPhotoIndex(alts, 3))
    }

    @Test
    fun photoTourPairsThePhotosBetweenWideOnes() {
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3), listOf(4)), photoRows(5))
    }

    @Test
    fun moneyBackIsCappedAtAQuarterOfTheStayUnlessThereIsACleaningFee() {
        assertEquals(10_000, moneyBackOffer(15_000, 40_000, 0).limitCents)
        assertEquals(15_000, moneyBackOffer(15_000, 0, 0).limitCents)
        assertEquals(8_000, moneyBackOffer(15_000, 40_000, 8_000).limitCents)
    }

    @Test
    fun amenityHighlightsStopAtThree() {
        assertEquals(
            listOf(AmenityHighlight.Parking, AmenityHighlight.Wifi, AmenityHighlight.Pool),
            amenityHighlights(listOf("Outdoor pool", "Wifi", "Free parking")),
        )
    }
}
