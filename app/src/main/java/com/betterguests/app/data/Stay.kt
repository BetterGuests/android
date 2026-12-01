package com.betterguests.app.data

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

private const val SAMPLE_NIGHTS = 3
private const val CENTS_PER_DOLLAR = 100.0
private const val MAX_TILE_PHOTOS = 8
private const val FAVORITE_MIN_RATING = 4.9
private const val FAVORITE_MIN_REVIEWS = 5
private const val NEW_LISTING_WINDOW_MS = 2L * 24 * 60 * 60 * 1000

data class Photo(val url: String, val cardUrl: String, val alt: String)

data class CashBackGroup(
    val label: String,
    val amount: Double,
    val chores: List<String>,
    val key: String = "",
)

data class Review(val id: String, val author: String, val rating: Int, val comment: String, val createdAt: String) {
    val month: String
        get() = runCatching {
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US).format(Instant.parse(createdAt).atZone(ZoneOffset.UTC))
        }.getOrDefault("")
}

data class GeoPoint(val latitude: Double, val longitude: Double)

private fun parsePoint(place: JSONObject): GeoPoint? {
    val latitude = place.optDouble("latitude")
    val longitude = place.optDouble("longitude")
    if (latitude.isNaN() || longitude.isNaN() || (latitude == 0.0 && longitude == 0.0)) return null
    return GeoPoint(latitude, longitude)
}

data class Stay(
    val id: String,
    val title: String,
    val city: String,
    val region: String,
    val type: String,
    val nightly: Double?,
    val cleaningFee: Double,
    val beds: Int,
    val bedrooms: Int,
    val baths: Int,
    val guests: Int,
    val minimumNights: Int,
    val rating: Double?,
    val reviewCount: Int,
    val topPercent: Int?,
    val publishedAt: String,
    val hostName: String,
    val hostAvatarUrl: String?,
    val hostSince: String,
    val about: List<String>,
    val amenities: List<String>,
    val rules: List<String>,
    val rulesSet: Boolean,
    val checkInTime: String,
    val checkOutTime: String,
    val cashBack: List<CashBackGroup>?,
    val photos: List<Photo>,
    val category: StayCategory = StayCategory.House,
    val point: GeoPoint? = null,
) {
    val location: String = listOf(city, region).filter(String::isNotEmpty).joinToString(", ")
    val bedsLabel: String = "$beds ${if (beds == 1) "bed" else "beds"}"
    val badge: String? =
        if (rating != null && rating >= FAVORITE_MIN_RATING && reviewCount >= FAVORITE_MIN_REVIEWS) "Guest favorite" else null
    val hasRating: Boolean = rating != null && reviewCount > 0
    val cardPhotos: List<String> = photos.take(MAX_TILE_PHOTOS).map(Photo::cardUrl)

    fun isNew(now: Long = System.currentTimeMillis()): Boolean {
        if (reviewCount > 0) return false
        val published = runCatching { Instant.parse(publishedAt).toEpochMilli() }.getOrNull() ?: return false
        return now - published <= NEW_LISTING_WINDOW_MS
    }

    val tilePrice: String? = nightly?.let {
        val feeNote = if (cleaningFee > 0) " with cleaning fee" else ""
        "${formatMoney(it * SAMPLE_NIGHTS + cleaningFee)} for $SAMPLE_NIGHTS nights$feeNote"
    }
}

fun formatMoney(amount: Double): String {
    val cents = Math.round(amount * CENTS_PER_DOLLAR)
    val format = NumberFormat.getCurrencyInstance(Locale.US)
    format.minimumFractionDigits = if (cents % 100L == 0L) 0 else 2
    format.maximumFractionDigits = 2
    return format.format(cents / CENTS_PER_DOLLAR)
}

fun formatClock(timeOfDay: String): String {
    val parts = timeOfDay.split(':').mapNotNull(String::toIntOrNull)
    if (parts.size < 2) return ""
    val (hours, minutes) = parts
    val suffix = if (hours < 12) "AM" else "PM"
    val shown = (hours % 12).let { if (it == 0) 12 else it }
    return "$shown:${minutes.toString().padStart(2, '0')} $suffix"
}

fun humanize(key: String): String = key.replace('_', ' ').replaceFirstChar { it.uppercase() }

internal fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

internal fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it) as? String }

fun parseStay(json: JSONObject): Stay {
    val place = json.optJSONObject("location") ?: JSONObject()
    val price = json.optJSONObject("price")
    val rating = json.optJSONObject("rating")
    val description = json.text("description")
    val paragraphs = description.split(Regex("\n{2,}")).filter(String::isNotBlank)
    val photos = json.optJSONArray("photos").objects().sortedBy { it.optInt("position") }.map {
        val url = it.text("url")
        Photo(url, it.text("card_url").ifEmpty { url }, it.text("alt_text"))
    }
    return Stay(
        id = json.text("id"),
        title = json.text("title"),
        city = place.text("city"),
        point = parsePoint(place),
        region = place.text("region"),
        type = json.text("property_type").let { if (it == "unique") "unique stay" else it.ifEmpty { "house" } },
        nightly = price?.let { it.optLong("nightly_cents") / CENTS_PER_DOLLAR },
        cleaningFee = (price?.optLong("cleaning_fee_cents") ?: 0L) / CENTS_PER_DOLLAR,
        beds = json.optInt("beds"),
        bedrooms = json.optInt("bedrooms"),
        baths = json.optInt("bathrooms"),
        guests = json.optInt("max_guests"),
        minimumNights = json.optInt("minimum_nights"),
        rating = rating?.optDouble("average"),
        reviewCount = rating?.optInt("count") ?: 0,
        topPercent = if (json.has("top_percent") && !json.isNull("top_percent")) json.optInt("top_percent") else null,
        publishedAt = json.text("published_at"),
        hostName = json.text("host_name").ifEmpty { "Host" },
        hostAvatarUrl = json.text("host_avatar_url").ifEmpty { null },
        hostSince = json.text("created_at").take(4),
        about = paragraphs.ifEmpty { listOf(description) },
        amenities = json.optJSONArray("amenities").strings().map(::humanize),
        rules = json.optJSONArray("rules").objects().map { it.text("title") },
        rulesSet = json.optBoolean("rules_set"),
        checkInTime = json.text("check_in_time").ifEmpty { "15:00" },
        checkOutTime = json.text("check_out_time").ifEmpty { "11:00" },
        cashBack = json.optJSONArray("cash_back")?.objects()?.map {
            CashBackGroup(
                it.text("label"),
                it.optLong("amount_cents") / CENTS_PER_DOLLAR,
                it.optJSONArray("chores").strings(),
                it.text("key"),
            )
        },
        photos = photos,
        category = stayCategory(json.text("type"), json.text("property_type")),
    )
}

private fun stayCategory(type: String, propertyType: String): StayCategory = when {
    type.isNotEmpty() && type != "entire_place" -> StayCategory.Room
    propertyType == "unique" -> StayCategory.Unique
    else -> StayCategory.House
}

fun parseStays(json: JSONObject): List<Stay> = json.optJSONArray("listings").objects().map(::parseStay)

data class ReviewList(val count: Int, val reviews: List<Review>, val average: Double = 0.0)

fun parseReviewList(json: JSONObject): ReviewList =
    ReviewList(json.optInt("count"), parseReviews(json), json.optDouble("average", 0.0))

fun parseReviews(json: JSONObject): List<Review> = json.optJSONArray("reviews").objects().map {
    Review(
        id = it.text("id"),
        author = it.text("author_name").ifEmpty { "Guest" },
        rating = it.optInt("rating"),
        comment = it.text("comment"),
        createdAt = it.text("created_at"),
    )
}
