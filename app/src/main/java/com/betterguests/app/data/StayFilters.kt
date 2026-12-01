package com.betterguests.app.data

import kotlin.math.roundToInt

const val PRICE_LIMIT = 1000
const val PRICE_STEP = 50
const val MAX_FILTER_GUESTS = 12

enum class StayCategory { Room, House, Unique }

enum class FilterAmenity(val label: String, private val pattern: Regex) {
    Parking("Free parking", Regex("parking", RegexOption.IGNORE_CASE)),
    Pets("Pets allowed", Regex("^pets allowed$", RegexOption.IGNORE_CASE)),
    Wifi("Fast wifi", Regex("wifi", RegexOption.IGNORE_CASE)),
    Pool("Pool", Regex("pool", RegexOption.IGNORE_CASE)),
    ;

    fun isOfferedBy(stay: Stay): Boolean {
        val offered = if (this == Pets) stay.amenities + stay.rules else stay.amenities
        return offered.any(pattern::containsMatchIn)
    }
}

val Stay.wholeDollarNightly: Int get() = nightly?.roundToInt() ?: 0

data class StayFilters(
    val guests: Int = 1,
    val minimumNightly: Int = 0,
    val maximumNightly: Int = PRICE_LIMIT,
    val category: StayCategory? = null,
    val amenities: Set<FilterAmenity> = emptySet(),
) {
    val activeCount: Int = listOf(
        guests != 1,
        minimumNightly != 0 || maximumNightly != PRICE_LIMIT,
        category != null,
        amenities.isNotEmpty(),
    ).count { it }

    fun withMinimumNightly(value: Int): StayFilters =
        copy(minimumNightly = value.coerceAtMost(maximumNightly - PRICE_STEP).coerceAtLeast(0))

    fun withMaximumNightly(value: Int): StayFilters =
        copy(maximumNightly = value.coerceAtLeast(minimumNightly + PRICE_STEP).coerceAtMost(PRICE_LIMIT))

    fun toggling(amenity: FilterAmenity): StayFilters =
        copy(amenities = if (amenity in amenities) amenities - amenity else amenities + amenity)

    fun includesPrice(from: Int, to: Int): Boolean = from >= minimumNightly && to <= maximumNightly

    fun matches(stay: Stay): Boolean {
        val nightly = stay.wholeDollarNightly
        return (guests <= 1 || stay.guests >= guests) &&
            nightly >= minimumNightly &&
            (nightly <= maximumNightly || maximumNightly >= PRICE_LIMIT) &&
            (category == null || stay.category == category) &&
            amenities.all { it.isOfferedBy(stay) }
    }
}
