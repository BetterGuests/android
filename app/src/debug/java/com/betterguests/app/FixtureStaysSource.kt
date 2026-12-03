package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.Quote
import com.betterguests.app.data.Review
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.parseBookedDates
import com.betterguests.app.data.parseQuote
import com.betterguests.app.data.parseReviews
import com.betterguests.app.data.parseStays
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private const val QUOTE_DELAY_MS = 600L
private const val CENTS_PER_DOLLAR = 100
private const val PERCENT = 100

class FixtureStaysSource(private val context: Context) : StaysSource {
    override suspend fun stays(): List<Stay> = parseStays(read("listings.json"))

    override suspend fun stay(id: String): Stay? = stays().firstOrNull { it.id == id }

    override suspend fun reviews(id: String): List<Review> =
        if (id == "fixture-1") parseReviews(read("reviews.json")) else emptyList()

    override suspend fun bookedDates(id: String): List<BookedRange> = parseBookedDates(read("booked.json"))

    override suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote {
        val stay = stay(id) ?: throw IOException("No sample listing $id")
        val dated = read("quote_dates.json").optJSONObject(id) ?: JSONObject()
        val arrival = dated.optJSONObject(startsOn.toString()) ?: JSONObject()
        delay(arrival.optLong("delay_ms", QUOTE_DELAY_MS))
        if (arrival.optBoolean("fails")) throw IOException("Sample quote failure")
        val baseCents = Math.round((stay.nightly ?: throw IOException("No sample price")) * CENTS_PER_DOLLAR)
        val nights = generateSequence(startsOn) { it.plusDays(1) }.takeWhile { it < endsOn }.map { night ->
            val cents = dated.optJSONObject(night.toString())?.optLong("price_cents", baseCents) ?: baseCents
            JSONObject().put("date", night.toString()).put("price_cents", cents)
        }.toList()
        val stayCents = nights.sumOf { it.getLong("price_cents") }
        val cleaningCents = Math.round(stay.cleaningFee * CENTS_PER_DOLLAR)
        val percent = dated.optInt("discount_percent")
        val discountCents = stayCents * percent / PERCENT
        return parseQuote(
            JSONObject()
                .put("nights", JSONArray(nights))
                .put("stay_before_discount_cents", stayCents)
                .put("guest_tier", dated.optString("guest_tier"))
                .put("discount_percent", percent)
                .put("discount_cents", discountCents)
                .put("stay_cents", stayCents - discountCents)
                .put("cleaning_fee_cents", cleaningCents)
                .put("total_cents", stayCents - discountCents + cleaningCents)
                .put("minimum_nights", arrival.optInt("minimum_nights", stay.minimumNights))
                .put("currency", "USD"),
        )
    }

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
