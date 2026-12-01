package com.betterguests.app.data

class Destination(
    private val pattern: Regex,
    private val latitudes: ClosedFloatingPointRange<Double>,
    private val longitudes: ClosedFloatingPointRange<Double>,
) {
    fun isNamed(words: String): Boolean = pattern.matches(words)

    fun holds(stay: Stay): Boolean {
        val spot = stay.point ?: return false
        return spot.latitude in latitudes && spot.longitude in longitudes
    }
}

private val smokyMountains = Destination(
    pattern = Regex(
        "^(?:the )?(?:great )?smok(?:(?:ys|ies|eys)|(?:y|ey|ie) (?:m(?:ou?|uo)[a-z]*|mtns?|mts?))(?: national park)?(?: (?:tn|tennessee|nc|north carolina))?\$",
    ),
    latitudes = 35.35..36.0,
    longitudes = -84.05..-82.9,
)

private val destinations = listOf(smokyMountains)
private val notLetters = Regex("[^a-z]+")

fun destinationNamed(query: String): Destination? {
    val words = query.lowercase().replace(notLetters, " ").trim()
    return destinations.firstOrNull { it.isNamed(words) }
}
