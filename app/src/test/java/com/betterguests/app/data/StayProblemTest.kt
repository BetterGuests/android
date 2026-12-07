package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StayProblemTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    @Test
    fun aStayProblemPostsTrimmedDetailsToTheBooking() = runBlocking {
        server.reply(200, "{}")

        member.reportProblem("b1", "  The door code failed  ")

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertTrue(sent.path.endsWith("/b1/report"))
        assertEquals("The door code failed", JSONObject(sent.body).getString("details"))
    }
}
