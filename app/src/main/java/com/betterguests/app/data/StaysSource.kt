package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.LocalDate

interface StaysSource {
    suspend fun stays(): List<Stay>

    suspend fun stay(id: String): Stay?

    suspend fun reviews(id: String): List<Review>

    suspend fun bookedDates(id: String): List<BookedRange>

    suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote
}

class HttpStaysSource(private val api: ApiClient) : StaysSource {
    override suspend fun stays(): List<Stay> = parseStays(api.get("/api/v1/listings"))

    override suspend fun stay(id: String): Stay? = try {
        parseStay(api.get("/api/v1/listings/${encodeSegment(id)}"))
    } catch (failure: ApiException) {
        if (failure.status == HttpURLConnection.HTTP_NOT_FOUND || failure.status == HttpURLConnection.HTTP_BAD_REQUEST) {
            null
        } else {
            throw failure
        }
    }

    override suspend fun reviews(id: String): List<Review> =
        parseReviews(api.get("/api/v1/listings/${encodeSegment(id)}/reviews"))

    override suspend fun bookedDates(id: String): List<BookedRange> =
        parseBookedDates(api.get("/api/v1/listings/${encodeSegment(id)}/booked-dates"))

    override suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote = parseQuote(
        api.get("/api/v1/listings/${encodeSegment(id)}/quote?starts_on=$startsOn&ends_on=$endsOn"),
    )
}
