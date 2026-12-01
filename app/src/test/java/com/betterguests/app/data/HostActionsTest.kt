package com.betterguests.app.data

import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val REQUEST = """{"id":"b1","status":"requested","payment_status":"authorized","role":"host",
    "guest_name":"Sam T.","starts_on":"2026-12-10","ends_on":"2026-12-12","nights":2,"total_cents":24000}"""

private val before: Instant = Instant.parse("2026-12-01T00:00:00Z")
private val after: Instant = Instant.parse("2026-12-20T00:00:00Z")

class HostActionsTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))
    private val request = parseBooking(JSONObject(REQUEST))

    @After
    fun stop() = server.close()

    private fun answered(status: String) = JSONObject(REQUEST).put("status", status).toString()

    private fun refused(status: Int, body: String, verdict: Verdict = Verdict.Accept): RequestOutcome {
        server.reply(status, body)
        return runBlocking { answerRequest(member, request, verdict, "no") }
    }

    private fun trip(vararg statuses: String, fee: Long = 0, settlement: String = "", refund: String = "") =
        parseHostCashBack(
            JSONObject(
                """{"settles_at":"2026-12-14T18:00:00Z","cleaning_fee_cents":$fee,"cap_cents":9000,
                "expected_cents":6000,"earned_cents":3000,"settlement_status":"$settlement",
                "cashback_refund":"$refund","bundles":[{"label":"Kitchen","tasks":[${
                    statuses.mapIndexed { index, status ->
                        """{"key":"k$index","label":"L","status":"$status","submission_id":"s$index"}"""
                    }.joinToString(",")
                }]}]}""",
            ),
        )

    @Test
    fun requestsComeFromTheBookingRequestsRoute() = runBlocking {
        server.reply(200, """{"bookings":[$REQUEST]}""")

        val requests = member.hostRequests()

        assertEquals("/api/v1/hosting/booking-requests", server.received().path)
        assertEquals(listOf("b1"), requests.map(Booking::id))
    }

    @Test
    fun approvingPostsToTheApproveRoute() = runBlocking {
        server.reply(200, answered("pending"))

        val outcome = answerRequest(member, request, Verdict.Accept) as RequestOutcome.Decided

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/hosting/bookings/b1/approve", sent.path)
        assertEquals(BookingStatus.Pending, outcome.booking.status)
        assertEquals("Approved. Sam T. can pay now.", outcome.notice)
    }

    @Test
    fun denyingSendsTheTrimmedReason() = runBlocking {
        server.reply(200, answered("declined"))

        val outcome =
            answerRequest(member, request, Verdict.Reject, "  Dates are taken ") as RequestOutcome.Decided

        val sent = server.received()
        assertEquals("/api/v1/hosting/bookings/b1/decline", sent.path)
        assertEquals("Dates are taken", JSONObject(sent.body).getString("reason"))
        assertEquals("Denied. Sam T. was told and your dates are free again.", outcome.notice)
    }

    @Test
    fun aLapsedIdCheckAsksTheHostToVerify() {
        val outcome = refused(403, """{"error":"verify","code":"verification_required"}""")

        assertEquals(RequestOutcome.IdRequired, outcome)
    }

    @Test
    fun anotherForbiddenAnswerShowsItsOwnReason() {
        val outcome = refused(403, """{"error":"this account is suspended","code":"banned"}""")

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. This account is suspended."),
            outcome,
        )
    }

    @Test
    fun aConflictRepeatsTheServerReasonAsASentence() {
        val outcome = refused(409, """{"error":"booking is not awaiting approval"}""")

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. Booking is not awaiting approval."),
            outcome,
        )
    }

    @Test
    fun aServerFaultIsNotRepeatedToTheHost() {
        val outcome = refused(502, """{"error":"stripe exploded"}""", Verdict.Reject)

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. Something broke on our side. Try again."),
            outcome,
        )
    }

    @Test
    fun anUnreachableServerReadsAsOffline() = runBlocking {
        val offline = HttpMemberSource(ApiClient(""))

        val outcome = answerRequest(offline, request, Verdict.Accept)

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. You seem to be offline. Try again."),
            outcome,
        )
    }

    @Test
    fun acceptingAPhotoSendsOnlyTheDecisionAndAnEmptyNote() = runBlocking {
        server.reply(200, """{"submission":{}}""")

        val outcome = sendPhotoReview(member, "s1", PhotoDecision.Approve, "ignored", false)

        val sent = server.received()
        val body = JSONObject(sent.body)
        assertEquals("/api/v1/cashback/submissions/s1/review", sent.path)
        assertEquals(setOf("decision", "note"), body.keys().asSequence().toSet())
        assertEquals("approve", body.getString("decision"))
        assertEquals("", body.getString("note"))
        assertEquals(PhotoOutcome.Reviewed("Accepted."), outcome)
    }

    @Test
    fun rejectingAPhotoSendsTheNoteAndExplainsTheMoney() = runBlocking {
        server.reply(200, "{}")
        server.reply(200, "{}")

        val cashBack = sendPhotoReview(member, "s1", PhotoDecision.Reject, " Still dirty ", false)
        val fee = sendPhotoReview(member, "s1", PhotoDecision.Reject, "Still dirty", true)

        val body = JSONObject(server.received().body)
        assertEquals("reject", body.getString("decision"))
        assertEquals("Still dirty", body.getString("note"))
        assertEquals(PhotoOutcome.Reviewed("Rejected. This photo will not pay cash back."), cashBack)
        assertEquals(PhotoOutcome.Reviewed("Rejected. You keep this share of the cleaning fee."), fee)
    }

    @Test
    fun aClosedReviewShowsTheServerReason() = runBlocking {
        server.reply(409, """{"error":"review is closed"}""")

        val outcome = sendPhotoReview(member, "s1", PhotoDecision.Approve, "", false)

        assertEquals(PhotoOutcome.Refused("review is closed"), outcome)
    }

    @Test
    fun guestStandingIsReadForTheBooking() = runBlocking {
        server.reply(200, """{"count":3,"average":4.6667,"reviews":[]}""")
        server.reply(200, """{"summary":" Tidy. ","review_count":3,"updated_at":"2026-03-03T23:30:00Z"}""")

        val reviews = member.guestReviews("b1")
        val summary = member.guestReviewSummary("b1")

        assertEquals("/api/v1/hosting/bookings/b1/guest-reviews", server.received().path)
        assertEquals("/api/v1/hosting/bookings/b1/guest-reviews/summary", server.received().path)
        assertEquals("★ 4.7 · 3 host reviews", hostRatingLine(reviews))
        assertEquals("Tidy.", summary.summary)
        assertEquals("AI summary of 3 host reviews", summary.label)
        assertEquals("Updated Mar 3", summary.updated)
    }

    @Test
    fun aSummaryWithoutADateHidesTheUpdatedLine() {
        assertEquals("", parseReviewSummary(JSONObject("""{"review_count":1}""")).updated)
    }

    @Test
    fun aSwipeCommitsAtTheShorterOfAShareOfTheCardOrTheCap() {
        assertNull(verdictFor(139f, 420f))
        assertEquals(Verdict.Accept, verdictFor(140f, 420f))
        assertEquals(Verdict.Reject, verdictFor(-70f, 200f))
        assertNull(verdictFor(-69f, 200f))
        assertNull(verdictFor(500f, 0f))
    }

    @Test
    fun skippedRequestsGoToTheBackInTheOrderSkipped() {
        val requests = listOf("a", "b", "c").map { request.copy(id = it) }

        val order = queueOrder(requests, listOf("b", "gone", "a"))

        assertEquals(listOf("c", "b", "a"), order.map(Booking::id))
    }

    @Test
    fun onlyAHeldCardCanBeApproved() {
        assertEquals(true, request.isApprovable)
        assertEquals(false, request.copy(paymentStatus = "pending").isApprovable)
        assertEquals("We are still confirming the hold on their card.", request.copy(paymentStatus = "").hostRequestNote)
    }

    @Test
    fun theReviewLedeFollowsThePhotos() {
        assertEquals("No photos sent yet.", reviewLede(trip("todo"), "Mon", before))
        assertEquals("All photos reviewed.", reviewLede(trip("approved", "todo"), "Mon", before))
        assertEquals("Review closed on Mon.", reviewLede(trip("checking"), "Mon", after))
        assertEquals(
            "Reject anything not done by Mon. After that, photos you have not rejected count and their " +
                "cash back comes out of your payout.",
            reviewLede(trip("checking"), "Mon", before),
        )
    }

    @Test
    fun aReviewedPhotoLeavesTheQueue() {
        val marked = trip("checking", "checking").marking("s0", PhotoDecision.Approve)

        assertEquals(listOf("s1"), marked.waiting.map { it.task.submissionId })
    }

    @Test
    fun theMoneyLineAdmitsAnUndeliveredRefund() {
        assertEquals("Cash back on track", trip("todo").moneyBackLine)
        assertEquals("Cleaning fee returned", trip("todo", fee = 9000, settlement = "settled").moneyBackLine)

        val waiting = trip("todo", settlement = "settled", refund = "failed")

        assertEquals("Cash back not yet delivered", waiting.moneyBackLine)
        assertEquals(6000L, waiting.moneyBackCents)
    }

    @Test
    fun hostsReadHostWordsForEveryStatus() {
        fun label(status: BookingStatus, payment: String = "") =
            request.copy(status = status, paymentStatus = payment).hostStatusLabel

        assertEquals("Waiting for your answer", label(BookingStatus.Requested, "authorized"))
        assertEquals("Waiting for payment", label(BookingStatus.Pending))
        assertEquals("Request approved", label(BookingStatus.Pending, "authorized"))
        assertEquals("Request approved", label(BookingStatus.Pending, "succeeded"))
        assertEquals("Request denied", label(BookingStatus.Declined))
        assertEquals("Booking cancelled", label(BookingStatus.Cancelled))
        assertEquals("Confirmed", label(BookingStatus.Confirmed))
        assertEquals("Finished", label(BookingStatus.Completed))
    }

    @Test
    fun theGuestsThreadIsFoundByItsBooking() = runBlocking {
        server.reply(
            200,
            """{"conversations":[{"id":"c9","stay":{"booking_id":"other"}},
                {"id":"c1","stay":{"booking_id":"b1"}}]}""",
        )

        assertEquals(ThreadLookup.Found("c1"), findThread(member, "b1"))
    }

    @Test
    fun aBookingWithoutAThreadIsMissingRatherThanFailed() = runBlocking {
        server.reply(200, """{"conversations":[]}""")

        assertEquals(ThreadLookup.Missing, findThread(member, "b1"))
    }

    @Test
    fun aThreadLookupThatCannotLoadFails() = runBlocking {
        server.reply(500)

        assertEquals(ThreadLookup.Failed, findThread(member, "b1"))
    }
}
