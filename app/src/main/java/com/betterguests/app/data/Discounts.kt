package com.betterguests.app.data

import org.json.JSONObject

data class GuestDiscount(val tier: String, val percent: Int, val cents: Long) {
    val tierLabel: String = guestTierLabel(tier)
    val line: String = "${tierLabel.ifEmpty { "Guest" }} discount ($percent%)"
    val amount: String = "-${formatCents(cents)}"
}

fun guestTierLabel(tier: String): String = when (tier) {
    "new" -> "New guest"
    "good" -> "Good guest"
    "great" -> "Great guest"
    "top" -> "Top guest"
    else -> ""
}

fun guestDiscountOf(tier: String, percent: Int, cents: Long): GuestDiscount? =
    if (percent > 0) GuestDiscount(tier, percent, cents) else null

internal fun JSONObject.guestDiscount(): GuestDiscount? =
    guestDiscountOf(text("guest_tier"), optInt("discount_percent"), optLong("discount_cents"))

internal fun JSONObject.optionalCents(key: String): Long? = if (isNull(key)) null else optLong(key)

fun hostGuestTag(tier: String, discount: GuestDiscount?): String? {
    val parts = listOfNotNull(
        guestTierLabel(tier).ifEmpty { null },
        discount?.let { "${it.percent}% off · ${it.amount}" },
    )
    return parts.joinToString(" · ").ifEmpty { null }
}

