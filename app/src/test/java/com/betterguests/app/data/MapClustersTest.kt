package com.betterguests.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapClustersTest {
    private val sedona = MapPoint("sedona", LatLon(34.87, -111.76))
    private val casita = MapPoint("casita", LatLon(34.86, -111.79))
    private val boston = MapPoint("boston", LatLon(42.35, -71.08))

    @Test
    fun neighboursShareOneClusterFromFarAway() {
        val clusters = clusterPoints(listOf(sedona, casita, boston), 3.0)
        assertEquals(listOf(listOf("sedona", "casita"), listOf("boston")), clusters.map { it.ids })
        assertEquals(34.865, clusters.first().at.latitude, 0.0001)
    }

    @Test
    fun neighboursSeparateWhenZoomedIn() {
        assertEquals(2, clusterPoints(listOf(sedona, casita), 13.0).size)
    }

    @Test
    fun tappingAClusterZoomsUntilItSplits() {
        val target = splitZoom(listOf(sedona, casita), 3.0, 18.0)
        assertTrue(target in 3.0..18.0)
        assertEquals(2, clusterPoints(listOf(sedona, casita), target).size)
    }

    @Test
    fun staysAtOneAddressStopAtTheClosestZoom() {
        assertEquals(18.0, splitZoom(listOf(sedona, sedona.copy(id = "twin")), 3.0, 18.0), 0.0)
    }

    @Test
    fun longCountsAreCapped() {
        assertEquals("99+", clusterLabel(100))
    }
}
