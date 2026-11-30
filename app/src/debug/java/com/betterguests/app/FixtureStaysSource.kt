package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.Review
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.parseBookedDates
import com.betterguests.app.data.parseReviews
import com.betterguests.app.data.parseStays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class FixtureStaysSource(private val context: Context) : StaysSource {
    override suspend fun stays(): List<Stay> = parseStays(read("listings.json"))

    override suspend fun stay(id: String): Stay? = stays().firstOrNull { it.id == id }

    override suspend fun reviews(id: String): List<Review> =
        if (id == "fixture-1") parseReviews(read("reviews.json")) else emptyList()

    override suspend fun bookedDates(id: String): List<BookedRange> = parseBookedDates(read("booked.json"))

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
