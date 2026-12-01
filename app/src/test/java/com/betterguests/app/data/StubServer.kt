package com.betterguests.app.data

import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val WAIT_SECONDS = 5L

data class Received(val method: String, val path: String, val headers: Map<String, String>, val body: String)

class Answer(val status: Int, val body: String = "")

class StubServer : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val answers = LinkedBlockingQueue<Answer>()
    private val requests = LinkedBlockingQueue<Received>()

    val url: String = "http://127.0.0.1:${socket.localPort}"

    val pending: Int get() = requests.size

    init {
        thread(isDaemon = true) {
            try {
                while (true) serve()
            } catch (_: SocketException) {
                return@thread
            }
        }
    }

    fun reply(status: Int, body: String = "") {
        answers.put(Answer(status, body))
    }

    fun received(): Received =
        requireNotNull(requests.poll(WAIT_SECONDS, TimeUnit.SECONDS)) { "No request reached the server." }

    override fun close() = socket.close()

    private fun serve() {
        socket.accept().use { connection ->
            val input = connection.getInputStream()
            val (method, path) = input.line().split(" ")
            val headers = generateSequence { input.line().ifEmpty { null } }.associate {
                it.substringBefore(':').lowercase() to it.substringAfter(':').trim()
            }
            val length = headers["content-length"]?.toInt() ?: 0
            val body = ByteArray(length)
            var read = 0
            while (read < length) read += input.read(body, read, length - read)
            requests.put(Received(method, path, headers, body.toString(Charsets.UTF_8)))
            val answer = answers.poll(WAIT_SECONDS, TimeUnit.SECONDS) ?: Answer(500)
            val bytes = answer.body.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 ${answer.status} Stub\r\nContent-Type: application/json\r\n" +
                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            connection.getOutputStream().apply {
                write(head.toByteArray(Charsets.US_ASCII))
                write(bytes)
                flush()
            }
        }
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
