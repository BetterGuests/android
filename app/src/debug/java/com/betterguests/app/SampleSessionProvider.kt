package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.Account
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.PhotoDecision
import com.betterguests.app.data.PhotoStatus
import com.betterguests.app.data.ReviewSummary
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.DiscountTier
import com.betterguests.app.data.DiscountTiers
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
import com.betterguests.app.data.ApiException
import com.betterguests.app.data.BookingReviews
import com.betterguests.app.data.CancellationOptions
import com.betterguests.app.data.GuestCashBack
import com.betterguests.app.data.PendingReview
import com.betterguests.app.data.TripNotification
import com.betterguests.app.data.parseBookingReviews
import com.betterguests.app.data.parseCancellationOptions
import com.betterguests.app.data.parseGuestCashBack
import com.betterguests.app.data.parseNotifications
import com.betterguests.app.data.parsePendingReviews
import com.betterguests.app.data.ChatMessage
import com.betterguests.app.data.OutgoingMessage
import com.betterguests.app.data.Reaction
import com.betterguests.app.data.Realtime
import com.betterguests.app.data.pendingMessage
import com.betterguests.app.data.toggledReactions
import java.time.Instant
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val SEND_DELAY_MS = 500L
private const val UPLOAD_DELAY_MS = 1_500L
private const val FLAKY_TASK = "take_out_trash"
private const val CELEBRATION_AFTER_MS = 12_000L
private const val PHONE_DIGITS = 10
private const val HELD_STATUS = 422
private const val HELD_NOTICE = "Keep contact details and payments on Better Guests. " +
    "Remove any phone number, email, link, social handle or payment app."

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
    private val cancelled = mutableMapOf<String, Long>()
    private val left = mutableSetOf<String>()
    private val arrived = mutableSetOf<String>()
    private val photos = mutableMapOf<String, Set<String>>()
    private var dropsNextFlakyUpload = true
    private val seenNews = mutableSetOf<String>()

    override suspend fun bookings(): List<Booking> = parseBookings(read("bookings.json")).map {
        if (it.id in cancelled) it.copy(status = BookingStatus.Cancelled) else it
    }

    override suspend fun checkIn(bookingId: String): TripStay {
        delay(SEND_DELAY_MS)
        arrived += bookingId
        return requireNotNull(tripStay(bookingId))
    }

    override suspend fun submitTaskPhoto(bookingId: String, taskKey: String, photo: ByteArray) {
        delay(UPLOAD_DELAY_MS)
        if (taskKey == FLAKY_TASK && dropsNextFlakyUpload) {
            dropsNextFlakyUpload = false
            throw ApiException(
                ApiException.UNREACHABLE,
                "The upload did not finish. Check your connection and try again.",
            )
        }
        photos[bookingId] = photos[bookingId].orEmpty() + taskKey
    }

    override suspend fun checkOut(bookingId: String): TripStay {
        delay(SEND_DELAY_MS)
        left += bookingId
        sample.notice(CELEBRATION_AFTER_MS)
        return requireNotNull(tripStay(bookingId))
    }

    override suspend fun cancelRequest(bookingId: String): Booking {
        delay(SEND_DELAY_MS)
        cancelled[bookingId] = 0
        return requireNotNull(booking(bookingId))
    }

    override suspend fun cancellationOptions(bookingId: String): CancellationOptions {
        val found = read("cancellations.json").optJSONObject(bookingId) ?: JSONObject()
        val refund = cancelled[bookingId] ?: return parseCancellationOptions(found)
        val ended = JSONObject()
            .put("cancelled_by", "guest")
            .put("refund_cents", refund)
            .put("refund_status", "pending")
        return parseCancellationOptions(JSONObject().put("role", "guest").put("cancellation", ended))
    }

    override suspend fun cancelStay(bookingId: String, refundCents: Long): CancellationOptions {
        delay(SEND_DELAY_MS)
        cancelled[bookingId] = refundCents
        return cancellationOptions(bookingId)
    }

    override suspend fun guestCashBack(bookingId: String): GuestCashBack? {
        val found = read("guest_cashback.json").optJSONObject(bookingId)?.let(::parseGuestCashBack) ?: return null
        val sent = photos[bookingId] ?: return found
        val marked = sent.fold(found) { current, key -> current.marking(key, PhotoStatus.Checking) }
        return marked.copy(expectedCents = marked.bundles.sumOf { it.onTrackCents })
    }

    override suspend fun pendingReviews(): List<PendingReview> = parsePendingReviews(read("reviews_pending.json"))

    override suspend fun bookingReviews(bookingId: String): BookingReviews =
        parseBookingReviews(read("booking_reviews.json").optJSONObject(bookingId) ?: JSONObject())

    override suspend fun notifications(): List<TripNotification> {
        if (left.isEmpty()) return emptyList()
        return parseNotifications(read("notifications.json")).map { it.copy(read = it.id in seenNews) }
    }

    override suspend fun markNotificationRead(notificationId: String) {
        seenNews += notificationId
    }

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

    private var tiers = DiscountTiers(
        listOf(
            DiscountTier("new", "New guests", 0),
            DiscountTier("good", "Good guests", 5),
            DiscountTier("great", "Great guests", 10),
            DiscountTier("top", "Top guests", 15),
        ),
    )

    override suspend fun discountTiers(): DiscountTiers = tiers

    override suspend fun saveDiscountTiers(tiers: DiscountTiers): DiscountTiers {
        delay(SEND_DELAY_MS)
        this.tiers = tiers
        return tiers
    }

    override suspend fun hostCashBack(bookingId: String): HostCashBack? =
        read("host_cashback.json").optJSONObject(bookingId)?.let(::parseHostCashBack)?.let { trip ->
            reviewed.entries.fold(trip) { current, (id, decision) -> current.marking(id, decision) }
        }

    override suspend fun tripStay(bookingId: String): TripStay? =
        read("trip_stays.json").optJSONObject(bookingId)?.let(::parseTripStay)?.let {
            when (bookingId) {
                in left -> it.copy(phase = "checked_out", canCheckIn = false)
                in arrived -> it.copy(phase = "checked_in", canCheckIn = false)
                else -> it
            }
        }

    private val removed = mutableSetOf<String>()

    private val pins = mutableMapOf<String, Boolean>()
    private val seen = mutableSetOf<String>()
    private val sent = mutableMapOf<String, List<ChatMessage>>()
    private val reacted = mutableMapOf<String, List<Reaction>>()
    private val sample = FixtureRealtime()

    override val realtime: Realtime = sample

    override val wishlists = FixtureWishlists()

    override suspend fun conversations(): List<Conversation> =
        parseConversations(read("conversations.json")).filter { it.id !in removed }.map {
            it.copy(
                pinned = pins[it.id] ?: it.pinned,
                unreadCount = if (it.id in seen) 0 else it.unreadCount,
            )
        }

    override suspend fun pinConversation(conversationId: String, pinned: Boolean) {
        pins[conversationId] = pinned
    }

    override suspend fun markRead(conversationId: String) {
        seen += conversationId
    }

    override suspend fun openConversation(bookingId: String?, listingId: String?): Conversation {
        val all = conversations()
        return all.firstOrNull { it.stay?.bookingId == bookingId || it.listingId == listingId } ?: all.first()
    }

    override suspend fun sendMessage(conversationId: String, outgoing: OutgoingMessage): ChatMessage {
        delay(SEND_DELAY_MS)
        if (outgoing.body.contains("offline", ignoreCase = true)) {
            throw ApiException(ApiException.UNREACHABLE, "Sample offline failure")
        }
        if (outgoing.body.count(Char::isDigit) >= PHONE_DIGITS) {
            throw ApiException(HELD_STATUS, HELD_NOTICE)
        }
        val role = conversation(conversationId)?.role ?: "guest"
        val quoted = messages(conversationId).messages.firstOrNull { it.id == outgoing.replyToId }
        val message = pendingMessage(outgoing, role, quoted, Instant.now()).copy(delivery = null)
        sent[conversationId] = sent[conversationId].orEmpty() + message
        sample.answer(conversationId, if (role == "host") "guest" else "host", outgoing.body)
        return message
    }

    override suspend fun toggleReaction(conversationId: String, messageId: String, emoji: String): List<Reaction> {
        val role = conversation(conversationId)?.role ?: "guest"
        val current = messages(conversationId).messages.first { it.id == messageId }.reactions
        return toggledReactions(current, emoji, role).also { reacted[messageId] = it }
    }

    override suspend fun deleteConversation(conversationId: String) {
        removed += conversationId
    }

    override suspend fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }

    private val deleted = mutableSetOf<String>()

    override suspend fun messages(conversationId: String, before: String?): MessagePage {
        val source = read(if (before == null) "messages.json" else "earlier_messages.json")
        val page = parseMessagePage(source.optJSONObject(conversationId) ?: JSONObject())
        val added = if (before == null) sent[conversationId].orEmpty() else emptyList()
        val all = page.copy(
            messages = (page.messages + added).map { it.copy(reactions = reacted[it.id] ?: it.reactions) },
        )
        return deleted.fold(all) { remaining, id -> remaining.without(id) }
    }

    override suspend fun deleteMessage(conversationId: String, messageId: String) {
        deleted += messageId
    }

    override suspend fun reviewsAboutMe(): ReviewList = parseReviewList(read("reviews_about_me.json"))

    private suspend fun read(name: String): JSONObject = withContext(Dispatchers.IO) {
        JSONObject(context.assets.open("fixtures/$name").bufferedReader().use { it.readText() })
    }
}
