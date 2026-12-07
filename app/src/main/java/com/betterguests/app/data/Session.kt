package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.LocalDate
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

    suspend fun refreshVerification() = Unit

    suspend fun saveProfile(edit: ProfileEdit): Unit = throw IOException("Profile changes aren't available.")
}

object SignedOutSessionProvider : SessionProvider {
    override val session: StateFlow<Session> = MutableStateFlow(Session.SignedOut)

    override fun signIn(): String = "Sign in isn't in the app yet."

    override fun signOut() = Unit
}

interface MemberSource {
    val realtime: Realtime get() = SilentRealtime

    val identity: IdentityGateway? get() = null

    val wishlists: WishlistGateway get() = NoWishlists

    suspend fun listingDiscounts(): Map<String, Int> = emptyMap()

    suspend fun bookings(): List<Booking>

    suspend fun booking(id: String): Booking?

    suspend fun tripStay(bookingId: String): TripStay?

    suspend fun checkIn(bookingId: String): TripStay

    suspend fun checkOut(bookingId: String): TripStay

    suspend fun cancelRequest(bookingId: String): Booking

    suspend fun cancellationOptions(bookingId: String): CancellationOptions

    suspend fun cancelStay(bookingId: String): CancellationOptions

    suspend fun requestBooking(listingId: String, startsOn: LocalDate, endsOn: LocalDate, totalCents: Long?): Booking

    suspend fun pendingReviews(): List<PendingReview>

    suspend fun bookingReviews(bookingId: String): BookingReviews

    suspend fun conversations(): List<Conversation>

    suspend fun conversation(id: String): Conversation?

    suspend fun messages(conversationId: String, before: String? = null): MessagePage

    suspend fun sendMessage(conversationId: String, outgoing: OutgoingMessage): ChatMessage

    suspend fun toggleReaction(conversationId: String, messageId: String, emoji: String): List<Reaction>

    suspend fun pinConversation(conversationId: String, pinned: Boolean)

    suspend fun markRead(conversationId: String)

    suspend fun openConversation(bookingId: String? = null, listingId: String? = null): Conversation

    suspend fun deleteMessage(conversationId: String, messageId: String)

    suspend fun deleteConversation(conversationId: String)

    suspend fun reviewsAboutMe(): ReviewList

    suspend fun sendFeedback(request: FeedbackRequest) {}

    suspend fun fileReport(request: ReportRequest) {}

    suspend fun reportProblem(bookingId: String, details: String) {}

    suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote? = null
}

class HttpMemberSource(
    private val api: ApiClient,
    override val realtime: Realtime = SilentRealtime,
) : MemberSource {
    override val wishlists: WishlistGateway = HttpWishlistGateway(api)

    override val identity: IdentityGateway = HttpIdentityGateway(api)

    override suspend fun listingDiscounts(): Map<String, Int> =
        parseListingDiscounts(api.get("/api/v1/guest/listing-discounts"))

    override suspend fun bookings(): List<Booking> = parseBookings(api.get("/api/v1/bookings"))

    override suspend fun booking(id: String): Booking? =
        orMissing { parseBooking(api.get("/api/v1/bookings/${encodeSegment(id)}")) }

    override suspend fun tripStay(bookingId: String): TripStay? =
        orMissing { parseTripStay(api.get("/api/v1/bookings/${encodeSegment(bookingId)}/stay")) }

    override suspend fun checkIn(bookingId: String): TripStay =
        parseTripStay(api.post("${guestBooking(bookingId)}/check-in"))

    override suspend fun checkOut(bookingId: String): TripStay =
        parseTripStay(api.post("${guestBooking(bookingId)}/check-out"))

    override suspend fun cancelRequest(bookingId: String): Booking =
        parseBooking(api.post("${guestBooking(bookingId)}/cancel"))

    override suspend fun cancellationOptions(bookingId: String): CancellationOptions =
        parseCancellationOptions(api.get("${guestBooking(bookingId)}/cancellation"))

    override suspend fun cancelStay(bookingId: String): CancellationOptions =
        parseCancellationOptions(api.post("${guestBooking(bookingId)}/cancellation"))

    override suspend fun requestBooking(
        listingId: String,
        startsOn: LocalDate,
        endsOn: LocalDate,
        totalCents: Long?,
    ): Booking {
        val body = JSONObject()
            .put("listing_id", listingId)
            .put("starts_on", startsOn.toString())
            .put("ends_on", endsOn.toString())
            .putOpt("expected_total_cents", totalCents)
        return parseBooking(api.post("/api/v1/bookings", body))
    }

    override suspend fun pendingReviews(): List<PendingReview> =
        parsePendingReviews(api.get("/api/v1/reviews/pending"))

    override suspend fun bookingReviews(bookingId: String): BookingReviews =
        parseBookingReviews(api.get("${guestBooking(bookingId)}/reviews"))

    private fun guestBooking(id: String): String = "/api/v1/bookings/${encodeSegment(id)}"

    override suspend fun conversations(): List<Conversation> = parseConversations(api.get("/api/v1/conversations"))

    override suspend fun conversation(id: String): Conversation? =
        orMissing { parseConversation(api.get(conversationPath(id))) }

    override suspend fun messages(conversationId: String, before: String?): MessagePage {
        val query = before?.let { "?before=${encodeSegment(it)}" }.orEmpty()
        return parseMessagePage(api.get("${conversationPath(conversationId)}/messages$query"))
    }

    override suspend fun sendMessage(conversationId: String, outgoing: OutgoingMessage): ChatMessage {
        val body = JSONObject().put("id", outgoing.id).put("body", outgoing.body)
            .putOpt("reply_to_id", outgoing.replyToId)
        return parseMessage(api.post("${conversationPath(conversationId)}/messages", body))
    }

    override suspend fun toggleReaction(conversationId: String, messageId: String, emoji: String): List<Reaction> {
        val path = "${messagePath(conversationId, messageId)}/reactions"
        return parseReactions(api.post(path, JSONObject().put("emoji", emoji)).optJSONArray("reactions"))
    }

    override suspend fun pinConversation(conversationId: String, pinned: Boolean) {
        api.put("${conversationPath(conversationId)}/pin", JSONObject().put("pinned", pinned))
    }

    override suspend fun sendFeedback(request: FeedbackRequest) {
        api.post("/api/v1/feedback", request.toJson())
    }

    override suspend fun fileReport(request: ReportRequest) {
        api.post("/api/v1/reports", request.toJson())
    }

    override suspend fun reportProblem(bookingId: String, details: String) {
        api.post("${guestBooking(bookingId)}/report", JSONObject().put("details", details.trim().take(REPORT_DETAILS_MAX)))
    }

    override suspend fun markRead(conversationId: String) {
        api.post("${conversationPath(conversationId)}/read")
    }

    override suspend fun openConversation(bookingId: String?, listingId: String?): Conversation {
        val target = JSONObject().putOpt("booking_id", bookingId).putOpt("listing_id", listingId)
        return parseConversation(api.post("/api/v1/conversations", target))
    }

    override suspend fun deleteMessage(conversationId: String, messageId: String) =
        api.delete(messagePath(conversationId, messageId))

    override suspend fun deleteConversation(conversationId: String) =
        api.delete(conversationPath(conversationId))

    private fun conversationPath(id: String): String = "/api/v1/conversations/${encodeSegment(id)}"

    private fun messagePath(conversationId: String, messageId: String): String =
        "${conversationPath(conversationId)}/messages/${encodeSegment(messageId)}"

    override suspend fun reviewsAboutMe(): ReviewList = parseReviewList(api.get("/api/v1/reviews/about-me"))

    override suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote = parseQuote(
        api.get("/api/v1/listings/${encodeSegment(id)}/quote?starts_on=$startsOn&ends_on=$endsOn"),
    )

    private suspend fun <T> orMissing(request: suspend () -> T): T? = try {
        request()
    } catch (failure: ApiException) {
        if (failure.status != HttpURLConnection.HTTP_NOT_FOUND) throw failure
        null
    }
}
