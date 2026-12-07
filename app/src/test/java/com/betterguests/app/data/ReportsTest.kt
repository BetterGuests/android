package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportsTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    @Test
    fun aConversationReportCarriesOnlyTheConversationId() = runBlocking {
        server.reply(201, "{}")
        val subject = ReportSubject.OfConversation("c1", ReportTarget.Host)

        member.fileReport(ReportRequest(subject, ReportReason.Scam, "  Asked for cash  "))

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/reports", sent.path)
        val body = JSONObject(sent.body)
        assertEquals("host", body.getString("target"))
        assertEquals("scam", body.getString("reason"))
        assertEquals("Asked for cash", body.getString("details"))
        assertEquals("c1", body.getString("conversation_id"))
        assertFalse(body.has("listing_id"))
        assertFalse(body.has("booking_id"))
    }

    @Test
    fun listingAndBookingReportsUseTheirOwnAnchor() {
        val listing = ReportRequest(ReportSubject.OfListing("l1"), ReportReason.NotReal, "x").toJson()
        val booking = ReportRequest(ReportSubject.OfBooking("b1", ReportTarget.Guest), ReportReason.PropertyDamage, "x").toJson()

        assertEquals("l1", listing.getString("listing_id"))
        assertEquals("listing", listing.getString("target"))
        assertEquals("b1", booking.getString("booking_id"))
        assertEquals("property_damage", booking.getString("reason"))
    }

    @Test
    fun guestsOnlyHaveTheDamageReason() {
        assertTrue(ReportReason.PropertyDamage in ReportTarget.Guest.reasons)
        assertFalse(ReportReason.PropertyDamage in ReportTarget.Host.reasons)
    }

    @Test
    fun blankDetailsCannotBeSent() {
        assertFalse(ReportRequest(ReportSubject.OfListing("l1"), ReportReason.Other, "  ").canSend)
    }
}
