package com.betterguests.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONObject

private const val RARE_FIND_WINDOW_NIGHTS = 60
private const val RARE_FIND_MIN_TAKEN_SHARE = 0.6
private const val HIGHLIGHT_MIN_SCORE = 4.9
private const val HIGHLIGHT_MIN_REVIEWS = 3
private const val MAX_REVIEW_HIGHLIGHTS = 2
private const val MAX_AMENITY_HIGHLIGHTS = 3
private const val DEFAULT_SEARCH_DAYS = 730
private const val PHOTOS_PER_GROUP = 3
private const val MAX_STARS = 5
private const val CAP_PERCENT = 25

enum class ReviewCategory(val key: String, val label: String) {
    Value("value", "Value"),
    Cleanliness("cleanliness", "Cleanliness"),
    Accuracy("accuracy", "As listed"),
    CheckIn("check_in", "Check-in"),
    Communication("communication", "Communication"),
    Location("location", "Location"),
}

data class ListingReviews(
    val count: Int,
    val average: Double,
    val reviews: List<Review>,
    val categories: Map<ReviewCategory, Double>,
)

val noReviews = ListingReviews(0, 0.0, emptyList(), emptyMap())

fun parseListingReviews(json: JSONObject): ListingReviews {
    val scores = json.optJSONObject("categories")
    return ListingReviews(
        count = json.optInt("count"),
        average = json.optDouble("average", 0.0),
        reviews = parseReviews(json),
        categories = ReviewCategory.entries.mapNotNull { category ->
            (scores?.opt(category.key) as? Number)?.let { category to it.toDouble() }
        }.toMap(),
    )
}

data class ListingReviewSummary(val summary: String, val reviewCount: Int, val updatedAt: String) {
    val label: String = "AI summary of $reviewCount guest ${if (reviewCount == 1) "review" else "reviews"}"

    val updated: String
        get() = runCatching {
            "Updated " + DateTimeFormatter.ofPattern("MMM d", Locale.US)
                .format(Instant.parse(updatedAt).atZone(ZoneOffset.UTC))
        }.getOrElse {
            parseDay(updatedAt)?.let { "Updated ${formatShortDay(it)}" }.orEmpty()
        }
}

fun parseListingReviewSummary(json: JSONObject): ListingReviewSummary =
    ListingReviewSummary(json.text("summary").trim(), json.optInt("review_count"), json.text("updated_at"))

data class RatingShare(val stars: Int, val share: Float)

fun ratingSpread(reviews: List<Review>, totalCount: Int): List<RatingShare> {
    if (reviews.isEmpty() || reviews.size < totalCount) return emptyList()
    return (MAX_STARS downTo 1).map { stars ->
        RatingShare(stars, reviews.count { it.rating == stars }.toFloat() / reviews.size)
    }
}

fun percentOf(share: Float): Int = (share * 100).roundToInt()

enum class ReviewHighlight(val category: ReviewCategory, val title: String) {
    Hosting(ReviewCategory.Communication, "Warm, helpful hosting"),
    Clean(ReviewCategory.Cleanliness, "Sparkling clean"),
    Arrival(ReviewCategory.CheckIn, "Smooth check-in"),
    Area(ReviewCategory.Location, "Great location"),
}

fun reviewHighlights(reviews: ListingReviews): List<ReviewHighlight> {
    if (reviews.count < HIGHLIGHT_MIN_REVIEWS) return emptyList()
    return ReviewHighlight.entries
        .filter { (reviews.categories[it.category] ?: 0.0) >= HIGHLIGHT_MIN_SCORE }
        .take(MAX_REVIEW_HIGHLIGHTS)
}

fun isRareFind(booked: List<BookedRange>, today: LocalDate): Boolean {
    val taken = (0 until RARE_FIND_WINDOW_NIGHTS).count { offset ->
        val night = today.plusDays(offset.toLong())
        booked.any { it.covers(night) }
    }
    return taken >= RARE_FIND_WINDOW_NIGHTS * RARE_FIND_MIN_TAKEN_SHARE
}

enum class AmenityHighlight(val label: String, private val pattern: Regex) {
    Parking("Free parking", Regex("parking", RegexOption.IGNORE_CASE)),
    Pets("Pets allowed", Regex("^pets allowed$", RegexOption.IGNORE_CASE)),
    Wifi("Fast wifi", Regex("wifi", RegexOption.IGNORE_CASE)),
    Pool("Pool", Regex("pool", RegexOption.IGNORE_CASE)),
    ;

    fun isOfferedBy(amenities: List<String>): Boolean = amenities.any { pattern.containsMatchIn(it) }
}

fun amenityHighlights(amenities: List<String>): List<AmenityHighlight> =
    AmenityHighlight.entries.filter { it.isOfferedBy(amenities) }.take(MAX_AMENITY_HIGHLIGHTS)

fun safetyFacts(amenities: List<String>): List<String> = listOf(
    "Smoke detector" to "Smoke alarm",
    "Carbon monoxide detector" to "Carbon monoxide alarm",
    "Fire extinguisher" to "Fire extinguisher",
    "First aid kit" to "First aid kit",
).filter { (amenity, _) -> amenity in amenities }.map { it.second }

fun defaultStayDates(
    selection: DateSelection,
    today: LocalDate,
    booked: List<BookedRange>,
    minimumNights: Int,
): DateSelection {
    val start = selection.start
    val end = selection.end
    val stillOpen = start != null && start >= today &&
        if (end == null) booked.none { it.covers(start) } else booked.none { it.overlaps(start, end) }
    if (stillOpen) return selection
    val nights = minimumNights.coerceAtLeast(1).toLong()
    return (1..DEFAULT_SEARCH_DAYS).asSequence()
        .map { today.plusDays(it.toLong()) }
        .firstOrNull { arrival -> booked.none { it.overlaps(arrival, arrival.plusDays(nights)) } }
        ?.let { DateSelection(it, it.plusDays(nights)) }
        ?: DateSelection()
}

fun bedroomPhotoIndex(alts: List<String>, number: Int): Int? {
    val numbered = Regex("bedroom\\s*$number\\b", RegexOption.IGNORE_CASE)
    val exact = alts.indexOfFirst { numbered.containsMatchIn(it) }
    if (exact >= 0) return exact
    if (number != 1) return null
    return alts.indexOfFirst { it.contains("bedroom", ignoreCase = true) }.takeIf { it >= 0 }
}

fun isWidePhoto(index: Int, count: Int): Boolean {
    val position = index % PHOTOS_PER_GROUP
    return position == 0 || (position == 1 && index == count - 1)
}

fun photoRows(count: Int): List<List<Int>> {
    val rows = mutableListOf<MutableList<Int>>()
    for (index in 0 until count) {
        val previous = rows.lastOrNull()
        val joins = !isWidePhoto(index, count) && previous != null && previous.size == 1 &&
            !isWidePhoto(previous.first(), count)
        if (joins) previous?.add(index) else rows.add(mutableListOf(index))
    }
    return rows
}

data class MoneyBackOffer(val offeredCents: Long, val limitCents: Long) {
    val capNote: String =
        if (limitCents >= offeredCents) {
            ""
        } else {
            "Bundles add up to ${formatCents(offeredCents)}. For this stay you can get ${formatCents(limitCents)} " +
                "back, $CAP_PERCENT% of what you pay."
        }
}

fun moneyBackOffer(offeredCents: Long, stayCents: Long, cleaningFeeCents: Long): MoneyBackOffer {
    val limit = when {
        cleaningFeeCents > 0 -> cleaningFeeCents
        stayCents <= 0 -> offeredCents
        else -> minOf(offeredCents, stayCents * CAP_PERCENT / 100)
    }
    return MoneyBackOffer(offeredCents, minOf(limit, offeredCents))
}
