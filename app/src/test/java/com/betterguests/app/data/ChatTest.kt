package com.betterguests.app.data

import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SENT = """{"id":"m1","sender_role":"guest","body":"Hi","created_at":"2026-12-01T10:00:00Z"}"""

class ChatTest {
    private val server = StubServer()
    private val member = HttpMemberSource(ApiClient(server.url, { "t" }))

    @After
    fun stop() = server.close()

    private fun message(id: String, at: String, role: String = "guest", delivery: Delivery? = null) =
        ChatMessage(id, role, id, at, "", null, emptyList(), false, false, delivery = delivery)

    @Test
    fun sendingPostsTheClientIdBodyAndQuotedMessage() = runBlocking {
        server.reply(201, SENT)

        member.sendMessage("c1", OutgoingMessage("m1", "Hi", "m0"))

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/conversations/c1/messages", sent.path)
        val body = JSONObject(sent.body)
        assertEquals("m1", body.getString("id"))
        assertEquals("Hi", body.getString("body"))
        assertEquals("m0", body.getString("reply_to_id"))
    }

    @Test
    fun sendingWithoutAQuoteLeavesTheReplyFieldOut() = runBlocking {
        server.reply(201, SENT)

        member.sendMessage("c1", OutgoingMessage("m1", "Hi"))

        assertFalse(JSONObject(server.received().body).has("reply_to_id"))
    }

    @Test
    fun reactingPostsTheEmojiAndReadsTheSavedReactions() = runBlocking {
        server.reply(200, """{"reactions":[{"emoji":"👍","role":"guest"}]}""")

        val saved = member.toggleReaction("c1", "m1", "👍")

        val sent = server.received()
        assertEquals("/api/v1/conversations/c1/messages/m1/reactions", sent.path)
        assertEquals("👍", JSONObject(sent.body).getString("emoji"))
        assertEquals(listOf(Reaction("👍", "guest")), saved)
    }

    @Test
    fun pinningPutsTheChosenState() = runBlocking {
        server.reply(204)

        member.pinConversation("c1", true)

        val sent = server.received()
        assertEquals("PUT", sent.method)
        assertEquals("/api/v1/conversations/c1/pin", sent.path)
        assertTrue(JSONObject(sent.body).getBoolean("pinned"))
    }

    @Test
    fun markingReadPostsToTheReadRoute() = runBlocking {
        server.reply(204)

        member.markRead("c1")

        val sent = server.received()
        assertEquals("POST", sent.method)
        assertEquals("/api/v1/conversations/c1/read", sent.path)
    }

    @Test
    fun openingAConversationSendsOnlyTheTargetGiven() = runBlocking {
        server.reply(200, """{"id":"c1"}""")
        server.reply(200, """{"id":"c2"}""")

        assertEquals("c1", member.openConversation(listingId = "l1").id)
        assertEquals("c2", member.openConversation(bookingId = "b1").id)

        val byListing = server.received()
        assertEquals("/api/v1/conversations", byListing.path)
        assertEquals("""{"listing_id":"l1"}""", byListing.body)
        assertEquals("""{"booking_id":"b1"}""", server.received().body)
    }

    @Test
    fun earlierMessagesAreAskedForBeforeTheOldestTime() = runBlocking {
        server.reply(200, """{"messages":[],"has_more":false}""")

        member.messages("c1", "2026-12-01T10:00:00.5+00:00")

        assertEquals(
            "/api/v1/conversations/c1/messages?before=2026-12-01T10%3A00%3A00.5%2B00%3A00",
            server.received().path,
        )
    }

    @Test
    fun aRefusedMessageHandsBackTheServerReasonWithoutRetrying() = runBlocking {
        server.reply(422, """{"error":"Keep contact details and payments on Better Guests."}""")

        val outcome = deliver(member, "c1", OutgoingMessage("m1", "5551234567")) {}

        assertEquals(SendOutcome.Refused("Keep contact details and payments on Better Guests."), outcome)
        server.received()
        assertEquals(0, server.pending)
    }

    @Test
    fun aServerErrorIsRetriedWithGrowingPausesThenGivesUp() = runBlocking {
        repeat(MAX_SEND_ATTEMPTS) { server.reply(500) }
        val pauses = mutableListOf<Long>()

        val outcome = deliver(member, "c1", OutgoingMessage("m1", "Hi")) { pauses += it }

        assertEquals(SendOutcome.Failed, outcome)
        assertEquals(listOf(1_000L, 2_000L, 4_000L), pauses)
    }

    @Test
    fun aRetryThatSucceedsReturnsTheSavedMessage() = runBlocking {
        server.reply(429)
        server.reply(201, SENT)

        val outcome = deliver(member, "c1", OutgoingMessage("m1", "Hi")) {}

        assertEquals("m1", (outcome as SendOutcome.Sent).message.id)
    }

    @Test
    fun aMissingConversationIsNotRetried() = runBlocking {
        server.reply(404)

        assertEquals(SendOutcome.Failed, deliver(member, "c1", OutgoingMessage("m1", "Hi")) {})
        server.received()
        assertEquals(0, server.pending)
    }

    @Test
    fun mergedMessagesSortByInstantAndKeepPendingOnesLast() {
        val pending = message("p", "2026-12-01T08:00:00Z", delivery = Delivery.Sending)
        val later = message("b", "2026-12-01T10:00:00.5Z")
        val earlier = message("a", "2026-12-01T10:00:00Z")

        val merged = mergeMessages(listOf(pending, later), listOf(earlier))

        assertEquals(listOf("a", "b", "p"), merged.map { it.id })
    }

    @Test
    fun aPendingCopyNeverReplacesTheSavedMessage() {
        val saved = message("a", "2026-12-01T10:00:00Z")

        val merged = mergeMessages(listOf(saved), listOf(saved.copy(delivery = Delivery.Failed)))

        assertNull(merged.single().delivery)
    }

    @Test
    fun catchingUpKeepsOlderPagesAndDropsMessagesDeletedMeanwhile() {
        val old = message("old", "2026-11-01T10:00:00Z")
        val deleted = message("gone", "2026-12-01T11:00:00Z")
        val pending = message("p", "2026-12-01T12:00:00Z", delivery = Delivery.Sending)
        val latest = MessagePage(listOf(message("new", "2026-12-01T10:00:00Z")), hasMore = true)

        val caughtUp = reconcileLatest(listOf(old, deleted, pending), latest)

        assertEquals(listOf("old", "new", "p"), caughtUp.map { it.id })
    }

    @Test
    fun aDeletedMessageLeavesANoteAndBlanksQuotesOfIt() {
        val original = message("a", "2026-12-01T10:00:00Z", "host")
        val reply = message("b", "2026-12-01T11:00:00Z").copy(replyTo = Reply("a", "host", "a"))

        val noted = listOf(original, reply).withRemovalNote("a")

        assertTrue(noted[0].removed)
        assertEquals("", noted[0].body)
        assertEquals("", noted[1].replyTo?.body)
    }

    @Test
    fun reactingTwiceTakesTheReactionBack() {
        val once = toggledReactions(listOf(Reaction("👍", "host")), "👍", "guest")

        assertEquals(listOf(ReactionGroup("👍", 2, true)), groupReactions(once, "guest"))
        assertEquals(listOf(Reaction("👍", "host")), toggledReactions(once, "👍", "guest"))
    }

    @Test
    fun entryDetailsReplaceTheStoredBody() {
        val parsed = parseMessage(JSONObject("""{"id":"m","body":"Here is how to get in.","details":"Code 4417"}"""))

        assertEquals("Code 4417", parsed.shownText)
    }

    @Test
    fun typingPingsAreSpacedAndEndWithOneIdle() {
        val pinger = TypingPinger()

        assertEquals(TypingSignal.Typing, pinger.next("H", 0))
        assertNull(pinger.next("He", 1_000))
        assertEquals(TypingSignal.Typing, pinger.next("Hel", TYPING_PING_MS))
        assertEquals(TypingSignal.Idle, pinger.next("", 4_000))
        assertNull(pinger.stop())
    }

    @Test
    fun threadEventsAreLimitedToThisConversationAndTheOtherPerson() {
        fun event(type: String, data: String) =
            threadEvent(RealtimeFrame(type, JSONObject(data)), "c1", "guest")

        assertNull(event("typing", """{"conversation_id":"c2","role":"host"}"""))
        assertNull(event("typing", """{"conversation_id":"c1","role":"guest"}"""))
        assertEquals(ThreadEvent.Typing(idle = false), event("typing", """{"conversation_id":"c1","role":"host"}"""))
        assertEquals(
            ThreadEvent.Deleted("m1"),
            event("message_deleted", """{"conversation_id":"c1","message_id":"m1"}"""),
        )
        val arrived = event("message", """{"conversation_id":"c1","message":$SENT}""")
        assertEquals("m1", (arrived as ThreadEvent.Arrived).message.id)
        assertEquals(ThreadEvent.Reconnected, event(READY_FRAME, "{}"))
    }

    @Test
    fun reconnectsBackOffUpToHalfAMinute() {
        assertEquals(1_000L, reconnectDelayMillis(0, 1.0))
        assertEquals(700L, reconnectDelayMillis(0, 0.0))
        assertEquals(8_000L, reconnectDelayMillis(3, 1.0))
        assertEquals(30_000L, reconnectDelayMillis(40, 1.0))
    }

    @Test
    fun pendingMessagesQuoteTheMessageBeingAnswered() {
        val quoted = message("a", "2026-12-01T10:00:00Z", "host")

        val pending = pendingMessage(OutgoingMessage("p", "Sure"), "guest", quoted, Instant.EPOCH)

        assertEquals(Reply("a", "host", "a"), pending.replyTo)
        assertEquals(Delivery.Sending, pending.delivery)
    }
}
