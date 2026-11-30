package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

class ApiException(val status: Int, message: String) : IOException(message)

private const val TIMEOUT_MS = 15_000

fun encodeSegment(segment: String): String = URLEncoder.encode(segment, "UTF-8").replace("+", "%20")

class ApiClient(baseUrl: String, private val token: (suspend () -> String?)? = null) {
    private val base = baseUrl.trimEnd('/')

    suspend fun get(path: String): JSONObject = withContext(Dispatchers.IO) {
        if (base.isEmpty()) throw ApiException(0, "No server address is set.")
        val bearer = token?.invoke()
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            val status = connection.responseCode
            if (status !in 200..299) throw ApiException(status, "Request failed")
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } catch (failure: JSONException) {
            throw IOException("The server sent an unreadable response.", failure)
        } finally {
            connection.disconnect()
        }
    }
}
