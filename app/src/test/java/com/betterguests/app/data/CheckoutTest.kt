package com.betterguests.app.data

import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckoutTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun stay(phase: String) = parseTripStay(
        JSONObject("""{"phase":"$phase","check_out_at":"2026-12-14T18:00:00Z","time_zone":"UTC"}"""),
    )

    private fun cashBack(vararg bundles: List<String>): GuestCashBack {
        var chore = 0
        val json = bundles.mapIndexed { index, statuses ->
            val tasks = statuses.joinToString(",") { """{"key":"c${chore++}","label":"Chore","status":"$it"}""" }
            """{"key":"b$index","label":"Room $index","amount_cents":5000,"tasks":[$tasks]}"""
        }
        return parseGuestCashBack(
            JSONObject(
                """{"verified":true,"can_earn":true,"cap_cents":15000,"expected_cents":2500,
                "photos_open_at":"2026-12-14T00:00:00Z","photos_close_at":"2026-12-15T18:00:00Z",
                "bundles":[${json.joinToString(",")}]}""",
            ),
        )
    }

    @Test
    fun onlyTheFromPhotosQueryEntersThroughPhotos() {
        assertEquals(CheckoutEntry.Photos, CheckoutEntry.from("photos"))
        assertEquals(CheckoutEntry.Checkout, CheckoutEntry.from(null))
        assertEquals(CheckoutEntry.Checkout, CheckoutEntry.from("trip"))
        assertEquals("trip/b1/checkout", checkoutRoute("b1"))
        assertEquals("trip/b1/checkout?from=photos", checkoutRoute("b1", CheckoutEntry.Photos))
    }

    @Test
    fun theOldTasksRouteOpensCashBackPhotos() {
        assertEquals("trip/b1/checkout?from=photos", currentRoute("trip/b1/tasks"))
        assertEquals("trip/b1/checkout", currentRoute("trip/b1/checkout"))
        assertEquals("trips", currentRoute("trips"))
    }

    @Test
    fun cashBackPhotosOpenFromCheckInUntilAfterTheStay() {
        listOf("check_in_open", "checked_in", "checked_out", "completed")
            .forEach { assertTrue(it, showsCashBackPhotos(stay(it))) }
        listOf("awaiting_confirmation", "upcoming", "arrival_ready", "cancelled")
            .forEach { assertFalse(it, showsCashBackPhotos(stay(it))) }
    }

    @Test
    fun cashBackPhotosOpensTheCameraTipsWhilePhotosCanStillEarn() {
        assertEquals(CheckoutStep.Coach, photosStep(4, canEarn = true, verified = true))
    }

    @Test
    fun cashBackPhotosAsksAnUnverifiedGuestToVerifyFirst() {
        assertEquals(CheckoutStep.Offer, photosStep(4, canEarn = false, verified = false))
    }

    @Test
    fun cashBackPhotosShowsWhatWasSentWhenNothingIsLeftOrTheWindowIsShut() {
        assertEquals(CheckoutStep.Sent, photosStep(0, canEarn = true, verified = true))
        assertEquals(CheckoutStep.Sent, photosStep(4, canEarn = false, verified = true))
    }

    @Test
    fun theLastPhotoLeadsBackIntoCheckoutOrToTheSentList() {
        CheckoutWindow.entries.forEach {
            assertEquals(CheckoutStep.Leave, stepAfterPhotos(CheckoutEntry.Checkout, it))
        }
        assertEquals(CheckoutStep.Leave, stepAfterPhotos(CheckoutEntry.Photos, CheckoutWindow.Open))
        assertEquals(CheckoutStep.Review, stepAfterPhotos(CheckoutEntry.Photos, CheckoutWindow.Done))
        assertEquals(CheckoutStep.Sent, stepAfterPhotos(CheckoutEntry.Photos, CheckoutWindow.NotYet))
        assertEquals(CheckoutStep.Sent, stepAfterPhotos(CheckoutEntry.Photos, CheckoutWindow.None))
    }

    @Test
    fun decliningPhotosReturnsToTheTripUnlessCheckoutIsOpen() {
        assertTrue(skippingPhotosLeaves(CheckoutEntry.Photos, CheckoutWindow.NotYet))
        assertTrue(skippingPhotosLeaves(CheckoutEntry.Photos, CheckoutWindow.Done))
        assertFalse(skippingPhotosLeaves(CheckoutEntry.Photos, CheckoutWindow.Open))
        assertFalse(skippingPhotosLeaves(CheckoutEntry.Checkout, CheckoutWindow.Done))
    }

    @Test
    fun aSentBundleSaysWhereItsPhotosStand() {
        val bundles = cashBack(
            listOf("todo", "todo"),
            listOf("checking", "todo"),
            listOf("checking", "approved"),
            listOf("approved"),
            listOf("rejected", "checking"),
        ).bundles

        assertEquals(
            listOf(
                "0 of 2 sent",
                "1 of 2 sent",
                "2 of 2 sent",
                "Accepted by your host",
                "Your host did not accept a photo",
            ),
            bundles.map { it.line },
        )
    }

    @Test
    fun onlyRejectedPhotosWithAReasonAreListed() {
        val bundle = parseGuestCashBack(
            JSONObject(
                """{"bundles":[{"tasks":[
                {"label":"Beds","status":"rejected","note":"Still made."},
                {"label":"Towels","status":"retake"},
                {"label":"Trash","status":"approved","note":"Thanks."}]}]}""",
            ),
        ).bundles.single()

        assertEquals(listOf("Beds: Still made."), bundle.rejectedNotes)
    }

    @Test
    fun theSentListNoteFollowsThePhotoWindow() {
        fun note(at: String, status: String = "todo") =
            cashBack(listOf(status)).photosNote(Instant.parse(at), ZoneOffset.UTC)

        assertEquals("Photos open Dec 14, 12:00 AM.", note("2026-12-13T10:00:00Z"))
        assertEquals("Send the rest by Dec 15, 6:00 PM.", note("2026-12-14T10:00:00Z"))
        assertEquals("", note("2026-12-14T10:00:00Z", "checking"))
        assertEquals("The photo window for this stay has closed.", note("2026-12-15T18:00:00Z", "checking"))
    }

    @Test
    fun onlyUnsentPhotosJoinTheQueueInBundleOrder() {
        val queue = cashBack(listOf("checking", "todo"), listOf("rejected"), listOf("todo")).queue

        assertEquals(listOf("c1", "c3"), queue.map { it.chore.key })
    }

    @Test
    fun leavingBeforeCheckingInChecksInFirst() = runBlocking {
        val body = """{"phase":"checked_out"}"""
        repeat(3) { server.reply(200, body) }

        leaveStay(member, "b1", "check_in_open")
        leaveStay(member, "b1", "checked_in")

        assertEquals(
            listOf("check-in", "check-out", "check-out"),
            List(3) { server.received().path.substringAfterLast('/') },
        )
    }

    @Test
    fun checkingInPostsNothingAndReadsTheNewStay() = runBlocking {
        server.reply(200, """{"phase":"checked_in","can_check_in":false}""")

        val stay = member.checkIn("b1")

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/bookings/b1/check-in", sent.path)
        assertEquals("", sent.body)
        assertEquals("checked_in", stay.phase)
    }

    @Test
    fun cashBackIsReadFromTheBookingRoute() = runBlocking {
        server.reply(200, """{"bundles":[]}""")

        member.guestCashBack("b1")

        assertEquals("/api/v1/bookings/b1/cashback", server.received().path)
    }

    @Test
    fun aRestoredCheckoutReturnsToItsStep() {
        assertEquals(CheckoutStep.Photos, resumedStep(CheckoutStep.Photos, CheckoutWindow.Open, 1))
        assertEquals(CheckoutStep.Items, resumedStep(null, CheckoutWindow.Open, 0))
        assertEquals(CheckoutStep.Review, resumedStep(CheckoutStep.Photos, CheckoutWindow.Done, 1))
        assertEquals(CheckoutStep.Done, resumedStep(CheckoutStep.Done, CheckoutWindow.Done, 1))
        assertEquals(CheckoutStep.Locked, resumedStep(CheckoutStep.Photos, CheckoutWindow.NotYet, 0))
        assertEquals(CheckoutStep.Leave, resumedStep(CheckoutStep.Locked, CheckoutWindow.Open, 1))
    }
}
