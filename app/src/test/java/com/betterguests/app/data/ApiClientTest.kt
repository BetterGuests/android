package com.betterguests.app.data

import java.io.IOException
import java.net.ServerSocket
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ApiClientTest {
    private val server = StubServer()
    private val api = ApiClient("${server.url}/", { "session-token" })

    @After
    fun stop() = server.close()

    private fun refusalOf(request: suspend () -> Unit): ApiException =
        assertThrows(ApiException::class.java) { runBlocking { request() } }

    @Test
    fun getSendsTheSessionToken() = runBlocking {
        server.reply(200, """{"bookings":[]}""")

        api.get("/api/v1/bookings")

        val sent = server.received()
        assertEquals("GET", sent.method)
        assertEquals("/api/v1/bookings", sent.path)
        assertEquals("Bearer session-token", sent.headers["authorization"])
        assertEquals("application/json", sent.headers["accept"])
    }

    @Test
    fun signedOutRequestsCarryNoAuthorizationHeader() = runBlocking {
        server.reply(200, "{}")

        ApiClient(server.url).get("/api/v1/listings")

        assertFalse("authorization" in server.received().headers)
    }

    @Test
    fun postSendsAJsonBodyAndReadsTheAnswer() = runBlocking {
        server.reply(201, """{"id":"new"}""")

        val answer = api.post("/things", JSONObject().put("reason", "Café closed"))

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("application/json", sent.headers["content-type"])
        assertEquals("Café closed", JSONObject(sent.body).getString("reason"))
        assertEquals("new", answer.getString("id"))
    }

    @Test
    fun postWithoutABodySendsNothing() = runBlocking {
        server.reply(200, "{}")

        api.post("/approve")

        val sent = server.received()
        assertEquals("0", sent.headers["content-length"])
        assertEquals("", sent.body)
    }

    @Test
    fun putSendsAJsonBody() = runBlocking {
        server.reply(200, "{}")

        api.put("/price", JSONObject().put("nightly_cents", 12000))

        val sent = server.received()
        assertEquals("PUT", sent.method)
        assertEquals(12000, JSONObject(sent.body).getInt("nightly_cents"))
    }

    @Test
    fun deleteAcceptsAnEmptyAnswer() = runBlocking {
        server.reply(204)

        api.delete("/api/v1/conversations/a")

        assertEquals("DELETE", server.received().method)
    }

    @Test
    fun writesAcceptAnEmptyAnswer() = runBlocking {
        server.reply(204)

        assertEquals(0, api.post("/read").length())
    }

    @Test
    fun aConflictExposesTheServerCodeMessageAndBody() {
        server.reply(409, """{"error":"the price changed","code":"price_changed","total_cents":4200}""")

        val refusal = refusalOf { api.post("/api/v1/bookings", JSONObject()) }

        assertEquals(409, refusal.status)
        assertEquals("price_changed", refusal.code)
        assertEquals("the price changed", refusal.message)
        assertEquals(4200, refusal.body.getInt("total_cents"))
    }

    @Test
    fun everyMethodReportsRefusalsTheSameWay() {
        val calls: List<suspend () -> Unit> = listOf(
            { api.get("/a") },
            { api.post("/a") },
            { api.put("/a") },
            { api.delete("/a") },
        )
        calls.forEach { call ->
            server.reply(403, """{"error":"not yours","code":"banned"}""")

            val refusal = refusalOf(call)

            assertEquals(403, refusal.status)
            assertEquals("not yours", refusal.message)
            assertEquals("banned", refusal.code)
        }
    }

    @Test
    fun anExpiredSessionOnAWriteKeepsItsStatus() {
        server.reply(401, """{"error":"authentication required"}""")

        val refusal = refusalOf { api.post("/a", JSONObject()) }

        assertEquals(401, refusal.status)
        assertEquals(1, server.pending)
    }

    @Test
    fun anErrorPageWithoutJsonHasNoMessageOrCode() {
        server.reply(502, "<html>Bad gateway</html>")

        val refusal = refusalOf { api.get("/a") }

        assertEquals(502, refusal.status)
        assertEquals("", refusal.message)
        assertEquals("", refusal.code)
    }

    @Test
    fun anUnreadableAnswerIsNotARefusal() {
        server.reply(200, "not json")

        val failure = assertThrows(IOException::class.java) { runBlocking { api.get("/a") } }

        assertFalse(failure is ApiException)
    }

    @Test
    fun anUnreachableServerHasStatusZero() {
        val port = ServerSocket(0).use { it.localPort }

        val refusal = refusalOf { ApiClient("http://127.0.0.1:$port").post("/a") }

        assertEquals(ApiException.UNREACHABLE, refusal.status)
        assertEquals("We could not reach the server.", refusal.message)
    }

    @Test
    fun noServerAddressFailsBeforeAskingForAToken() {
        var asked: String? = null

        val refusal = refusalOf { ApiClient("", { "token".also { asked = it } }).get("/a") }

        assertEquals("No server address is set.", refusal.message)
        assertNull(asked)
    }
}
