package com.betterguests.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WebLinksTest {
    private val base = "https://better-guests.com"

    private fun link(url: String) = webLink(url, base)

    @Test
    fun helpAndLegalPagesStayInTheApp() {
        assertEquals(WebLink.Page, link("https://better-guests.com/help#booking"))
        assertEquals(WebLink.Page, link("https://better-guests.com/task-policy/"))
    }

    @Test
    fun linksWithANativeScreenOpenIt() {
        assertEquals(WebLink.Screen("explore"), link("https://better-guests.com/"))
        assertEquals(WebLink.Screen("stay/abc-1"), link("https://better-guests.com/stays/abc-1"))
        assertEquals(WebLink.Screen("map"), link("https://better-guests.com/map?where=Sedona"))
    }

    @Test
    fun lookAlikeHostsAndPlainHttpLeaveTheApp() {
        assertEquals(WebLink.Outside, link("https://better-guests.com.example.net/help"))
        assertEquals(WebLink.Outside, link("http://better-guests.com/help"))
        assertEquals(WebLink.Outside, link("mailto:support@better-guests.com"))
    }

    @Test
    fun scriptAndFileAddressesAreBlocked() {
        assertEquals(WebLink.Blocked, link("javascript:alert(1)"))
        assertEquals(WebLink.Blocked, link("file:///data/data/app"))
        assertEquals(WebLink.Blocked, link("intent://open"))
    }
}
