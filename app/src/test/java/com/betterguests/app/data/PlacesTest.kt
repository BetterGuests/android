package com.betterguests.app.data

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PlacesTest {
    private val home = LatLon(34.87, -111.76)

    private fun place(id: String) = NearbyPlace(id, id, "", home, 0.0)

    private class FakeReads(
        private val category: () -> List<NearbyPlace>,
        private val named: () -> List<NearbyPlace>,
    ) : ListingReads {
        override suspend fun listingReviews(id: String) = noReviews
        override suspend fun reviewSummary(id: String) = ListingReviewSummary("", 0, "")
        override suspend fun categoryPlaces(listingId: String, category: NearbyCategory) = category()
        override suspend fun namedPlaces(query: String, origin: LatLon) = named()
        override suspend fun drivingRoute(from: LatLon, to: LatLon) = DrivingRoute(listOf(from, to), null)
    }

    @Test
    fun partialWordsMatchACategoryOnlyFromThreeLetters() {
        assertEquals(NearbyCategory.Coffee, NearbyCategory.of(" Coff "))
        assertNull(NearbyCategory.of("co"))
    }

    @Test
    fun categorySearchFallsBackToNamesWhenTheServerFails() = runBlocking {
        val reads = FakeReads({ throw IOException() }, { listOf(place("a")) })
        assertEquals(listOf("a"), reads.searchNearby("coffee", home, "1").map { it.id })
    }

    @Test
    fun searchFailsOnlyWhenBothSourcesFail() {
        val reads = FakeReads({ throw IOException() }, { throw IOException() })
        assertThrows(IOException::class.java) { runBlocking { reads.searchNearby("coffee", home, "1") } }
    }

    @Test
    fun serverPlacesComeFirstWithoutRepeats() = runBlocking {
        val reads = FakeReads({ listOf(place("a")) }, { listOf(place("a"), place("b")) })
        assertEquals(listOf("a", "b"), reads.searchNearby("coffee", home, "1").map { it.id })
    }

    @Test
    fun namedPlacesFartherThanSixtyKilometresAreDropped() {
        val json = JSONObject(
            """{"features":[
            {"geometry":{"coordinates":[-111.761,34.871]},"properties":{"name":"Near","osm_value":"cafe"}},
            {"geometry":{"coordinates":[-112.9,34.87]},"properties":{"name":"Far"}}]}""",
        )
        val found = parseNamedPlaces(json, home)
        assertEquals(listOf("Near"), found.map { it.name })
        assertEquals("Cafe", found.single().detail)
    }

    @Test
    fun distancesAndDriveTimesReadLikeTheWebsite() {
        assertEquals("Nearby", formatMiles(0.1))
        assertEquals("6.2 mi", formatMiles(10.0))
        assertEquals("62 mi", formatMiles(100.0))
        assertEquals("1 min", formatMinutes(5.0))
        assertEquals("1 hr 5 min", formatMinutes(3900.0))
    }
}
