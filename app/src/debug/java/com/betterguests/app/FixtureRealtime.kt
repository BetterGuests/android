package com.betterguests.app

import com.betterguests.app.data.Realtime
import com.betterguests.app.data.RealtimeFrame
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val NOTICE_MS = 1_500L
private const val TYPING_MS = 4_000L
private const val FRAME_BUFFER = 16

class FixtureRealtime : Realtime {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val frames = MutableSharedFlow<RealtimeFrame>(extraBufferCapacity = FRAME_BUFFER)

    override val connected: StateFlow<Boolean> = MutableStateFlow(true)

    override fun frames(): Flow<RealtimeFrame> = frames

    override fun send(type: String, data: JSONObject): Boolean = true

    fun notice(afterMillis: Long) {
        scope.launch {
            delay(afterMillis)
            frames.emit(RealtimeFrame("notification"))
        }
    }

    fun answer(conversationId: String, role: String, heard: String) {
        fun frame(type: String, data: JSONObject) =
            RealtimeFrame(type, data.put("conversation_id", conversationId))
        scope.launch {
            delay(NOTICE_MS)
            if (heard.contains("undo", ignoreCase = true)) {
                frames.emit(frame("message_deleted", JSONObject().put("message_id", "m6")))
                return@launch
            }
            frames.emit(frame("typing", JSONObject().put("role", role)))
            delay(TYPING_MS)
            val reply = JSONObject()
                .put("id", UUID.randomUUID().toString())
                .put("sender_role", role)
                .put("body", "Sounds good, see you then.")
                .put("created_at", Instant.now().toString())
            frames.emit(frame("message", JSONObject().put("message", reply)))
        }
    }
}
