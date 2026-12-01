package com.betterguests.app.data

import java.io.IOException
import java.net.URLEncoder

private const val PHOTON_BASE_URL = "https://photon.komoot.io"
private const val OSRM_BASE_URL = "https://router.project-osrm.org"
private const val NAME_FETCH_LIMIT = 20

interface ListingReads {
    suspend fun listingReviews(id: String): ListingReviews

    suspend fun reviewSummary(id: String): ListingReviewSummary

    suspend fun categoryPlaces(listingId: String, category: NearbyCategory): List<NearbyPlace>

    suspend fun namedPlaces(query: String, origin: LatLon): List<NearbyPlace>

    suspend fun drivingRoute(from: LatLon, to: LatLon): DrivingRoute
}

class HttpListingReads(
    private val api: ApiClient,
    private val placeNames: ApiClient = ApiClient(PHOTON_BASE_URL),
    private val routes: ApiClient = ApiClient(OSRM_BASE_URL),
) : ListingReads {
    override suspend fun listingReviews(id: String): ListingReviews =
        parseListingReviews(api.get("/api/v1/listings/${encodeSegment(id)}/reviews"))

    override suspend fun reviewSummary(id: String): ListingReviewSummary =
        parseListingReviewSummary(api.get("/api/v1/listings/${encodeSegment(id)}/reviews/summary"))

    override suspend fun categoryPlaces(listingId: String, category: NearbyCategory): List<NearbyPlace> =
        parseCategoryPlaces(
            api.get("/api/v1/listings/${encodeSegment(listingId)}/nearby?category=${category.id}"),
        )

    override suspend fun namedPlaces(query: String, origin: LatLon): List<NearbyPlace> {
        val term = URLEncoder.encode(query.trim(), "UTF-8")
        val json = placeNames.get(
            "/api/?q=$term&lat=${origin.latitude}&lon=${origin.longitude}&limit=$NAME_FETCH_LIMIT&lang=en",
        )
        return parseNamedPlaces(json, origin)
    }

    override suspend fun drivingRoute(from: LatLon, to: LatLon): DrivingRoute {
        val path = "${from.longitude},${from.latitude};${to.longitude},${to.latitude}"
        val json = routes.get("/route/v1/driving/$path?overview=full&geometries=geojson")
        return parseDrivingRoute(json) ?: throw IOException("No route found")
    }
}

suspend fun <T> runCatchingIo(request: suspend () -> T): Result<T> = try {
    Result.success(request())
} catch (failure: IOException) {
    Result.failure(failure)
}
