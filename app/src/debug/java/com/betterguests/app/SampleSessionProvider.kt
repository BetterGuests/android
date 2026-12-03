package com.betterguests.app

import android.content.Context
import com.betterguests.app.data.Account
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.ReviewSummary
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.DiscountTier
import com.betterguests.app.data.DiscountTiers
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.parseHostListings
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.ProfileEdit
import com.betterguests.app.data.ReviewList
import com.betterguests.app.data.parseReviewList
import com.betterguests.app.data.Session
import com.betterguests.app.data.SessionProvider
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.parseBooking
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
import com.betterguests.app.data.PendingReview
import com.betterguests.app.data.parseBookingReviews
import com.betterguests.app.data.parseCancellationOptions
import com.betterguests.app.data.parsePendingReviews
import com.betterguests.app.data.ChatMessage
import com.betterguests.app.data.OutgoingMessage
import com.betterguests.app.data.Reaction
import com.betterguests.app.data.Realtime
import com.betterguests.app.data.pendingMessage
import com.betterguests.app.data.toggledReactions
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import org.json.JSONObject

private const val SEND_DELAY_MS = 500L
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
    private val cancelled = mutableSetOf<String>()
    private val left = mutableSetOf<String>()
    private val arrived = mutableSetOf<String>()

    private val requested = mutableListOf<Booking>()

    override suspend fun bookings(): List<Booking> = (parseBookings(read("bookings.json")) + requested).map {
        if (it.id in cancelled) it.copy(status = BookingStatus.Cancelled) else it
    }

    override suspend fun requestBooking(
        listingId: String,
        startsOn: LocalDate,
        endsOn: LocalDate,
        totalCents: Long?,
    ): Booking {
        delay(SEND_DELAY_MS)
        val nights = ChronoUnit.DAYS.between(startsOn, endsOn).toInt()
        val total = totalCents ?: 0L
        val booking = parseBooking(
            JSONObject()
                .put("id", "sample-request-${requested.size + 1}")
                .put("listing_id", listingId)
                .put("status", "requested")
                .put("role", "guest")
                .put("starts_on", startsOn.toString())
                .put("ends_on", endsOn.toString())
                .put("nights", nights)
                .put("nightly_price_cents", if (nights > 0) total / nights else 0L)
                .put("stay_cents", total)
                .put("total_cents", total)
                .put("listing_title", "Sample stay")
                .put("host_name", "Jordan")
                .put("guest_name", "Maya Sample"),
        )
        requested += booking
        return booking
    }

    override suspend fun checkIn(bookingId: String): TripStay {
        delay(SEND_DELAY_MS)
        arrived += bookingId
        return requireNotNull(tripStay(bookingId))
    }

    override suspend fun checkOut(bookingId: String): TripStay {
        delay(SEND_DELAY_MS)
        left += bookingId
        sample.notice(CELEBRATION_AFTER_MS)
        return requireNotNull(tripStay(bookingId))
    }

    override suspend fun cancelRequest(bookingId: String): Booking {
        delay(SEND_DELAY_MS)
        cancelled += bookingId
        return requireNotNull(booking(bookingId))
    }

    override suspend fun cancellationOptions(bookingId: String): CancellationOptions {
        val found = read("cancellations.json").optJSONObject(bookingId) ?: JSONObject()
        if (bookingId !in cancelled) return parseCancellationOptions(found)
        val ended = JSONObject().put("cancelled_by", "guest")
        return parseCancellationOptions(JSONObject().put("role", "guest").put("cancellation", ended))
    }

    override suspend fun cancelStay(bookingId: String): CancellationOptions {
        delay(SEND_DELAY_MS)
        cancelled += bookingId
        return cancellationOptions(bookingId)
    }

    override suspend fun pendingReviews(): List<PendingReview> = parsePendingReviews(read("reviews_pending.json"))

    override suspend fun bookingReviews(bookingId: String): BookingReviews =
        parseBookingReviews(read("booking_reviews.json").optJSONObject(bookingId) ?: JSONObject())

    override suspend fun booking(id: String): Booking? = bookings().firstOrNull { it.id == id }

    override suspend fun hostListings(): List<HostListing> = parseHostListings(read("host_listings.json"))

    override suspend fun hostBookings(): List<Booking> =
        parseBookings(read("host_bookings.json")).map { answered[it.id] ?: it }

    private val answered = mutableMapOf<String, Booking>()

    override suspend fun hostRequests(): List<Booking> =
        hostBookings().filter { it.status == BookingStatus.Requested }

    override suspend fun approveBooking(bookingId: String): Booking = answer(bookingId, BookingStatus.Confirmed)

    override suspend fun declineBooking(bookingId: String, reason: String): Booking =
        answer(bookingId, BookingStatus.Declined)

    override suspend fun guestReviews(bookingId: String): ReviewList = ReviewList(0, emptyList())

    override suspend fun guestReviewSummary(bookingId: String): ReviewSummary = ReviewSummary("", 0, "")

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
