package com.betterguests.app.data

import org.json.JSONObject

fun parseListingDiscounts(json: JSONObject): Map<String, Int> {
    val discounts = json.optJSONObject("discounts") ?: return emptyMap()
    return discounts.keys().asSequence()
        .map { id -> id to discounts.optInt(id, 0) }
        .filter { (_, percent) -> percent > 0 }
        .toMap()
}

fun discountLabel(percent: Int?): String? = percent?.takeIf { it > 0 }?.let { "$it% off" }
