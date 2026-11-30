package com.betterguests.app.data

import java.net.HttpURLConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Account(
    val id: String,
    val name: String,
    val photoUrl: String?,
    val createdAt: String,
    val verified: Boolean,
    val bio: String,
    val work: String,
    val lives: String,
)

sealed interface Session {
    data object SignedOut : Session

    data class SignedIn(val account: Account, val member: MemberSource, val isSample: Boolean = false) : Session
}

interface SessionProvider {
    val session: StateFlow<Session>

    val auth: AuthGateway? get() = null

    fun signIn(): String?

    fun signOut()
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

    suspend fun hostListings(): List<HostListing>

    suspend fun hostBookings(): List<Booking>

    suspend fun hostCashBack(bookingId: String): HostCashBack?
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

    override suspend fun hostListings(): List<HostListing> =
        parseHostListings(api.get("/api/v1/hosting/listings"))

    override suspend fun hostBookings(): List<Booking> = parseBookings(api.get("/api/v1/hosting/bookings"))

    override suspend fun hostCashBack(bookingId: String): HostCashBack? = orMissing {
        parseHostCashBack(api.get("/api/v1/hosting/bookings/${encodeSegment(bookingId)}/cashback"))
    }

    private suspend fun <T> orMissing(request: suspend () -> T): T? = try {
        request()
    } catch (failure: ApiException) {
        if (failure.status != HttpURLConnection.HTTP_NOT_FOUND) throw failure
        null
    }
}
