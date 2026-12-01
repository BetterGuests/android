package com.betterguests.app.data

import java.net.URLEncoder
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

private const val EARTH_RADIUS_KM = 6371.0
private const val KM_PER_MILE = 1.609344
private const val MIN_PARTIAL_LENGTH = 3
private const val NEARBY_RESULT_LIMIT = 6
private const val NEARBY_RADIUS_KM = 60.0
const val NEARBY_MIN_QUERY_LENGTH = 2

data class LatLon(val latitude: Double, val longitude: Double) {
    val pair: String = "$latitude,$longitude"
}

data class NearbyPlace(
    val id: String,
    val name: String,
    val detail: String,
    val at: LatLon,
    val distanceKm: Double,
)

data class DrivingRoute(val points: List<LatLon>, val durationSeconds: Double?)

enum class NearbyCategory(val id: String, private val keywords: List<String>) {
    Drinks(
        "drinks",
        listOf(
            "drink", "drinks", "bar", "bars", "cocktail", "cocktails", "beer", "beers", "pub", "pubs",
            "happy hour", "nightlife", "taproom", "brewery",
        ),
    ),
    Liquor("liquor", listOf("liquor", "alcohol", "wine", "liquor store")),
    Coffee("coffee", listOf("coffee", "cafe", "cafes", "café", "espresso", "tea")),
    Food("food", listOf("food", "restaurant", "restaurants", "eat", "breakfast", "brunch", "lunch", "dinner")),
    Groceries("groceries", listOf("grocery", "groceries", "supermarket")),
    Pharmacy("pharmacy", listOf("pharmacy", "drugstore")),
    Gas("gas", listOf("gas", "gas station", "fuel", "petrol")),
    ;

    companion object {
        fun of(query: String): NearbyCategory? {
            val term = query.trim().lowercase(Locale.US)
            if (term.isEmpty()) return null
            return entries.firstOrNull { category ->
                category.keywords.any { it == term || (term.length >= MIN_PARTIAL_LENGTH && it.startsWith(term)) }
            }
        }
    }
}

fun distanceKm(from: LatLon, to: LatLon): Double {
    val radians = Math.PI / 180
    val latitude = sin((to.latitude - from.latitude) * radians / 2)
    val longitude = sin((to.longitude - from.longitude) * radians / 2)
    val half = latitude * latitude +
        cos(from.latitude * radians) * cos(to.latitude * radians) * longitude * longitude
    return 2 * EARTH_RADIUS_KM * asin(sqrt(half))
}

fun formatMiles(km: Double): String {
    val miles = km / KM_PER_MILE
    if (miles < 0.1) return "Nearby"
    return String.format(Locale.US, if (miles < 10) "%.1f mi" else "%.0f mi", miles)
}

fun formatMinutes(seconds: Double): String {
    val total = (seconds / 60).roundToInt().coerceAtLeast(1)
    val hours = total / 60
    val minutes = total % 60
    return when {
        hours == 0 -> "$minutes min"
        minutes == 0 -> "$hours hr"
        else -> "$hours hr $minutes min"
    }
}

fun appleMapsUrl(from: LatLon, to: LatLon): String =
    "https://maps.apple.com/?saddr=${encoded(from.pair)}&daddr=${encoded(to.pair)}&dirflg=d"

fun googleMapsUrl(from: LatLon, to: LatLon): String =
    "https://www.google.com/maps/dir/?api=1&origin=${encoded(from.pair)}&destination=${encoded(to.pair)}" +
        "&travelmode=driving"

private fun encoded(value: String): String = URLEncoder.encode(value, "UTF-8")

fun parseCategoryPlaces(json: JSONObject): List<NearbyPlace> =
    json.optJSONArray("places").objects().mapNotNull {
        val id = it.text("id")
        val name = it.text("name")
        if (id.isEmpty() || name.isEmpty()) {
            null
        } else {
            NearbyPlace(
                id,
                name,
                it.text("detail"),
                LatLon(it.optDouble("lat"), it.optDouble("lon")),
                it.optDouble("distance_km"),
            )
        }
    }

private fun JSONArray?.coordinate(): LatLon? {
    if (this == null || length() < 2) return null
    val longitude = optDouble(0)
    val latitude = optDouble(1)
    return if (latitude.isNaN() || longitude.isNaN()) null else LatLon(latitude, longitude)
}

fun parseNamedPlaces(json: JSONObject, origin: LatLon): List<NearbyPlace> =
    json.optJSONArray("features").objects().mapIndexedNotNull { index, feature ->
        val at = feature.optJSONObject("geometry")?.optJSONArray("coordinates").coordinate()
            ?: return@mapIndexedNotNull null
        val properties = feature.optJSONObject("properties") ?: JSONObject()
        val street = properties.text("street")
        val kind = properties.text("osm_value").replace('_', ' ').replaceFirstChar { it.uppercase() }
        NearbyPlace(
            id = properties.text("osm_type").ifEmpty { "x" } +
                properties.text("osm_id").ifEmpty { index.toString() },
            name = properties.text("name").ifEmpty { street.ifEmpty { "Unnamed place" } },
            detail = listOf(kind, street, properties.text("city")).filter(String::isNotEmpty).joinToString(" · "),
            at = at,
            distanceKm = distanceKm(origin, at),
        )
    }.filter { it.distanceKm <= NEARBY_RADIUS_KM }.sortedBy { it.distanceKm }.take(NEARBY_RESULT_LIMIT)

fun parseDrivingRoute(json: JSONObject): DrivingRoute? {
    val found = json.optJSONArray("routes")?.optJSONObject(0) ?: return null
    val coordinates = found.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
    val points = (0 until coordinates.length()).mapNotNull { coordinates.optJSONArray(it).coordinate() }
    return if (points.size < 2) null else DrivingRoute(points, found.optDouble("duration"))
}

fun routeMidpoint(points: List<LatLon>): LatLon? {
    val legs = points.zipWithNext { from, to -> Triple(from, to, distanceKm(from, to)) }
    var remaining = legs.sumOf { it.third } / 2
    for ((from, to, km) in legs) {
        if (km > 0 && remaining <= km) {
            val share = remaining / km
            return LatLon(
                from.latitude + (to.latitude - from.latitude) * share,
                from.longitude + (to.longitude - from.longitude) * share,
            )
        }
        remaining -= km
    }
    return points.firstOrNull()
}

fun routeGeoJson(points: List<LatLon>, color: String, width: Int): String {
    val line = JSONArray(points.map { JSONArray(listOf(it.longitude, it.latitude)) })
    val feature = JSONObject()
        .put("type", "Feature")
        .put("properties", JSONObject().put("color", color).put("width", width))
        .put("geometry", JSONObject().put("type", "LineString").put("coordinates", line))
    return JSONObject().put("type", "FeatureCollection").put("features", JSONArray().put(feature)).toString()
}

fun mergePlaces(first: List<NearbyPlace>, second: List<NearbyPlace>): List<NearbyPlace> =
    (first + second).distinctBy { it.id }.take(NEARBY_RESULT_LIMIT)

suspend fun ListingReads.searchNearby(query: String, origin: LatLon, listingId: String): List<NearbyPlace> {
    val category = NearbyCategory.of(query) ?: return namedPlaces(query, origin)
    val listed = runCatchingIo { categoryPlaces(listingId, category) }
    val byCategory = listed.getOrDefault(emptyList())
    if (byCategory.size >= NEARBY_RESULT_LIMIT) return byCategory.take(NEARBY_RESULT_LIMIT)
    val named = runCatchingIo { namedPlaces(query, origin) }
    named.exceptionOrNull()?.let { if (listed.isFailure) throw it }
    return mergePlaces(byCategory, named.getOrDefault(emptyList()))
}
