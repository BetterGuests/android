package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.Account
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.PhotoDecision
import com.betterguests.app.data.ReviewSummary
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.HostCashBack
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.parseHostCashBack
import com.betterguests.app.data.parseHostListings
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.ProfileEdit
import com.betterguests.app.data.ReviewList
import com.betterguests.app.data.parseReviewList
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.parseBookings
import com.betterguests.app.data.parseConversations
import com.betterguests.app.data.parseMessagePage
import com.betterguests.app.data.parseTripStay
import com.betterguests.app.data.without
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class SampleSessionProvider(context: Context) : SessionProvider {
    private var account = Account(
        id = "sample-account",
        name = "Maya Sample",
        photoUrl = null,
        createdAt = "2025-03-14T12:00:00Z",
        verified = true,
        bio = "Sample account. Early riser who leaves places tidy.",
        work = "Product designer",
        lives = "Phoenix, Arizona",
        firstName = "Maya",
        lastName = "Sample",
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

    override suspend fun saveProfile(edit: ProfileEdit) {
        val clean = edit.cleaned()
        account = account.copy(
            name = "${clean.firstName} ${clean.lastName}",
            firstName = clean.firstName,
            lastName = clean.lastName,
            bio = clean.bio,
            work = clean.work,
            lives = clean.lives,
        )
        session.value = Session.SignedIn(account, member, isSample = true)
    }
}

private class FixtureMemberSource(private val context: Context) : MemberSource {
    override suspend fun bookings(): List<Booking> = parseBookings(read("bookings.json"))

    override suspend fun booking(id: String): Booking? = bookings().firstOrNull { it.id == id }

    override suspend fun hostListings(): List<HostListing> = parseHostListings(read("host_listings.json"))

    override suspend fun hostBookings(): List<Booking> =
        parseBookings(read("host_bookings.json")).map { answered[it.id] ?: it }

    private val answered = mutableMapOf<String, Booking>()
    private val reviewed = mutableMapOf<String, PhotoDecision>()

    override suspend fun hostRequests(): List<Booking> =
        hostBookings().filter { it.status == BookingStatus.Requested }

    override suspend fun approveBooking(bookingId: String): Booking = answer(bookingId, BookingStatus.Pending)

    override suspend fun declineBooking(bookingId: String, reason: String): Booking =
        answer(bookingId, BookingStatus.Declined)

    override suspend fun guestReviews(bookingId: String): ReviewList = ReviewList(0, emptyList())

    override suspend fun guestReviewSummary(bookingId: String): ReviewSummary = ReviewSummary("", 0, "")

    override suspend fun reviewPhoto(submissionId: String, decision: PhotoDecision, note: String) {
        reviewed[submissionId] = decision
    }

    private suspend fun answer(bookingId: String, status: BookingStatus): Booking {
        val updated = hostRequests().first { it.id == bookingId }.copy(status = status)
        answered[bookingId] = updated
        return updated
    }

    override suspend fun hostCashBack(bookingId: String): HostCashBack? =
        read("host_cashback.json").optJSONObject(bookingId)?.let(::parseHostCashBack)?.let { trip ->
            reviewed.entries.fold(trip) { current, (id, decision) -> current.marking(id, decision) }
        }

    override suspend fun tripStay(bookingId: String): TripStay? =
        read("trip_stays.json").optJSONObject(bookingId)?.let(::parseTripStay)

    private val removed = mutableSetOf<String>()

    override suspend fun conversations(): List<Conversation> =
        parseConversations(read("conversations.json")).filter { it.id !in removed }

    override suspend fun deleteConversation(conversationId: String) {
        removed += conversationId
    }

    override suspend fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }

    private val deleted = mutableSetOf<String>()

    override suspend fun messages(conversationId: String): MessagePage {
        val page = parseMessagePage(read("messages.json").optJSONObject(conversationId) ?: JSONObject())
        return deleted.fold(page) { remaining, id -> remaining.without(id) }
    }

    override suspend fun deleteMessage(conversationId: String, messageId: String) {
        deleted += messageId
    }

    override suspend fun reviewsAboutMe(): ReviewList = parseReviewList(read("reviews_about_me.json"))

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
