package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.DrivingRoute
import com.betterguests.app.data.LatLon
import com.betterguests.app.data.ListingReads
import com.betterguests.app.data.ListingReviews
import com.betterguests.app.data.NearbyCategory
import com.betterguests.app.data.NearbyPlace
import com.betterguests.app.data.ListingReviewSummary
import com.betterguests.app.data.noReviews
import com.betterguests.app.data.parseCategoryPlaces
import com.betterguests.app.data.parseListingReviews
import com.betterguests.app.data.parseListingReviewSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class FixtureListingReads(private val context: Context) : ListingReads {
    override suspend fun listingReviews(id: String): ListingReviews =
        if (id == "fixture-1") parseListingReviews(read("reviews.json")) else noReviews

    override suspend fun reviewSummary(id: String): ListingReviewSummary =
        parseListingReviewSummary(if (id == "fixture-1") read("review_summary.json") else JSONObject())

    override suspend fun categoryPlaces(listingId: String, category: NearbyCategory): List<NearbyPlace> =
        parseCategoryPlaces(read("nearby.json"))

    override suspend fun namedPlaces(query: String, origin: LatLon): List<NearbyPlace> =
        parseCategoryPlaces(read("nearby.json")).filter { it.name.contains(query.trim(), ignoreCase = true) }

    override suspend fun drivingRoute(from: LatLon, to: LatLon): DrivingRoute = DrivingRoute(listOf(from, to), null)

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
