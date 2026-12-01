package com.betterguests.app.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class ConversationStay(val bookingId: String, val startsOn: String, val endsOn: String, val status: BookingStatus)

data class Conversation(
    val id: String,
    val listingId: String,
    val listingTitle: String,
    val isHost: Boolean,
    val counterpartyName: String,
    val counterpartyAvatarUrl: String?,
    val lastMessageAt: String,
    val lastMessagePreview: String,
    val unreadCount: Int,
    val replyMinutes: Int,
    val pinned: Boolean,
    val stayEnded: Boolean,
    val stay: ConversationStay?,
    val canDelete: Boolean,
) {
    val role: String = if (isHost) "host" else "guest"
}

data class Reaction(val emoji: String, val role: String)

data class Reply(val messageId: String, val senderRole: String, val body: String)

enum class Delivery { Sending, Failed }

data class ChatMessage(
    val id: String,
    val senderRole: String,
    val body: String,
    val createdAt: String,
    val bookingId: String,
    val replyTo: Reply?,
    val reactions: List<Reaction>,
    val automatic: Boolean,
    val isPrivate: Boolean,
    val details: String = "",
    val delivery: Delivery? = null,
    val removed: Boolean = false,
) {
    val shownText: String get() = details.ifEmpty { body }
}

data class MessagePage(val messages: List<ChatMessage>, val hasMore: Boolean)

fun MessagePage.without(messageId: String): MessagePage = copy(
    messages = messages.filter { it.id != messageId }.map { message ->
        val reply = message.replyTo
        if (reply?.messageId == messageId) message.copy(replyTo = reply.copy(body = "")) else message
    },
)

fun parseConversation(json: JSONObject): Conversation {
    val stay = json.optJSONObject("stay")
    return Conversation(
        id = json.text("id"),
        listingId = json.text("listing_id"),
        listingTitle = json.text("listing_title"),
        isHost = json.text("role") == "host",
        counterpartyName = json.text("counterparty_name"),
        counterpartyAvatarUrl = json.text("counterparty_avatar_url").ifEmpty { null },
        lastMessageAt = json.text("last_message_at"),
        lastMessagePreview = json.text("last_message_preview"),
        unreadCount = json.optInt("unread_count"),
        replyMinutes = json.optInt("counterparty_reply_minutes"),
        pinned = json.optBoolean("pinned"),
        stayEnded = json.optBoolean("stay_ended"),
        canDelete = json.optBoolean("can_delete"),
        stay = stay?.let {
            ConversationStay(
                it.text("booking_id"),
                it.text("starts_on").take(10),
                it.text("ends_on").take(10),
                BookingStatus.of(it.text("status")),
            )
        },
    )
}

fun parseConversations(json: JSONObject): List<Conversation> =
    json.optJSONArray("conversations").objects().map(::parseConversation)

fun parseReactions(array: JSONArray?): List<Reaction> =
    array.objects().map { Reaction(it.text("emoji"), it.text("role")) }

fun parseMessage(json: JSONObject) = ChatMessage(
    id = json.text("id"),
    senderRole = json.text("sender_role"),
    body = json.text("body"),
    createdAt = json.text("created_at"),
    bookingId = json.text("booking_id"),
    replyTo = json.optJSONObject("reply_to")?.let { Reply(it.text("id"), it.text("sender_role"), it.text("body")) },
    reactions = parseReactions(json.optJSONArray("reactions")),
    automatic = json.optBoolean("automatic"),
    isPrivate = json.optBoolean("private"),
    details = json.text("details"),
)

fun parseMessagePage(json: JSONObject): MessagePage =
    MessagePage(json.optJSONArray("messages").objects().map(::parseMessage), json.optBoolean("has_more"))

private val shortDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val longDay = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)

private fun localMoment(iso: String): ZonedDateTime? =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()

fun shortTime(iso: String, now: Instant = Instant.now()): String {
    val then = localMoment(iso) ?: return ""
    val age = Duration.between(then.toInstant(), now)
    return when {
        age.toMinutes() < 1 -> "now"
        age.toHours() < 1 -> "${age.toMinutes()}m"
        age.toDays() < 1 -> "${age.toHours()}h"
        else -> shortDay.format(then)
    }
}

fun clockTime(iso: String): String = localMoment(iso)?.let(clock::format).orEmpty()

fun dayLabel(iso: String): String = localMoment(iso)?.let(longDay::format).orEmpty()

fun stayLine(stay: ConversationStay?): String {
    if (stay == null) return "No dates yet"
    val start = runCatching { LocalDate.parse(stay.startsOn) }.getOrNull() ?: return stay.status.threadLabel
    val end = runCatching { LocalDate.parse(stay.endsOn) }.getOrNull() ?: return stay.status.threadLabel
    val sameMonth = start.year == end.year && start.month == end.month
    val last = if (sameMonth) end.dayOfMonth.toString() else shortDay.format(end)
    return "${shortDay.format(start)} – $last · ${stay.status.threadLabel}"
}

private const val HOUR = 60
private const val DAY = 24 * HOUR

fun replyTimeLabel(minutes: Int): String = when {
    minutes <= 0 -> ""
    minutes <= 5 -> "within a few minutes"
    minutes < HOUR -> "within ${(minutes + 4) / 5 * 5} minutes"
    minutes <= HOUR -> "within an hour"
    minutes < 6 * HOUR -> "within a few hours"
    minutes < DAY -> "within a day"
    else -> "in a day or more"
}
