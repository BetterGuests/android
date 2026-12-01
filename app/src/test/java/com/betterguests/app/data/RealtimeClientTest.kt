package com.betterguests.app.data

import java.io.DataInputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ACCEPT_SALT = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
private const val WAIT_MS = 10_000L
private const val TEXT_FRAME = 0x81
private const val LENGTH_MASK = 0x7F
private const val EXTENDED_LENGTH = 126

class RealtimeClientTest {
    private val socket = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val heard = LinkedBlockingQueue<String>()
    private val paths = LinkedBlockingQueue<String>()

    @After
    fun stop() {
        scope.cancel()
        socket.close()
    }

    @Test
    fun theFirstFrameSignsInAndReadyMarksTheClientConnected() = runBlocking {
        thread(isDaemon = true) { serveOneSocket() }
        val client = RealtimeClient("http://127.0.0.1:${socket.localPort}", { "secret" }, scope)

        val ready = withTimeout(WAIT_MS) { client.frames().first() }

        assertEquals(READY_FRAME, ready.type)
        assertEquals("/api/v1/realtime", paths.poll(WAIT_MS, TimeUnit.MILLISECONDS))
        val auth = JSONObject(requireNotNull(heard.poll(WAIT_MS, TimeUnit.MILLISECONDS)))
        assertEquals("auth", auth.getString("type"))
        assertEquals("secret", auth.getString("token"))
        assertTrue(client.connected.value)
    }

    private fun serveOneSocket() {
        socket.accept().use { connection ->
            val input = connection.getInputStream()
            paths.put(input.line().split(" ")[1])
            val headers = generateSequence { input.line().ifEmpty { null } }
                .associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
            val digest = MessageDigest.getInstance("SHA-1")
                .digest((headers.getValue("sec-websocket-key") + ACCEPT_SALT).toByteArray())
            val output = connection.getOutputStream()
            output.write(
                (
                    "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                        "Sec-WebSocket-Accept: ${Base64.getEncoder().encodeToString(digest)}\r\n\r\n"
                    ).toByteArray(),
            )
            output.flush()
            heard.put(DataInputStream(input).clientText())
            val ready = """{"type":"ready"}""".toByteArray()
            output.write(byteArrayOf(TEXT_FRAME.toByte(), ready.size.toByte()) + ready)
            output.flush()
            while (input.read() >= 0) continue
        }
    }

    private fun DataInputStream.clientText(): String {
        readUnsignedByte()
        val short = readUnsignedByte() and LENGTH_MASK
        val length = if (short == EXTENDED_LENGTH) readUnsignedShort() else short
        val mask = ByteArray(4).also(::readFully)
        val payload = ByteArray(length).also(::readFully)
        return String(ByteArray(length) { (payload[it].toInt() xor mask[it % 4].toInt()).toByte() })
    }

    private fun InputStream.line(): String {
        val text = StringBuilder()
        while (true) {
            val next = read()
            if (next < 0 || next == '\n'.code) return text.toString().trimEnd('\r')
            text.append(next.toChar())
        }
    }
}
