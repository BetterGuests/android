package com.betterguests.app.data

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val STAY = """{"phase":"checked_in","check_out_at":"2026-12-14T18:00:00Z"}"""
private const val BOOKING = """{"id":"b1","status":"confirmed","role":"guest","host_name":"Jordan",
    "starts_on":"2026-12-11","ends_on":"2026-12-14"}"""

private val earlier: Instant = Instant.parse("2026-12-14T10:00:00Z")
private val opened: Instant = Instant.parse("2026-12-14T16:00:00Z")

class TripTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun terms(json: String) = parseCancellationOptions(JSONObject(json))

    private fun reviews(extra: String) = parseBookingReviews(JSONObject("{$extra}"))

    @Test
    fun cancellingARequestPostsToTheCancelRoute() = runBlocking {
        server.reply(200, BOOKING)

        member.cancelRequest("b1")

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/bookings/b1/cancel", sent.path)
        assertEquals("", sent.body)
    }

    @Test
    fun cancellingABookingPostsWithoutABody() = runBlocking {
        server.reply(200, "{}")

        member.cancelStay("b1")

        val sent = server.received()
        assertEquals("/api/v1/bookings/b1/cancellation", sent.path)
        assertEquals("", sent.body)
    }

    @Test
    fun requestingABookingPostsTheDatesAndTheShownTotal() = runBlocking {
        server.reply(201, """{"id":"b2","status":"requested","role":"guest","total_cents":42400}""")

        val booking = member.requestBooking("l1", LocalDate.parse("2027-01-08"), LocalDate.parse("2027-01-10"), 42_400)

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/bookings", sent.path)
        val body = JSONObject(sent.body)
        assertEquals("l1", body.getString("listing_id"))
        assertEquals("2027-01-08", body.getString("starts_on"))
        assertEquals("2027-01-10", body.getString("ends_on"))
        assertEquals(42_400, body.getInt("expected_total_cents"))
        assertEquals(BookingStatus.Requested, booking.status)
    }

    @Test
    fun aRequestedTripWaitsForTheHostAndCanBeWithdrawn() {
        val booking = parseBooking(JSONObject(BOOKING).put("status", "requested"))

        val card = tripCard(booking, null)

        assertEquals("Waiting for Jordan", card.headline)
        assertTrue(card.canWithdraw)
        assertEquals(TripAction.None, card.action)
    }

    @Test
    fun anOldPendingStatusReadsAsRequested() {
        assertEquals(BookingStatus.Requested, BookingStatus.of("pending"))
    }

    @Test
    fun leavingAStayPostsToCheckInThenCheckOut() = runBlocking {
        server.reply(200, STAY)
        server.reply(200, STAY)

        member.checkIn("b1")
        member.checkOut("b1")

        assertEquals("/api/v1/bookings/b1/check-in", server.received().path)
        assertEquals("/api/v1/bookings/b1/check-out", server.received().path)
    }

    @Test
    fun reviewRemindersUseTheirRoute() = runBlocking {
        server.reply(
            200,
            """{"pending":[{"booking_id":"b1","listing_title":"Casita","role":"host","subject_name":"Sam"}]}""",
        )

        val pending = member.pendingReviews().single()

        assertEquals("Review Sam", pending.title)
        assertEquals("Casita", pending.detail)
        assertEquals("/api/v1/reviews/pending", server.received().path)
    }

    @Test
    fun aHostIsWarnedAboutThePauseRule() {
        val warning = terms("""{"role":"host"}""").warning

        assertTrue(warning.endsWith("Three cancellations in 12 months pause the listing."))
    }

    @Test
    fun aCancelledStayNamesWhoCancelled() {
        fun headline(by: String) =
            terms("""{"cancellation":{"cancelled_by":"$by"}}""").cancellation!!.headline

        assertEquals("The host cancelled", headline("host"))
        assertEquals("The request ran out of time", headline("expired"))
        assertEquals("The guest cancelled", headline("guest"))
    }

    @Test
    fun theTripCardAsksForAReviewOnceTheStayIsDone() {
        val booking = parseBooking(JSONObject(BOOKING))
        val stay = parseTripStay(JSONObject("""{"phase":"completed"}"""))

        assertEquals(TripAction.Review, tripCard(booking, stay, reviews(""""can_review":true""")).action)
        assertEquals(TripAction.SeeReviews, tripCard(booking, stay, reviews(""""mine":{}""")).action)
        assertEquals(TripAction.Rebook, tripCard(booking, stay, null).action)
    }

    @Test
    fun checkoutOpensThreeHoursBeforeLeaving() {
        val stay = parseTripStay(JSONObject(STAY))

        assertEquals(CheckoutWindow.NotYet, checkoutWindow(stay, earlier))
        assertEquals(CheckoutWindow.Open, checkoutWindow(stay, opened))
        assertEquals(CheckoutWindow.Done, checkoutWindow(stay.copy(phase = "checked_out"), opened))
        assertEquals("5h", timeUntil(stay.checkOutOpensAt, earlier))
        assertFalse(showsCheckout(stay.copy(phase = "upcoming"), null))
    }

    @Test
    fun theFirstCheckoutStepDependsOnTheWindow() {
        assertEquals(CheckoutStep.Locked, openingStep(CheckoutWindow.NotYet))
        assertEquals(CheckoutStep.Items, openingStep(CheckoutWindow.Open))
        assertEquals(CheckoutStep.Review, openingStep(CheckoutWindow.Done))
    }

    @Test
    fun theChecklistComesFromLinesOrSentencesAndFallsBack() {
        assertEquals(listOf("Towels in hamper", "Lock up"), checkoutChecklist("1. Towels in hamper\n- Lock up"))
        assertEquals(listOf("Take out trash.", "Lock the door."), checkoutChecklist("Take out trash. Lock the door."))
        assertEquals(DEFAULT_CHECKOUT_ITEMS, checkoutChecklist("  "))
    }
}
