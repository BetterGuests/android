package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class CheckoutTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun stay(phase: String) = parseTripStay(
        JSONObject("""{"phase":"$phase","check_out_at":"2026-12-14T18:00:00Z","time_zone":"UTC"}"""),
    )

    @Test
    fun theCheckoutRouteHasNoQuery() {
        assertEquals("trip/b1/checkout", checkoutRoute("b1"))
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
    fun aRestoredCheckoutReturnsToItsStep() {
        assertEquals(CheckoutStep.Leave, resumedStep(CheckoutStep.Leave, CheckoutWindow.Open))
        assertEquals(CheckoutStep.Items, resumedStep(null, CheckoutWindow.Open))
        assertEquals(CheckoutStep.Review, resumedStep(CheckoutStep.Leave, CheckoutWindow.Done))
        assertEquals(CheckoutStep.Done, resumedStep(CheckoutStep.Done, CheckoutWindow.Done))
        assertEquals(CheckoutStep.Locked, resumedStep(CheckoutStep.Leave, CheckoutWindow.NotYet))
        assertEquals(CheckoutStep.Items, resumedStep(CheckoutStep.Locked, CheckoutWindow.Open))
    }
}
