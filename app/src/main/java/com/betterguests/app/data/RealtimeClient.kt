package com.betterguests.app.data

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

private const val REALTIME_PATH = "/api/v1/realtime"
private const val READY_TIMEOUT_MS = 15_000L
private const val PING_SECONDS = 30L
private const val RELEASE_AFTER_MS = 1_000L
private const val NORMAL_CLOSURE = 1000

class RealtimeClient(
    baseUrl: String,
    private val token: suspend () -> String?,
    scope: CoroutineScope,
    private val roll: () -> Double = Random.Default::nextDouble,
) : Realtime {
    private val address = baseUrl.trimEnd('/')
    private val http by lazy { OkHttpClient.Builder().pingInterval(PING_SECONDS, TimeUnit.SECONDS).build() }
    private val mutableConnected = MutableStateFlow(false)

    @Volatile
    private var socket: WebSocket? = null

    override val connected: StateFlow<Boolean> = mutableConnected

    private val shared: Flow<RealtimeFrame> = channelFlow { keepConnected() }
        .shareIn(scope, SharingStarted.WhileSubscribed(RELEASE_AFTER_MS))

    override fun frames(): Flow<RealtimeFrame> = shared

    override fun send(type: String, data: JSONObject): Boolean {
        val open = socket?.takeIf { mutableConnected.value } ?: return false
        return open.send(JSONObject().put("type", type).put("data", data).toString())
    }

    private suspend fun ProducerScope<RealtimeFrame>.keepConnected() {
        if (address.isEmpty()) return
        var attempt = 0
        while (isActive) {
            val bearer = try {
                token()
            } catch (_: IOException) {
                null
            }
            if (bearer != null && holdConnection(bearer)) attempt = 0
            delay(reconnectDelayMillis(attempt, roll()))
            attempt++
        }
    }

    private suspend fun ProducerScope<RealtimeFrame>.holdConnection(bearer: String): Boolean = coroutineScope {
        val closed = CompletableDeferred<Unit>()
        var ready = false
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(JSONObject().put("type", "auth").put("token", bearer).toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val frame = parseFrame(text) ?: return
                if (frame.type == READY_FRAME) {
                    ready = true
                    mutableConnected.value = true
                }
                trySend(frame)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(NORMAL_CLOSURE, null)
                closed.complete(Unit)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                closed.complete(Unit)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                closed.complete(Unit)
            }
        }
        val opened = http.newWebSocket(Request.Builder().url(address + REALTIME_PATH).build(), listener)
        socket = opened
        val readiness = launch {
            delay(READY_TIMEOUT_MS)
            if (!ready) closed.complete(Unit)
        }
        try {
            closed.await()
        } finally {
            readiness.cancel()
            socket = null
            mutableConnected.value = false
            if (!opened.close(NORMAL_CLOSURE, null)) opened.cancel()
        }
        ready
    }
}
