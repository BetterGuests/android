package com.betterguests.app.data

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TIERS = """{"tiers":[{"tier":"top","label":"Top guests","percent":15},
    {"tier":"new","label":"New guests","percent":0},{"tier":"good","label":"Good guests","percent":5},
    {"tier":"great","label":"Great guests","percent":10}],"max_percent":20}"""

private const val QUOTE = """{"nights":[{"date":"2026-12-12","price_cents":10000},{"date":"2026-12-13","price_cents":10000}],
    "stay_before_discount_cents":20000,"stay_cents":18000,"cleaning_fee_cents":5000,"total_cents":23000,
    "guest_tier":"great","discount_percent":10,"discount_cents":2000,"minimum_nights":1}"""

class DiscountsTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun tiers() = parseDiscountTiers(JSONObject(TIERS))

    @Test
    fun tiersParseInTierOrderWithTheMaximum() {
        val parsed = tiers()

        assertEquals(listOf("new", "good", "great", "top"), parsed.tiers.map { it.key })
        assertEquals(listOf(0, 5, 10, 15), parsed.tiers.map { it.percent })
        assertEquals(20, parsed.maxPercent)
    }

    @Test
    fun settingOneTierLeavesTheOthers() {
        val changed = tiers().setting("good", 7)

        assertEquals(listOf(0, 7, 10, 15), changed.tiers.map { it.percent })
    }

    @Test
    fun bodyHoldsAllFourTiersInOrder() {
        val body = tiers().setting("good", 7).body().getJSONArray("tiers")

        assertEquals(4, body.length())
        assertEquals("good", body.getJSONObject(1).getString("tier"))
        assertEquals(7, body.getJSONObject(1).getInt("percent"))
    }

    @Test
    fun validTiersHaveNoProblem() {
        assertNull(tiers().problem)
    }

    @Test
    fun aPercentAboveTheMaximumIsAProblem() {
        assertEquals("Discounts go from 0% to 20%.", tiers().setting("top", 21).problem)
    }

    @Test
    fun equalNeighbouringTiersAreAllowed() {
        assertNull(tiers().setting("good", 0).problem)
    }

    @Test
    fun flatSeventeenForAllFourTiersIsValid() {
        val flat = listOf("new", "good", "great", "top").fold(tiers()) { acc, key -> acc.setting(key, 17) }

        assertEquals(listOf(17, 17, 17, 17), flat.tiers.map { it.percent })
        assertNull(flat.problem)
    }

    @Test
    fun outOfOrderPercentsAreValid() {
        val shuffled = tiers().setting("new", 12).setting("good", 3).setting("great", 20).setting("top", 1)

        assertNull(shuffled.problem)
    }

    @Test
    fun loadingTiersReadsTheHostingRoute() = runBlocking {
        server.reply(200, TIERS)

        val loaded = member.discountTiers()

        assertEquals("/api/v1/hosting/discount-tiers", server.received().path)
        assertEquals(15, loaded.tiers.last().percent)
    }

    @Test
    fun savingTiersPutsAllFourAndReadsTheReply() = runBlocking {
        server.reply(200, TIERS)

        val saved = member.saveDiscountTiers(tiers().setting("good", 7))

        val sent = server.received()
        assertEquals("PUT", sent.method)
        assertEquals("/api/v1/hosting/discount-tiers", sent.path)
        assertEquals(4, JSONObject(sent.body).getJSONArray("tiers").length())
        assertEquals(4, saved.tiers.size)
    }

    @Test
    fun aRefusedSaveShowsTheServersPlainMessage() = runBlocking {
        server.reply(400, """{"error":"Could not save those discounts."}""")

        val message = try {
            member.saveDiscountTiers(tiers())
            ""
        } catch (failure: ApiException) {
            discountSaveMessage(failure)
        }

        assertEquals("Could not save those discounts.", message)
    }

    @Test
    fun aServerErrorShowsTheGenericMessage() {
        assertEquals(DISCOUNTS_SAVE_FAILED, discountSaveMessage(ApiException(500, "boom")))
        assertEquals(DISCOUNTS_SAVE_FAILED, discountSaveMessage(ApiException(400, "")))
        assertEquals(DISCOUNTS_SAVE_FAILED, discountSaveMessage(java.io.IOException("offline")))
    }

    @Test
    fun aQuoteCarriesTheDiscountFromTheServer() {
        val quote = parseQuote(JSONObject(QUOTE))

        assertEquals(20_000, quote.stayBeforeDiscountCents)
        assertEquals(18_000, quote.stayCents)
        assertEquals(23_000, quote.totalCents)
        assertEquals("Great guest discount (10%)", quote.discount?.line)
        assertEquals("-$20", quote.discount?.amount)
    }

    @Test
    fun aQuotedPriceListsTheStayBeforeTheDiscount() {
        val price = quotedPrice(parseQuote(JSONObject(QUOTE)))

        assertEquals("$100 × 2 nights", price.line)
        assertEquals(20_000, price.listedStayCents)
        assertEquals(23_000, price.totalCents)
        assertEquals("-$20", price.discount?.amount)
    }

    @Test
    fun aSignedOutQuoteHasNoDiscount() {
        val quote = parseQuote(
            JSONObject(QUOTE).put("guest_tier", "").put("discount_percent", 0).put("discount_cents", 0),
        )

        assertNull(quote.discount)
    }

    @Test
    fun anOlderQuoteWithoutDiscountFieldsStillParses() {
        val older = JSONObject(QUOTE)
        listOf("stay_before_discount_cents", "guest_tier", "discount_percent", "discount_cents").forEach(older::remove)

        val quote = parseQuote(older)

        assertNull(quote.discount)
        assertEquals(18_000, quote.stayBeforeDiscountCents)
    }

    @Test
    fun aDiscountWithoutATierIsNamedPlainly() {
        assertEquals("Guest discount (5%)", GuestDiscount("", 5, 1_000).line)
    }

    @Test
    fun theQuoteIsFetchedWithTheMembersAuthorization() = runBlocking {
        server.reply(200, QUOTE)

        member.quote("l1", LocalDate.parse("2026-12-12"), LocalDate.parse("2026-12-14"))

        val sent = server.received()
        assertEquals("/api/v1/listings/l1/quote?starts_on=2026-12-12&ends_on=2026-12-14", sent.path)
        assertEquals("Bearer t", sent.headers["authorization"])
    }

    @Test
    fun aBookingCarriesItsDiscountAndTier() {
        val booking = parseBooking(
            JSONObject(
                """{"id":"b","role":"host","nights":3,"nightly_price_cents":10000,"stay_cents":27000,
                "stay_before_discount_cents":30000,"discount_percent":10,"discount_cents":3000,
                "guest_tier":"great"}""",
            ),
        )

        assertEquals(30_000, booking.listedStayCents)
        assertEquals("$100 × 3 nights", booking.stayLine)
        assertEquals("Great guest · 10% off · -$30", booking.hostTag)
    }

    @Test
    fun aBookingWithoutDiscountFieldsHasNoDiscountOrTag() {
        val booking = parseBooking(JSONObject("""{"id":"b","role":"host","nights":2,"stay_cents":20000}"""))

        assertNull(booking.discount)
        assertNull(booking.hostTag)
        assertEquals(20_000, booking.listedStayCents)
    }

    @Test
    fun aHostSeesTheTierEvenWithoutADiscount() {
        val booking = parseBooking(JSONObject("""{"id":"b","role":"host","guest_tier":"new"}"""))

        assertEquals("New guest", booking.hostTag)
    }

    @Test
    fun aGuestNeverGetsAHostTag() {
        val booking = parseBooking(
            JSONObject("""{"id":"b","role":"guest","guest_tier":"top","discount_percent":15,"discount_cents":900}"""),
        )

        assertNull(booking.hostTag)
        assertEquals("Top guest discount (15%)", booking.discount?.line)
    }
}
