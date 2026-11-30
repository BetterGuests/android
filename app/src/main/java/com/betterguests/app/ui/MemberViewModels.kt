package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.Booking
import com.betterguests.app.data.Conversation
import com.betterguests.app.data.BookingStatus
import com.betterguests.app.data.HostCashBack
import com.betterguests.app.data.HostOverview
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.MessagePage
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.TripStay
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class LoadViewModel<T>(private val fetch: suspend () -> T) : ViewModel() {
    private val mutableState = MutableStateFlow<Load<T>>(Load.Loading)
    val state: StateFlow<Load<T>> = mutableState

    init {
        refresh()
    }

    fun refresh() {
        mutableState.value = Load.Loading
        viewModelScope.launch {
            mutableState.value = try {
                Load.Ready(fetch())
            } catch (_: IOException) {
                Load.Failed
            }
        }
    }
}

private suspend fun <T> optional(request: suspend () -> T?): T? = try {
    request()
} catch (_: IOException) {
    null
}

data class TripList(val bookings: List<Booking>, val covers: Map<String, String>)

suspend fun loadTrips(member: MemberSource, stays: StaysSource): TripList = coroutineScope {
    val listings = async { optional { stays.stays() }.orEmpty() }
    val bookings = member.bookings()
    val covers = listings.await().mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }.toMap()
    TripList(bookings, covers)
}

data class TripDetail(val booking: Booking, val stay: TripStay?, val listing: Stay?)

suspend fun loadTrip(member: MemberSource, stays: StaysSource, id: String): TripDetail? = coroutineScope {
    val booking = member.booking(id) ?: return@coroutineScope null
    val stay = async { optional { member.tripStay(id) } }
    val listing = async { optional { stays.stay(booking.listingId) } }
    TripDetail(booking, stay.await(), listing.await())
}

data class Inbox(val conversations: List<Conversation>, val covers: Map<String, String>)

suspend fun loadInbox(member: MemberSource, stays: StaysSource): Inbox = coroutineScope {
    val listings = async { optional { stays.stays() }.orEmpty() }
    val conversations = member.conversations()
    val covers = listings.await().mapNotNull { stay -> stay.cardPhotos.firstOrNull()?.let { stay.id to it } }.toMap()
    Inbox(conversations, covers)
}

data class Thread(val conversation: Conversation, val page: MessagePage)

suspend fun loadThread(member: MemberSource, id: String): Thread? {
    val conversation = member.conversation(id) ?: return null
    return Thread(conversation, member.messages(id))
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
)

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
