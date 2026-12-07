package com.betterguests.app.data

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    @Test
    fun feedbackPostsTheKindStepAndTrimmedMessage() = runBlocking {
        server.reply(201, "{}")

        member.sendFeedback(FeedbackRequest(FeedbackKind.Idea, FeedbackStep.HostApproval, "  Add dark mode  ", "/app", null))

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/feedback", sent.path)
        val body = JSONObject(sent.body)
        assertEquals("idea", body.getString("kind"))
        assertEquals("host_approval", body.getString("step"))
        assertEquals("Add dark mode", body.getString("message"))
        assertEquals("android", body.getString("platform"))
        assertFalse(body.has("screenshot"))
    }

    @Test
    fun theScreenshotTravelsAsBase64() {
        val json = FeedbackRequest(FeedbackKind.Bug, FeedbackStep.General, "Broken", "/app", byteArrayOf(1, 2, 3)).toJson()

        assertEquals("AQID", json.getString("screenshot"))
    }

    @Test
    fun longMessagesAndPagesAreCut() {
        val request = FeedbackRequest(
            FeedbackKind.Bug,
            FeedbackStep.General,
            "a".repeat(FEEDBACK_MESSAGE_MAX + 50),
            "p".repeat(FEEDBACK_PAGE_MAX + 50),
            null,
        )

        assertEquals(FEEDBACK_MESSAGE_MAX, request.message.length)
        assertEquals(FEEDBACK_PAGE_MAX, request.page.length)
    }

    @Test
    fun blankMessagesCannotBeSent() {
        assertFalse(FeedbackRequest(FeedbackKind.Bug, FeedbackStep.General, "   ", "/app", null).canSend)
        assertTrue(FeedbackRequest(FeedbackKind.Bug, FeedbackStep.General, "x", "/app", null).canSend)
    }
}
