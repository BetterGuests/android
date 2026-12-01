package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

data class Account(
    val id: String,
    val name: String,
    val photoUrl: String?,
    val createdAt: String,
    val verified: Boolean,
    val bio: String,
    val work: String,
    val lives: String,
    val firstName: String,
    val lastName: String,
)

const val BIO_MAX = 240
const val DETAIL_MAX = 80

data class ProfileEdit(
    val firstName: String,
    val lastName: String,
    val bio: String,
    val work: String,
    val lives: String,
) {
    fun cleaned(): ProfileEdit = ProfileEdit(
        firstName.trim(),
        lastName.trim(),
        bio.trim().take(BIO_MAX),
        work.trim().take(DETAIL_MAX),
        lives.trim().take(DETAIL_MAX),
    )
}

sealed interface Session {
    data object SignedOut : Session

    data class SignedIn(val account: Account, val member: MemberSource, val isSample: Boolean = false) : Session
}

interface SessionProvider {
    val session: StateFlow<Session>

    val auth: AuthGateway? get() = null

    fun signIn(): String?

    fun signOut()

    suspend fun saveProfile(edit: ProfileEdit): Unit = throw IOException("Profile changes aren't available.")
}

object SignedOutSessionProvider : SessionProvider {
    override val session: StateFlow<Session> = MutableStateFlow(Session.SignedOut)

    override fun signIn(): String = "Sign in isn't in the app yet."

    override fun signOut() = Unit
}

interface MemberSource {
    suspend fun bookings(): List<Booking>

    suspend fun booking(id: String): Booking?

    suspend fun tripStay(bookingId: String): TripStay?

    suspend fun conversations(): List<Conversation>

    suspend fun conversation(id: String): Conversation?

    suspend fun messages(conversationId: String): MessagePage

    suspend fun deleteMessage(conversationId: String, messageId: String)

    suspend fun deleteConversation(conversationId: String)

    suspend fun hostListings(): List<HostListing>

    suspend fun hostBookings(): List<Booking>

    suspend fun hostCashBack(bookingId: String): HostCashBack?

    suspend fun hostRequests(): List<Booking>

    suspend fun approveBooking(bookingId: String): Booking

    suspend fun declineBooking(bookingId: String, reason: String): Booking

    suspend fun guestReviews(bookingId: String): ReviewList

    suspend fun guestReviewSummary(bookingId: String): ReviewSummary

    suspend fun reviewPhoto(submissionId: String, decision: PhotoDecision, note: String)

    suspend fun reviewsAboutMe(): ReviewList
}

class HttpMemberSource(private val api: ApiClient) : MemberSource {
    override suspend fun bookings(): List<Booking> = parseBookings(api.get("/api/v1/bookings"))

    override suspend fun booking(id: String): Booking? =
        orMissing { parseBooking(api.get("/api/v1/bookings/${encodeSegment(id)}")) }

    override suspend fun tripStay(bookingId: String): TripStay? =
        orMissing { parseTripStay(api.get("/api/v1/bookings/${encodeSegment(bookingId)}/stay")) }

    override suspend fun conversations(): List<Conversation> = parseConversations(api.get("/api/v1/conversations"))

    override suspend fun conversation(id: String): Conversation? =
        orMissing { parseConversation(api.get("/api/v1/conversations/${encodeSegment(id)}")) }

    override suspend fun messages(conversationId: String): MessagePage =
        parseMessagePage(api.get("/api/v1/conversations/${encodeSegment(conversationId)}/messages"))

    override suspend fun deleteMessage(conversationId: String, messageId: String) =
        api.delete("/api/v1/conversations/${encodeSegment(conversationId)}/messages/${encodeSegment(messageId)}")

    override suspend fun deleteConversation(conversationId: String) =
        api.delete("/api/v1/conversations/${encodeSegment(conversationId)}")

    override suspend fun hostListings(): List<HostListing> =
        parseHostListings(api.get("/api/v1/hosting/listings"))

    override suspend fun hostBookings(): List<Booking> = parseBookings(api.get("/api/v1/hosting/bookings"))

    override suspend fun hostCashBack(bookingId: String): HostCashBack? = orMissing {
        parseHostCashBack(api.get("/api/v1/hosting/bookings/${encodeSegment(bookingId)}/cashback"))
    }

    override suspend fun reviewsAboutMe(): ReviewList = parseReviewList(api.get("/api/v1/reviews/about-me"))

    override suspend fun hostRequests(): List<Booking> =
        parseBookings(api.get("/api/v1/hosting/booking-requests"))

    override suspend fun approveBooking(bookingId: String): Booking =
        parseBooking(api.post("${hostBooking(bookingId)}/approve"))

    override suspend fun declineBooking(bookingId: String, reason: String): Booking =
        parseBooking(api.post("${hostBooking(bookingId)}/decline", JSONObject().put("reason", reason.trim())))

    override suspend fun guestReviews(bookingId: String): ReviewList =
        parseReviewList(api.get("${hostBooking(bookingId)}/guest-reviews"))

    override suspend fun guestReviewSummary(bookingId: String): ReviewSummary =
        parseReviewSummary(api.get("${hostBooking(bookingId)}/guest-reviews/summary"))

    override suspend fun reviewPhoto(submissionId: String, decision: PhotoDecision, note: String) {
        api.post(
            "/api/v1/cashback/submissions/${encodeSegment(submissionId)}/review",
            JSONObject().put("decision", decision.key).put("note", note.trim()),
        )
    }

    private fun hostBooking(id: String): String = "/api/v1/hosting/bookings/${encodeSegment(id)}"

    private suspend fun <T> orMissing(request: suspend () -> T): T? = try {
        request()
    } catch (failure: ApiException) {
        if (failure.status != HttpURLConnection.HTTP_NOT_FOUND) throw failure
        null
    }
}
