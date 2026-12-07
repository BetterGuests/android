package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

class ApiException(
    val status: Int,
    message: String,
    val code: String = "",
    val body: JSONObject = JSONObject(),
    cause: Throwable? = null,
) : IOException(message, cause) {
    companion object {
        const val UNREACHABLE = 0
    }
}

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 15_000
private const val WRITE_TIMEOUT_MS = 40_000
private const val NO_SERVER = "No server address is set."
private const val UNREACHABLE_SERVER = "We could not reach the server."
private const val UNREADABLE_RESPONSE = "The server sent an unreadable response."
private const val UPLOAD_UNFINISHED = "The upload did not finish. Check your connection and try again."
private const val UPLOAD_REFUSED = "The upload was refused."

fun encodeSegment(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

private enum class Method(val isWrite: Boolean) {
    GET(false),
    POST(true),
    PUT(true),
    PATCH(true),
    DELETE(true),
}

private class HttpReply(val status: Int, val text: String)

private class Payload(val contentType: String?, val bytes: ByteArray)

private fun payload(body: JSONObject?): Payload =
    if (body == null) Payload(null, ByteArray(0)) else Payload("application/json", body.toString().toByteArray(Charsets.UTF_8))

class ApiClient(baseUrl: String, private val token: (suspend () -> String?)? = null) {
    private val base = baseUrl.trimEnd('/')

    suspend fun get(path: String): JSONObject {
        val reply = send(Method.GET, path)
        return readJson(reply.text)
    }

    suspend fun post(path: String, body: JSONObject? = null): JSONObject = write(Method.POST, path, body)

    suspend fun put(path: String, body: JSONObject? = null): JSONObject = write(Method.PUT, path, body)

    suspend fun patch(path: String, body: JSONObject? = null): JSONObject = write(Method.PATCH, path, body)

    suspend fun postBytes(path: String, contentType: String, bytes: ByteArray): JSONObject {
        val reply = send(Method.POST, path, Payload(contentType, bytes))
        return if (reply.text.isBlank()) JSONObject() else readJson(reply.text)
    }

    suspend fun delete(path: String) {
        send(Method.DELETE, path)
    }

    suspend fun putFile(url: String, contentType: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
        val status = try {
            transfer(url, contentType, bytes)
        } catch (failure: IOException) {
            throw ApiException(ApiException.UNREACHABLE, UPLOAD_UNFINISHED, cause = failure)
        }
        if (status !in 200..299) throw ApiException(status, UPLOAD_REFUSED)
    }

    private fun transfer(url: String, contentType: String, bytes: ByteArray): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = Method.PUT.name
            connection.instanceFollowRedirects = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = WRITE_TIMEOUT_MS
            connection.setRequestProperty("Content-Type", contentType)
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun write(method: Method, path: String, body: JSONObject?): JSONObject {
        val reply = send(method, path, payload(body))
        return if (reply.text.isBlank()) JSONObject() else readJson(reply.text)
    }

    private suspend fun send(method: Method, path: String, body: Payload = payload(null)): HttpReply =
        withContext(Dispatchers.IO) {
            if (base.isEmpty()) throw ApiException(ApiException.UNREACHABLE, NO_SERVER)
            val bearer = token?.invoke()
            val reply = try {
                exchange(method, path, body, bearer)
            } catch (failure: IOException) {
                throw ApiException(ApiException.UNREACHABLE, UNREACHABLE_SERVER, cause = failure)
            }
            if (reply.status !in 200..299) throw refusal(reply)
            reply
        }

    private fun exchange(method: Method, path: String, body: Payload, bearer: String?): HttpReply {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method.name
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = if (method.isWrite) WRITE_TIMEOUT_MS else READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (method == Method.POST || method == Method.PUT || method == Method.PATCH) connection.upload(body)
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            return HttpReply(status, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }

    private fun HttpURLConnection.upload(body: Payload) {
        body.contentType?.let { setRequestProperty("Content-Type", it) }
        doOutput = true
        setFixedLengthStreamingMode(body.bytes.size)
        outputStream.use { it.write(body.bytes) }
    }

    private fun refusal(reply: HttpReply): ApiException {
        val body = runCatching { JSONObject(reply.text) }.getOrElse { JSONObject() }
        return ApiException(reply.status, body.text("error"), body.text("code"), body)
    }

    private fun readJson(text: String): JSONObject = try {
        JSONObject(text)
    } catch (failure: JSONException) {
        throw IOException(UNREADABLE_RESPONSE, failure)
    }
}
