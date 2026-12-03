package com.betterguests.app.data

import java.io.IOException
import org.json.JSONException
import org.json.JSONObject

data class Quote(
    val nightlyCents: List<Long>,
    val stayCents: Long,
    val cleaningFeeCents: Long,
    val totalCents: Long,
    val minimumNights: Int,
    val stayBeforeDiscountCents: Long = stayCents,
    val discount: GuestDiscount? = null,
)

fun parseQuote(json: JSONObject): Quote = try {
    val nights = json.getJSONArray("nights")
    Quote(
        nightlyCents = (0 until nights.length()).map { nights.getJSONObject(it).getLong("price_cents") },
        stayCents = json.getLong("stay_cents"),
        cleaningFeeCents = json.getLong("cleaning_fee_cents"),
        totalCents = json.getLong("total_cents"),
        minimumNights = json.optInt("minimum_nights", 1),
        stayBeforeDiscountCents = json.optionalCents("stay_before_discount_cents") ?: json.getLong("stay_cents"),
        discount = json.guestDiscount(),
    )
} catch (failure: JSONException) {
    throw IOException("The server sent an unreadable quote.", failure)
}

fun nightsCount(nights: Int): String = "$nights ${if (nights == 1) "night" else "nights"}"

fun stayLine(nightlyCents: Long, stayCents: Long, nights: Int): String =
    if (nightlyCents * nights == stayCents) {
        "${formatCents(nightlyCents)} × ${nightsCount(nights)}"
    } else {
        nightsCount(nights)
    }

data class StayPrice(
    val line: String,
    val stayCents: Long,
    val cleaningFeeCents: Long,
    val totalCents: Long,
    val discount: GuestDiscount? = null,
    val listedStayCents: Long = stayCents,
)

fun quotedPrice(quote: Quote): StayPrice {
    val nights = quote.nightlyCents.size
    val first = quote.nightlyCents.firstOrNull() ?: 0L
    val line = if (quote.nightlyCents.all { it == first }) {
        stayLine(first, quote.stayBeforeDiscountCents, nights)
    } else {
        nightsCount(nights)
    }
    return StayPrice(
        line,
        quote.stayCents,
        quote.cleaningFeeCents,
        quote.totalCents,
        quote.discount,
        quote.stayBeforeDiscountCents,
    )
}

fun estimatedPrice(nightlyCents: Long, nights: Int, cleaningFeeCents: Long): StayPrice {
    val stayCents = nightlyCents * nights
    return StayPrice(
        stayLine(nightlyCents, stayCents, nights),
        stayCents,
        cleaningFeeCents,
        stayCents + cleaningFeeCents,
    )
}
