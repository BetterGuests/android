package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val LIST_ID = "6f1c1c1e-0000-4000-8000-000000000001"
private const val STAY_ID = "6f1c1c1e-0000-4000-8000-000000000002"

private val wishlistJson = """{"id":"$LIST_ID","name":"Cabins","created_at":"2026-11-01T00:00:00Z",
    "stays":[{"listing_id":"$STAY_ID","saved_at":"2026-11-02T00:00:00Z","available":false}]}"""

class WishlistGatewayTest {
    private val server = StubServer()
    private val gateway = HttpWishlistGateway(ApiClient(server.url) { "token" })

    @After
    fun stop() = server.close()

    @Test
    fun listingReadsEveryWishlistAndWhetherItsStaysAreStillAvailable() = runBlocking {
        server.reply(200, """{"wishlists":[$wishlistJson]}""")

        val lists = gateway.wishlists()

        val sent = server.received()
        assertEquals("GET /api/v1/wishlists", "${sent.method} ${sent.path}")
        assertEquals("Bearer token", sent.headers["authorization"])
        assertEquals("Cabins", lists.single().name)
        assertFalse(lists.single().stays.single().available)
        assertEquals(STAY_ID, lists.single().stayIds.single())
    }

    @Test
    fun savingPutsTheNameTimeAndStaysUnderTheClientId() = runBlocking {
        server.reply(201, """{"wishlist":$wishlistJson}""")
        val list = Wishlist(LIST_ID, "Cabins", "2026-11-01T00:00:00Z", listOf(SavedStay(STAY_ID, "2026-11-02T00:00:00Z")))

        gateway.saveWishlist(list)

        val sent = server.received()
        assertEquals("PUT /api/v1/wishlists/$LIST_ID", "${sent.method} ${sent.path}")
        val body = JSONObject(sent.body)
        assertEquals("Cabins", body.getString("name"))
        assertEquals("2026-11-01T00:00:00Z", body.getString("created_at"))
        assertEquals(STAY_ID, body.getJSONArray("stays").getJSONObject(0).getString("listing_id"))
        assertEquals("2026-11-02T00:00:00Z", body.getJSONArray("stays").getJSONObject(0).getString("saved_at"))
    }

    @Test
    fun addingAStayPutsWithoutABodyUnlessATimeIsGiven() = runBlocking {
        server.reply(200, """{"wishlist":$wishlistJson}""")
        server.reply(200, """{"wishlist":$wishlistJson}""")

        gateway.addStay(LIST_ID, STAY_ID)
        val plain = server.received()
        gateway.addStay(LIST_ID, STAY_ID, "2026-11-02T00:00:00Z")
        val timed = server.received()

        assertEquals("PUT /api/v1/wishlists/$LIST_ID/listings/$STAY_ID", "${plain.method} ${plain.path}")
        assertEquals("", plain.body)
        assertEquals("2026-11-02T00:00:00Z", JSONObject(timed.body).getString("saved_at"))
    }

    @Test
    fun removingDeletesTheStayFromOneListOrFromEveryList() = runBlocking {
        server.reply(204)
        server.reply(204)
        server.reply(204)

        gateway.removeStay(LIST_ID, STAY_ID)
        gateway.removeEverywhere(STAY_ID)
        gateway.deleteWishlist(LIST_ID)

        val paths = List(3) { server.received().let { "${it.method} ${it.path}" } }
        assertEquals(
            listOf(
                "DELETE /api/v1/wishlists/$LIST_ID/listings/$STAY_ID",
                "DELETE /api/v1/wishlists/listings/$STAY_ID",
                "DELETE /api/v1/wishlists/$LIST_ID",
            ),
            paths,
        )
    }

    @Test
    fun theServerErrorCodesBecomeShortMessages() = runBlocking {
        val expected = mapOf(
            "wishlist_limit" to WISHLIST_LIMIT_MESSAGE,
            "wishlist_full" to WISHLIST_FULL_MESSAGE,
            "wishlist_not_found" to WISHLIST_MISSING_MESSAGE,
            "listing_not_found" to WISHLIST_STAY_MISSING_MESSAGE,
            "invalid_wishlist_name" to WISHLIST_NAME_MESSAGE,
        )
        for ((code, message) in expected) {
            server.reply(409, """{"error":"nope","code":"$code"}""")
            try {
                gateway.addStay(LIST_ID, STAY_ID)
                fail("The refusal should throw.")
            } catch (failure: ApiException) {
                assertEquals(message, wishlistProblem(failure))
            }
            server.received()
        }
        assertTrue(server.pending == 0)
    }
}
