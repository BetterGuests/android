package com.betterguests.app.data

import com.betterguests.app.ui.SearchCriteria
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DestinationTest {
    @Test
    fun everyCommonWayOfTypingTheSmokyMountainsFindsTheArea() {
        listOf(
            "Smoky Mountains",
            "smokey mountains",
            "smokey moutnians",
            "Smoky Mountain",
            "smoky mtns",
            "the Smokies",
            "smokeys",
            "Great Smoky Mountains National Park",
            "Smoky Mountains, TN",
            "  smoky mountains  ",
        ).forEach { assertNotNull(it, destinationNamed(it)) }
    }

    @Test
    fun streetsTownsAndOtherMountainsAreNotTheSmokyMountains() {
        listOf("Smoky Mountains Drive", "Smoky Hill", "Blue Ridge Mountains", "Gatlinburg", "")
            .forEach { assertNull(it, destinationNamed(it)) }
    }

    @Test
    fun searchingTheSmokiesKeepsTheStaysInsideThem() {
        fun stayAt(id: String, latitude: Double, longitude: Double) = parseStay(
            JSONObject("""{"id":"$id","title":"Cabin","location":{"city":"Town","region":"TN","latitude":$latitude,"longitude":$longitude}}"""),
        )
        val stays = listOf(stayAt("in", 35.868, -83.562), stayAt("out", 36.16, -86.78))

        val found = stays.filter(SearchCriteria(where = "smokey moutnians")::matches)

        assertEquals(listOf("in"), found.map(Stay::id))
    }
}
