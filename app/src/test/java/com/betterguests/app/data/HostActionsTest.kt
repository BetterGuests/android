package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val REQUEST = """{"id":"b1","status":"requested","role":"host",
    "guest_name":"Sam T.","starts_on":"2026-12-10","ends_on":"2026-12-12","nights":2,"total_cents":24000}"""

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

    @Test
    fun requestsComeFromTheBookingRequestsRoute() = runBlocking {
        server.reply(200, """{"bookings":[$REQUEST]}""")

        val requests = member.hostRequests()

        assertEquals("/api/v1/hosting/booking-requests", server.received().path)
        assertEquals(listOf("b1"), requests.map(Booking::id))
    }

    @Test
    fun approvingPostsToTheApproveRoute() = runBlocking {
        server.reply(200, answered("confirmed"))

        val outcome = answerRequest(member, request, Verdict.Accept) as RequestOutcome.Decided

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/hosting/bookings/b1/approve", sent.path)
        assertEquals(BookingStatus.Confirmed, outcome.booking.status)
        assertEquals("Approved. Sam T. is confirmed.", outcome.notice)
    }

    @Test
    fun denyingSendsTheTrimmedReason() = runBlocking {
        server.reply(200, answered("declined"))

        val outcome =
            answerRequest(member, request, Verdict.Reject, "  Dates are taken ") as RequestOutcome.Decided

        val sent = server.received()
        assertEquals("/api/v1/hosting/bookings/b1/decline", sent.path)
        assertEquals("Dates are taken", JSONObject(sent.body).getString("reason"))
        assertEquals("Request from Sam T. denied.", outcome.notice)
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
        val outcome = refused(502, """{"error":"server exploded"}""", Verdict.Reject)

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. Something went wrong. Try again."),
            outcome,
        )
    }

    @Test
    fun anUnreachableServerReadsAsOffline() = runBlocking {
        val offline = HttpMemberSource(ApiClient(""))

        val outcome = answerRequest(offline, request, Verdict.Accept)

        assertEquals(
            RequestOutcome.Refused("We could not update Sam T.’s request. You are offline. Try again."),
            outcome,
        )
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
    fun hostsReadHostWordsForEveryStatus() {
        fun label(status: BookingStatus) = request.copy(status = status).hostStatusLabel

        assertEquals("Waiting for your answer", label(BookingStatus.Requested))
        assertEquals("Request denied", label(BookingStatus.Declined))
        assertEquals("Booking cancelled", label(BookingStatus.Cancelled))
        assertEquals("Confirmed", label(BookingStatus.Confirmed))
        assertEquals("Finished", label(BookingStatus.Completed))
    }
}
