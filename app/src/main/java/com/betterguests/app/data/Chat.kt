package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.Instant
import java.time.OffsetDateTime

const val MAX_MESSAGE_LENGTH = 4000
const val MAX_SEND_ATTEMPTS = 4
const val REPLY_PREVIEW_LENGTH = 200

val REACTION_EMOJI = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

private const val RETRY_BASE_MS = 1_000L
private const val RETRY_MAX_MS = 8_000L
private const val UNPROCESSABLE = 422
private const val TOO_MANY_REQUESTS = 429

data class OutgoingMessage(val id: String, val body: String, val replyToId: String? = null)

data class ReactionGroup(val emoji: String, val count: Int, val mine: Boolean)

private fun sentAt(message: ChatMessage): Instant =
    runCatching { OffsetDateTime.parse(message.createdAt).toInstant() }.getOrDefault(Instant.EPOCH)

private val byTime = compareBy<ChatMessage>(::sentAt).thenBy { it.id }

fun mergeMessages(current: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
    val known = LinkedHashMap<String, ChatMessage>()
    current.forEach { known[it.id] = it }
    incoming.forEach { message ->
        val existing = known[message.id]
        val staleCopy = existing != null && existing.delivery == null && message.delivery != null
        if (!staleCopy) known[message.id] = message
    }
    val (pending, confirmed) = known.values.partition { it.delivery != null }
    return confirmed.sortedWith(byTime) + pending
}

fun reconcileLatest(current: List<ChatMessage>, latest: MessagePage): List<ChatMessage> {
    val oldest = latest.messages.firstOrNull()?.let(::sentAt)
    val fresh = latest.messages.mapTo(mutableSetOf()) { it.id }
    val kept = current.filter { message ->
        when {
            message.delivery != null -> message.id !in fresh
            !latest.hasMore || oldest == null -> false
            else -> sentAt(message) < oldest
        }
    }
    return mergeMessages(kept, latest.messages)
}

private fun List<ChatMessage>.changing(id: String, change: (ChatMessage) -> ChatMessage): List<ChatMessage> =
    map { if (it.id == id) change(it) else it }

fun List<ChatMessage>.withReactions(id: String, reactions: List<Reaction>): List<ChatMessage> =
    changing(id) { it.copy(reactions = reactions) }

fun List<ChatMessage>.withDelivery(id: String, delivery: Delivery): List<ChatMessage> =
    changing(id) { it.copy(delivery = delivery) }

private fun ChatMessage.withoutQuoteOf(id: String): ChatMessage {
    val reply = replyTo
    return if (reply?.messageId == id) copy(replyTo = reply.copy(body = "")) else this
}

fun List<ChatMessage>.withRemovalNote(id: String): List<ChatMessage> = map { message ->
    if (message.id == id) {
        message.copy(body = "", details = "", reactions = emptyList(), replyTo = null, removed = true)
    } else {
        message.withoutQuoteOf(id)
    }
}

fun toggledReactions(reactions: List<Reaction>, emoji: String, role: String): List<Reaction> {
    val own = Reaction(emoji, role)
    return if (own in reactions) reactions - own else reactions + own
}

fun groupReactions(reactions: List<Reaction>, viewer: String): List<ReactionGroup> =
    reactions.groupBy { it.emoji }.map { (emoji, same) ->
        ReactionGroup(emoji, same.size, same.any { it.role == viewer })
    }

fun pendingMessage(
    outgoing: OutgoingMessage,
    role: String,
    replyingTo: ChatMessage?,
    now: Instant,
): ChatMessage = ChatMessage(
    id = outgoing.id,
    senderRole = role,
    body = outgoing.body,
    createdAt = now.toString(),
    bookingId = "",
    replyTo = replyingTo?.let { Reply(it.id, it.senderRole, it.body.take(REPLY_PREVIEW_LENGTH)) },
    reactions = emptyList(),
    automatic = false,
    isPrivate = false,
    delivery = Delivery.Sending,
)

private val IOException.httpStatus: Int
    get() = (this as? ApiException)?.status ?: ApiException.UNREACHABLE

fun isRetryable(status: Int): Boolean =
    status == ApiException.UNREACHABLE ||
        status == HttpURLConnection.HTTP_CLIENT_TIMEOUT ||
        status == TOO_MANY_REQUESTS ||
        status >= HttpURLConnection.HTTP_INTERNAL_ERROR

fun retryDelayMillis(attempt: Int): Long =
    minOf(RETRY_MAX_MS, RETRY_BASE_MS shl (attempt - 1).coerceAtLeast(0))

sealed interface SendOutcome {
    data class Sent(val message: ChatMessage) : SendOutcome

    data class Refused(val reason: String) : SendOutcome

    data object Failed : SendOutcome
}

suspend fun deliver(
    member: MemberSource,
    conversationId: String,
    outgoing: OutgoingMessage,
    pause: suspend (Long) -> Unit,
): SendOutcome {
    var attempt = 1
    while (true) {
        try {
            return SendOutcome.Sent(member.sendMessage(conversationId, outgoing))
        } catch (failure: IOException) {
            val status = failure.httpStatus
            if (status == UNPROCESSABLE) return SendOutcome.Refused(toastMessage(failure))
            if (!isRetryable(status) || attempt >= MAX_SEND_ATTEMPTS) return SendOutcome.Failed
            pause(retryDelayMillis(attempt))
            attempt++
        }
    }
}

fun toastMessage(failure: IOException): String {
    val status = failure.httpStatus
    return when {
        status == ApiException.UNREACHABLE -> "You seem to be offline. Check your connection and try again."
        status >= HttpURLConnection.HTTP_INTERNAL_ERROR -> "Something broke on our side. Try again in a moment."
        status == HttpURLConnection.HTTP_UNAUTHORIZED -> "Please sign in to do that."
        status == HttpURLConnection.HTTP_FORBIDDEN -> "You do not have access to that."
        status == HttpURLConnection.HTTP_NOT_FOUND -> "We could not find that."
        status == TOO_MANY_REQUESTS -> "Too many requests. Give it a moment."
        else -> failure.message?.takeIf(String::isNotEmpty) ?: "Something went wrong. Try again."
    }
}
