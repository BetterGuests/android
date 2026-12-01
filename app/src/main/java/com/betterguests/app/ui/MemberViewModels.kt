package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.Booking
import com.betterguests.app.data.BookingReviews
import com.betterguests.app.data.CancellationOptions
import com.betterguests.app.data.PendingReview
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.GeoPoint
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.HostCashBack
import com.betterguests.app.data.HostListing
import com.betterguests.app.data.ReviewList
import com.betterguests.app.data.HostOverview
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.TripStay
import java.io.IOException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LoadViewModel<T>(private val fetch: suspend () -> T) : ViewModel() {
    private val mutableState = MutableStateFlow<Load<T>>(Load.Loading)
    val state: StateFlow<Load<T>> = mutableState
    private var loading: Job? = null

    init {
        refresh()
    }

    fun update(change: (T) -> T) {
        val current = mutableState.value
        if (current is Load.Ready) mutableState.value = Load.Ready(change(current.value))
    }

    fun updateAfter(request: Deferred<Boolean>, change: (T) -> T) {
        viewModelScope.launch { if (request.await()) update(change) }
    }

    fun request(action: suspend () -> Unit): Deferred<Boolean> = viewModelScope.async {
        withContext(NonCancellable) {
            try {
                action()
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    fun reload(merge: (current: T, fresh: T) -> T = { _, fresh -> fresh }) {
        if (mutableState.value !is Load.Ready) return
        loading?.cancel()
        loading = viewModelScope.launch {
            val fresh = try {
                fetch()
            } catch (_: IOException) {
                return@launch
            }
            update { current -> merge(current, fresh) }
        }
    }

    fun refresh() {
        loading?.cancel()
        mutableState.value = Load.Loading
        loading = viewModelScope.launch {
            mutableState.value = try {
                Load.Ready(fetch())
            } catch (_: IOException) {
                Load.Failed
            }
        }
    }
}

internal suspend fun <T> optional(request: suspend () -> T?): T? = try {
    request()
} catch (_: IOException) {
    null
}

data class TripList(
    val bookings: List<Booking>,
    val covers: Map<String, String>,
    val points: Map<String, GeoPoint>,
    val pendingReviews: List<PendingReview> = emptyList(),
)

suspend fun loadTrips(member: MemberSource, stays: StaysSource): TripList = coroutineScope {
    val listings = async { optional { stays.stays() }.orEmpty() }
    val pending = async { optional { member.pendingReviews() }.orEmpty() }
    val bookings = member.bookings()
    val published = listings.await()
    val publishedIds = published.mapTo(mutableSetOf()) { it.id }
    val unlisted = bookings.filterNot(Booking::isHost)
        .map(Booking::listingId)
        .distinct()
        .filterNot(publishedIds::contains)
        .map { id -> async { optional { stays.stay(id) } } }
        .awaitAll()
        .filterNotNull()
    val known = published + unlisted
    TripList(
        bookings,
        covers = known.mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }.toMap(),
        points = known.mapNotNull { stay -> stay.point?.let { stay.id to it } }.toMap(),
        pendingReviews = pending.await(),
    )
}

data class ProfileData(
    val trips: List<Booking>?,
    val reviews: ReviewList?,
    val listings: List<HostListing>?,
    val covers: Map<String, String>,
)

suspend fun loadProfile(member: MemberSource, stays: StaysSource): ProfileData = coroutineScope {
    val bookings = async { optional { member.bookings() } }
    val reviews = async { optional { member.reviewsAboutMe() } }
    val listings = async { optional { member.hostListings() } }
    val publicStays = async { optional { stays.stays() }.orEmpty() }
    ProfileData(
        trips = bookings.await()
            ?.filter { !it.isHost && it.status == BookingStatus.Completed }
            ?.sortedByDescending { it.endsOn },
        reviews = reviews.await(),
        listings = listings.await(),
        covers = publicStays.await()
            .mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }
            .toMap(),
    )
}

data class TripDetail(
    val booking: Booking,
    val stay: TripStay?,
    val listing: Stay?,
    val detailsFailed: Boolean = false,
    val reviews: BookingReviews? = null,
    val cancellation: CancellationOptions? = null,
    val cancellationFailed: Boolean = false,
    val maxBackCents: Long = 0,
)

private val offStatuses = setOf(BookingStatus.Declined, BookingStatus.Cancelled)
private val unconfirmedStatuses = setOf(BookingStatus.Requested, BookingStatus.Pending)
private val earningPhases = setOf("check_in_open", "checked_in")

suspend fun loadTrip(member: MemberSource, stays: StaysSource, id: String): TripDetail? = coroutineScope {
    val booking = member.booking(id) ?: return@coroutineScope null
    if (booking.isHost) return@coroutineScope TripDetail(booking, null, null)
    val listing = async { optional { stays.stay(booking.listingId) } }
    val cancellation = async {
        if (booking.status in unconfirmedStatuses) {
            null
        } else {
            optional { member.cancellationOptions(id) }.let { it to (it == null) }
        }
    }
    var stayFailed = false
    val stay = if (booking.status in offStatuses) {
        null
    } else {
        try {
            member.tripStay(id)
        } catch (_: IOException) {
            stayFailed = booking.status !in unconfirmedStatuses
            null
        }
    }
    val reviews = if (stay?.phase == "completed") optional { member.bookingReviews(id) } else null
    val cashBack = if (stay?.phase in earningPhases) optional { member.guestCashBack(id) } else null
    val found = cancellation.await()
    TripDetail(
        booking = booking,
        stay = stay,
        listing = listing.await(),
        detailsFailed = stayFailed,
        reviews = reviews,
        cancellation = found?.first,
        cancellationFailed = found?.second == true,
        maxBackCents = cashBack?.takeIf { it.canEarn || !it.verified }?.maxBackCents ?: 0,
    )
}

data class Inbox(val conversations: List<Conversation>, val covers: Map<String, String>)

suspend fun loadInbox(member: MemberSource, stays: StaysSource): Inbox = coroutineScope {
    val listings = async { optional { stays.stays() }.orEmpty() }
    val conversations = member.conversations()
    val covers = listings.await().mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }.toMap()
    Inbox(conversations, covers)
}

data class Thread(val conversation: Conversation, val page: MessagePage, val cover: String?)

suspend fun loadThread(member: MemberSource, stays: StaysSource, id: String): Thread? {
    val conversation = member.conversation(id) ?: return null
    val cover = optional { stays.stay(conversation.listingId) }?.cardPhotos?.firstOrNull()
    return Thread(conversation, member.messages(id), cover)
}

data class Hosting(val overview: HostOverview, val covers: Map<String, String>)

suspend fun loadHosting(member: MemberSource, stays: StaysSource): Hosting = coroutineScope {
    val published = async { optional { stays.stays() }.orEmpty() }
    val listings = async { member.hostListings() }
    val bookings = member.hostBookings()
    val overview = HostOverview(listings.await(), bookings)
    val covers = published.await()
        .mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }
        .toMap()
    Hosting(overview, covers)
}

data class Reservation(
    val booking: Booking,
    val stay: TripStay?,
    val cashBack: HostCashBack?,
    val cashBackFailed: Boolean,
) {
    fun refreshedBy(fresh: Reservation?): Reservation = when {
        fresh == null -> this
        fresh.cashBackFailed && cashBack != null -> fresh.copy(cashBack = cashBack, cashBackFailed = false)
        else -> fresh
    }
}

suspend fun loadReservation(member: MemberSource, id: String): Reservation? {
    val booking = member.hostBookings().firstOrNull { it.id == id } ?: return null
    val stay = optional { member.tripStay(id) }
    if (booking.status == BookingStatus.Requested) return Reservation(booking, stay, null, false)
    return try {
        Reservation(booking, stay, member.hostCashBack(id), false)
    } catch (_: IOException) {
        Reservation(booking, stay, null, true)
    }
}

suspend fun loadBooking(stays: StaysSource, id: String): BookingPage? {
    val stay = stays.stay(id) ?: return null
    return BookingPage(stay, optional { stays.bookedDates(id) })
}
