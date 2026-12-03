package com.betterguests.app.data

import org.json.JSONArray
import org.json.JSONObject

private const val DEFAULT_MAX_PERCENT = 20
private val tierKeys = listOf("new", "good", "great", "top")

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

data class DiscountTier(val key: String, val label: String, val percent: Int)

data class DiscountTiers(val tiers: List<DiscountTier>, val maxPercent: Int = DEFAULT_MAX_PERCENT) {
    fun setting(key: String, percent: Int): DiscountTiers =
        copy(tiers = tiers.map { if (it.key == key) it.copy(percent = percent) else it })

    val problem: String?
        get() = when {
            tiers.any { it.percent !in 0..maxPercent } -> "Discounts go from 0% to $maxPercent%."
            else -> null
        }

    fun body(): JSONObject = JSONObject().put(
        "tiers",
        JSONArray(tiers.map { JSONObject().put("tier", it.key).put("percent", it.percent) }),
    )
}

fun parseDiscountTiers(json: JSONObject): DiscountTiers {
    val listed = json.optJSONArray("tiers").objects().map {
        DiscountTier(it.text("tier"), it.text("label"), it.optInt("percent"))
    }
    val ordered = tierKeys.mapNotNull { key -> listed.firstOrNull { it.key == key } }
    return DiscountTiers(ordered, json.optInt("max_percent", DEFAULT_MAX_PERCENT))
}

const val DISCOUNTS_SAVE_FAILED = "We could not save your discounts. Try again."

fun discountSaveMessage(failure: java.io.IOException): String =
    (failure as? ApiException)?.takeIf { it.status == java.net.HttpURLConnection.HTTP_BAD_REQUEST }
        ?.message?.takeIf { it.isNotBlank() }
        ?: DISCOUNTS_SAVE_FAILED
