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

private const val DISCOUNT_TIERS_PATH = "/api/v1/hosting/discount-tiers"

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
    val realtime: Realtime get() = SilentRealtime

    val wishlists: WishlistGateway get() = NoWishlists

    suspend fun bookings(): List<Booking>

    suspend fun booking(id: String): Booking?

    suspend fun tripStay(bookingId: String): TripStay?

    suspend fun checkIn(bookingId: String): TripStay

    suspend fun checkOut(bookingId: String): TripStay

    suspend fun cancelRequest(bookingId: String): Booking

    suspend fun cancellationOptions(bookingId: String): CancellationOptions

    suspend fun cancelStay(bookingId: String, refundCents: Long): CancellationOptions

    suspend fun guestCashBack(bookingId: String): GuestCashBack?

    suspend fun submitTaskPhoto(bookingId: String, taskKey: String, photo: ByteArray)

    suspend fun pendingReviews(): List<PendingReview>

    suspend fun bookingReviews(bookingId: String): BookingReviews

    suspend fun notifications(): List<TripNotification>

    suspend fun markNotificationRead(notificationId: String)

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

    suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote? = null

    suspend fun discountTiers(): DiscountTiers

    suspend fun saveDiscountTiers(tiers: DiscountTiers): DiscountTiers
}

class HttpMemberSource(
    private val api: ApiClient,
    override val realtime: Realtime = SilentRealtime,
) : MemberSource {
    override val wishlists: WishlistGateway = HttpWishlistGateway(api)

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

    override suspend fun cancelStay(bookingId: String, refundCents: Long): CancellationOptions {
        val body = JSONObject().put("refund_cents", refundCents)
        return parseCancellationOptions(api.post("${guestBooking(bookingId)}/cancellation", body))
    }

    override suspend fun guestCashBack(bookingId: String): GuestCashBack? =
        orMissing { parseGuestCashBack(api.get("${guestBooking(bookingId)}/cashback")) }

    override suspend fun submitTaskPhoto(bookingId: String, taskKey: String, photo: ByteArray) {
        val task = "${guestBooking(bookingId)}/cashback/tasks/${encodeSegment(taskKey)}"
        val request = JSONObject().put("content_type", PHOTO_CONTENT_TYPE).put("size_bytes", photo.size)
        val ticket = api.post("$task/photo-upload", request)
        api.putFile(ticket.text("upload_url"), PHOTO_CONTENT_TYPE, photo)
        api.post("$task/photo", JSONObject().put("photo_key", ticket.text("photo_key")))
    }

    override suspend fun pendingReviews(): List<PendingReview> =
        parsePendingReviews(api.get("/api/v1/reviews/pending"))

    override suspend fun bookingReviews(bookingId: String): BookingReviews =
        parseBookingReviews(api.get("${guestBooking(bookingId)}/reviews"))

    override suspend fun notifications(): List<TripNotification> =
        parseNotifications(api.get("/api/v1/notifications"))

    override suspend fun markNotificationRead(notificationId: String) {
        api.post("/api/v1/notifications/${encodeSegment(notificationId)}/read")
    }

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

    override suspend fun quote(id: String, startsOn: LocalDate, endsOn: LocalDate): Quote = parseQuote(
        api.get("/api/v1/listings/${encodeSegment(id)}/quote?starts_on=$startsOn&ends_on=$endsOn"),
    )

    override suspend fun discountTiers(): DiscountTiers = parseDiscountTiers(api.get(DISCOUNT_TIERS_PATH))

    override suspend fun saveDiscountTiers(tiers: DiscountTiers): DiscountTiers =
        parseDiscountTiers(api.put(DISCOUNT_TIERS_PATH, tiers.body()))

    private fun hostBooking(id: String): String = "/api/v1/hosting/bookings/${encodeSegment(id)}"

    private suspend fun <T> orMissing(request: suspend () -> T): T? = try {
        request()
    } catch (failure: ApiException) {
        if (failure.status != HttpURLConnection.HTTP_NOT_FOUND) throw failure
        null
    }
}
