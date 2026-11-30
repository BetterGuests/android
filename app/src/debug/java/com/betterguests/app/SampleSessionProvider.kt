package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.Account
import com.betterguests.app.data.Booking
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.HostCashBack
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.parseHostCashBack
import com.betterguests.app.data.parseHostListings
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.parseBookings
import com.betterguests.app.data.parseConversations
import com.betterguests.app.data.parseMessagePage
import com.betterguests.app.data.parseTripStay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class SampleSessionProvider(context: Context) : SessionProvider {
    private val account = Account(
        id = "sample-account",
        name = "Maya Sample",
        photoUrl = null,
        createdAt = "2025-03-14T12:00:00Z",
        verified = true,
        bio = "Sample account. Early riser who leaves places tidy.",
        work = "Product designer",
        lives = "Phoenix, Arizona",
    )
    private val member = FixtureMemberSource(context)

    override val session = MutableStateFlow<Session>(Session.SignedOut)

    override fun signIn(): String {
        session.value = Session.SignedIn(account, member, isSample = true)
        return "Signed in to a sample account."
    }

    override fun signOut() {
        session.value = Session.SignedOut
    }
}

private class FixtureMemberSource(private val context: Context) : MemberSource {
    override suspend fun bookings(): List<Booking> = parseBookings(read("bookings.json"))

    override suspend fun booking(id: String): Booking? = bookings().firstOrNull { it.id == id }

    override suspend fun hostListings(): List<HostListing> = parseHostListings(read("host_listings.json"))

    override suspend fun hostBookings(): List<Booking> = parseBookings(read("host_bookings.json"))

    override suspend fun hostCashBack(bookingId: String): HostCashBack? =
        read("host_cashback.json").optJSONObject(bookingId)?.let(::parseHostCashBack)

    override suspend fun tripStay(bookingId: String): TripStay? =
        read("trip_stays.json").optJSONObject(bookingId)?.let(::parseTripStay)

    override suspend fun conversations(): List<Conversation> = parseConversations(read("conversations.json"))

    override suspend fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }

    override suspend fun messages(conversationId: String): MessagePage =
        parseMessagePage(read("messages.json").optJSONObject(conversationId) ?: JSONObject())

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
