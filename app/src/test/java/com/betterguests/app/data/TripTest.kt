package com.betterguests.app.data

import java.time.Instant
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

    private fun cashBack(extra: String = "", statuses: List<String> = listOf("todo", "todo")) = parseGuestCashBack(
        JSONObject(
            """{"verified":true,"can_earn":true,"cap_cents":9000,"bundles":[{"key":"k","label":"Kitchen",
            "amount_cents":10000,"tasks":[${statuses.joinToString(",") { """{"status":"$it"}""" }}]}]$extra}""",
        ),
    )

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
    fun cancellingABookingSendsTheRefundThatWasShown() = runBlocking {
        server.reply(200, "{}")

        member.cancelStay("b1", 80_000)

        val sent = server.received()
        assertEquals("/api/v1/bookings/b1/cancellation", sent.path)
        assertEquals(80_000, JSONObject(sent.body).getInt("refund_cents"))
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
    fun reviewRemindersAndNewsUseTheirRoutes() = runBlocking {
        server.reply(
            200,
            """{"pending":[{"booking_id":"b1","listing_title":"Casita","role":"host","subject_name":"Sam"}]}""",
        )
        server.reply(200, """{"notifications":[]}""")
        server.reply(204)

        val pending = member.pendingReviews().single()
        member.notifications()
        member.markNotificationRead("n1")

        assertEquals("Review Sam", pending.title)
        assertEquals("Casita", pending.detail)
        assertEquals("/api/v1/reviews/pending", server.received().path)
        assertEquals("/api/v1/notifications", server.received().path)
        assertEquals("/api/v1/notifications/n1/read", server.received().path)
    }

    @Test
    fun theCancelWarningStatesTheRefundAndTheCleaningFee() {
        val options = terms("""{"role":"guest","amount_cents":80000,"refund_cents":44500,"cleaning_fee_cents":9000}""")

        assertEquals(
            "You get back $445 of $800.\nThat includes your whole $90 cleaning fee.",
            options.warning("America/Phoenix"),
        )
    }

    @Test
    fun aHostIsWarnedAboutThePauseRule() {
        val warning = terms("""{"role":"host","refund_cents":80000}""").warning("")

        assertTrue(warning.endsWith("Three cancellations in 12 months pause the listing."))
    }

    @Test
    fun aCancelledStaySaysWhereTheMoneyIs() {
        fun outcome(by: String, refund: Int, status: String) = terms(
            """{"cancellation":{"cancelled_by":"$by","refund_cents":$refund,"refund_status":"$status"}}""",
        ).cancellation!!.outcome(viewerIsGuest = true)

        assertEquals("$10 is on its way back to your card.", outcome("host", 1000, "pending"))
        assertEquals("$10 was refunded to your card.", outcome("host", 1000, "succeeded"))
        assertEquals("$10 was returned to you another way.", outcome("host", 1000, "returned"))
        assertEquals("No charge was made.", outcome("expired", 0, ""))
        assertEquals("No refund was due.", outcome("guest", 0, ""))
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
    fun theFirstCheckoutStepDependsOnTheWindowAndPhotos() {
        assertEquals(CheckoutStep.Locked, openingStep(CheckoutWindow.NotYet, 0))
        assertEquals(CheckoutStep.Items, openingStep(CheckoutWindow.Open, 0))
        assertEquals(CheckoutStep.Leave, openingStep(CheckoutWindow.Open, 1))
        assertEquals(CheckoutStep.Review, openingStep(CheckoutWindow.Done, 2))
    }

    @Test
    fun theChecklistComesFromLinesOrSentencesAndFallsBack() {
        assertEquals(listOf("Towels in hamper", "Lock up"), checkoutChecklist("1. Towels in hamper\n- Lock up"))
        assertEquals(listOf("Take out trash.", "Lock the door."), checkoutChecklist("Take out trash. Lock the door."))
        assertEquals(DEFAULT_CHECKOUT_ITEMS, checkoutChecklist("  "))
    }

    @Test
    fun photosOnTrackEarnTheirShareUpToTheCap() {
        val half = cashBack(statuses = listOf("checking", "todo"))

        assertEquals(5_000L, half.onTrackCents)
        assertEquals(1, half.photosToTake)
        assertEquals(9_000L, half.maxBackCents)
        assertTrue(half.capNote.startsWith("Bundles add up to $100."))
        assertEquals("$50 waiting on your host.", half.headline)
    }

    @Test
    fun theFinalHeadlineFollowsTheRefund() {
        val paid = cashBack(""","earned_cents":3750,"settlement_status":"settled"""")
        val failed = cashBack(""","earned_cents":3750,"cashback_refund":"failed"""", listOf("approved", "approved"))

        assertEquals("$37.50 back.", paid.headline)
        assertEquals("It was sent to your card.", paid.deliveryLine)
        assertEquals("$90 did not reach your card.", failed.headline)
    }

    @Test
    fun onlyAnUnseenUnreadGuestPayoutIsCelebrated() {
        val items = parseNotifications(
            JSONObject(
                """{"notifications":[
                {"id":"old","role":"guest","kind":"cashback_paid","title":"$5 back","read_at":"2026-12-01T00:00:00Z"},
                {"id":"host","role":"host","kind":"cashback_paid","title":"$6"},
                {"id":"n1","booking_id":"b1","role":"guest","kind":"cashback_earned","title":"$37.50 is coming"},
                {"id":"n2","booking_id":"b1","role":"guest","kind":"review_published","title":"Review"}]}""",
            ),
        )

        val news = pickCelebration(items, emptySet())!!

        assertEquals("n1", news.notificationId)
        assertEquals("$37.50", news.amount)
        assertTrue(news.hostReviewed)
        assertNull(pickCelebration(items, setOf("n1")))
    }
}
