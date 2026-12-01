package com.betterguests.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.json.JSONException
import org.json.JSONObject

data class RealtimeFrame(val type: String, val data: JSONObject = JSONObject())

interface Realtime {
    val connected: StateFlow<Boolean>

    fun frames(): Flow<RealtimeFrame>

    fun send(type: String, data: JSONObject): Boolean
}

object SilentRealtime : Realtime {
    override val connected: StateFlow<Boolean> = MutableStateFlow(true)

    override fun frames(): Flow<RealtimeFrame> = emptyFlow()

    override fun send(type: String, data: JSONObject): Boolean = false
}

const val READY_FRAME = "ready"

val INBOX_FRAMES = setOf("message", "message_deleted", "booking", READY_FRAME)

private const val RECONNECT_BASE_MS = 1_000L
private const val RECONNECT_MAX_MS = 30_000L
private const val RECONNECT_JITTER = 0.3
private const val MAX_DOUBLINGS = 5

fun reconnectDelayMillis(attempt: Int, roll: Double): Long {
    val base = minOf(RECONNECT_MAX_MS, RECONNECT_BASE_MS shl attempt.coerceIn(0, MAX_DOUBLINGS))
    return Math.round(base * (1 - RECONNECT_JITTER + roll * RECONNECT_JITTER))
}

fun parseFrame(text: String): RealtimeFrame? = try {
    val json = JSONObject(text)
    val type = json.text("type")
    if (type.isEmpty()) null else RealtimeFrame(type, json.optJSONObject("data") ?: JSONObject())
} catch (_: JSONException) {
    null
}

fun conversationTopic(conversationId: String): String = "conversation:$conversationId"

fun Realtime.focus(topic: String): Boolean = send("focus", JSONObject().put("topic", topic))

fun Realtime.typing(conversationId: String, signal: TypingSignal): Boolean = send(
    "typing",
    JSONObject().put("conversation_id", conversationId).put("idle", signal == TypingSignal.Idle),
)

sealed interface ThreadEvent {
    data object Reconnected : ThreadEvent

    data class Presence(val here: Boolean) : ThreadEvent

    data class Typing(val idle: Boolean) : ThreadEvent

    data class Deleted(val messageId: String) : ThreadEvent

    data class Reacted(val messageId: String, val reactions: List<Reaction>) : ThreadEvent

    data class Arrived(val message: ChatMessage) : ThreadEvent
}

fun threadEvent(frame: RealtimeFrame, conversationId: String, myRole: String): ThreadEvent? {
    if (frame.type == READY_FRAME) return ThreadEvent.Reconnected
    val data = frame.data
    if (data.text("conversation_id") != conversationId) return null
    val fromOther = data.text("role") != myRole
    return when (frame.type) {
        "presence" -> ThreadEvent.Presence(data.optBoolean("here")).takeIf { fromOther }
        "typing" -> ThreadEvent.Typing(data.optBoolean("idle")).takeIf { fromOther }
        "message_deleted" -> ThreadEvent.Deleted(data.text("message_id"))
        "reactions" -> ThreadEvent.Reacted(data.text("message_id"), parseReactions(data.optJSONArray("reactions")))
        "message" -> data.optJSONObject("message")?.let { ThreadEvent.Arrived(parseMessage(it)) }
        else -> null
    }
}
