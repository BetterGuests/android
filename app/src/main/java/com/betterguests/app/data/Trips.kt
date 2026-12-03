package com.betterguests.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

private const val CENTS_PER_DOLLAR = 100.0

enum class BookingStatus(val key: String, val tripLabel: String, val threadLabel: String) {
    Requested("requested", "Waiting for the host", "Requested"),
    Declined("declined", "Declined", "Declined"),
    Pending("pending", "Ready to pay", "Awaiting payment"),
    Confirmed("confirmed", "Confirmed", "Confirmed"),
    Cancelled("cancelled", "Canceled", "Canceled"),
    Completed("completed", "Finished", "Completed"),
    ;

    companion object {
        fun of(key: String): BookingStatus = entries.firstOrNull { it.key == key } ?: Requested
    }
}

data class Booking(
    val id: String,
    val listingId: String,
    val status: BookingStatus,
    val paymentStatus: String,
    val isHost: Boolean,
    val startsOn: String,
    val endsOn: String,
    val nights: Int,
    val nightlyPriceCents: Long,
    val stayCents: Long,
    val cleaningFeeCents: Long,
    val totalCents: Long,
    val listingTitle: String,
    val listingPlace: String,
    val hostName: String,
    val guestName: String,
    val declineReason: String,
    val guestVerified: Boolean,
    val discount: GuestDiscount? = null,
    val stayBeforeDiscountCents: Long? = null,
    val guestTier: String = "",
) {
    val listedStayCents: Long get() = stayBeforeDiscountCents ?: stayCents

    val stayLine: String get() = stayLine(nightlyPriceCents, listedStayCents, nights)

    val hostTag: String? get() = if (isHost) hostGuestTag(guestTier, discount) else null
}

data class Address(val line1: String, val line2: String, val city: String, val region: String, val postalCode: String) {
    val lines: List<String> = listOf(
        line1,
        line2,
        listOf(city, listOf(region, postalCode).filter(String::isNotEmpty).joinToString(" "))
            .filter(String::isNotEmpty)
            .joinToString(", "),
    ).filter(String::isNotEmpty)
}

data class Arrival(
    val entryInstructions: String,
    val entryCode: String,
    val wifiName: String,
    val wifiPassword: String,
    val checkoutInstructions: String,
)

data class TripStay(
    val phase: String,
    val checkInAt: String,
    val checkOutAt: String,
    val arrivalOpensAt: String,
    val checkOutOpensAt: String,
    val timeZone: String,
    val canCheckIn: Boolean,
    val address: Address?,
    val arrival: Arrival?,
)

private fun parseBookingJson(json: JSONObject) = Booking(
    id = json.text("id"),
    listingId = json.text("listing_id"),
    status = BookingStatus.of(json.text("status")),
    paymentStatus = json.text("payment_status"),
    isHost = json.text("role") == "host",
    startsOn = json.text("starts_on").take(10),
    endsOn = json.text("ends_on").take(10),
    nights = json.optInt("nights"),
    nightlyPriceCents = json.optLong("nightly_price_cents"),
    stayCents = if (json.isNull("stay_cents")) {
        json.optLong("nightly_price_cents") * json.optInt("nights")
    } else {
        json.optLong("stay_cents")
    },
    cleaningFeeCents = json.optLong("cleaning_fee_cents"),
    totalCents = json.optLong("total_cents"),
    listingTitle = json.text("listing_title"),
    listingPlace = listOf(json.text("listing_city"), json.text("listing_region"))
        .filter(String::isNotEmpty)
        .joinToString(", "),
    hostName = json.text("host_name").ifEmpty { "Your host" },
    guestName = json.text("guest_name").ifEmpty { "A guest" },
    declineReason = json.text("decline_reason"),
    guestVerified = json.optBoolean("guest_verified"),
    discount = json.guestDiscount(),
    stayBeforeDiscountCents = json.optionalCents("stay_before_discount_cents"),
    guestTier = json.text("guest_tier"),
)

fun parseBooking(json: JSONObject): Booking = parseBookingJson(json)

fun parseBookings(json: JSONObject): List<Booking> = json.optJSONArray("bookings").objects().map(::parseBookingJson)

fun parseTripStay(json: JSONObject): TripStay {
    val address = json.optJSONObject("address")
    val arrival = json.optJSONObject("arrival")
    val checkOutAt = json.text("check_out_at")
    return TripStay(
        phase = json.text("phase").ifEmpty { "upcoming" },
        checkInAt = json.text("check_in_at"),
        checkOutAt = checkOutAt,
        arrivalOpensAt = json.text("arrival_opens_at"),
        checkOutOpensAt = json.text("check_out_opens_at").ifEmpty { defaultCheckoutOpening(checkOutAt) },
        timeZone = json.text("time_zone"),
        canCheckIn = json.optBoolean("can_check_in"),
        address = address?.let {
            Address(it.text("line1"), it.text("line2"), it.text("city"), it.text("region"), it.text("postal_code"))
        },
        arrival = arrival?.let {
            Arrival(
                it.text("entry_instructions"),
                it.text("entry_code"),
                it.text("wifi_name"),
                it.text("wifi_password"),
                it.text("checkout_instructions"),
            )
        },
    )
}

private const val CHECKOUT_LEAD_SECONDS = 3L * 60 * 60

private fun instantOf(iso: String): Instant? = runCatching { Instant.parse(iso) }.getOrNull()
    ?: runCatching { java.time.OffsetDateTime.parse(iso).toInstant() }.getOrNull()

private fun defaultCheckoutOpening(checkOutAt: String): String =
    instantOf(checkOutAt)?.minusSeconds(CHECKOUT_LEAD_SECONDS)?.toString().orEmpty()

private val dayFormat = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val momentFormat = DateTimeFormatter.ofPattern("EEE, MMM d, h:mm a z", Locale.US)

fun formatDay(isoDate: String): String =
    runCatching { dayFormat.format(LocalDate.parse(isoDate)) }.getOrDefault(isoDate)

fun formatRange(startsOn: String, endsOn: String): String = "${formatDay(startsOn)} to ${formatDay(endsOn)}"

fun formatMoment(iso: String, timeZone: String): String {
    val moment = instantOf(iso) ?: return ""
    val zone = runCatching { ZoneId.of(timeZone) }.getOrDefault(ZoneId.systemDefault())
    return momentFormat.format(moment.atZone(zone))
}

fun formatCents(cents: Long): String = formatMoney(cents / CENTS_PER_DOLLAR)

data class TripGroups(
    val now: List<Booking>,
    val upcoming: List<Booking>,
    val past: List<Booking>,
    val cancelled: List<Booking>,
)

private val openStatuses = setOf(BookingStatus.Requested, BookingStatus.Pending, BookingStatus.Confirmed)

fun groupTrips(bookings: List<Booking>, today: String): TripGroups {
    val mine = bookings.filterNot(Booking::isHost)
    val open = mine.filter { it.status in openStatuses && it.endsOn >= today }
    val (now, upcoming) = open.sortedBy(Booking::startsOn)
        .partition { it.status == BookingStatus.Confirmed && it.startsOn <= today }
    val past = mine.filter { it !in open && it.status != BookingStatus.Cancelled }.sortedByDescending(Booking::endsOn)
    val cancelled = mine.filter { it.status == BookingStatus.Cancelled }.sortedByDescending(Booking::startsOn)
    return TripGroups(now, upcoming, past, cancelled)
}

enum class TripAction { None, Pay, CheckIn, Checkout, Review, SeeReviews, Rebook }

enum class StepState { Done, Now, Todo }

data class TripStep(val label: String, val detail: String, val state: StepState)

data class TripCardModel(
    val headline: String,
    val note: String,
    val action: TripAction,
    val totalLabel: String,
    val canWithdraw: Boolean,
    val steps: List<TripStep>,
)

private data class Next(val headline: String, val note: String = "", val action: TripAction = TripAction.None)

private const val REVIEW_STEP = 4
private const val STEP_COUNT = 5

private fun Booking.isConfirmingPayment(): Boolean =
    status == BookingStatus.Pending && paymentStatus in setOf("authorized", "succeeded")

private fun finishedStay(booking: Booking, reviews: BookingReviews?): Next = when {
    reviews?.canReview == true -> Next("How was your stay?", action = TripAction.Review)
    reviews?.hasMine == true || reviews?.hasTheirs == true ->
        Next("Stay finished", action = TripAction.SeeReviews)
    else -> Next("Stay finished", action = TripAction.Rebook)
}

private fun stayNext(booking: Booking, stay: TripStay, reviews: BookingReviews?, now: Instant): Next {
    val checkoutOpens = instantOf(stay.checkOutOpensAt)
    val staying = stay.phase == "check_in_open" || stay.phase == "checked_in"
    return when {
        stay.phase == "completed" -> finishedStay(booking, reviews)
        stay.canCheckIn -> Next("Check-in is open", action = TripAction.CheckIn)
        staying && checkoutOpens != null && !now.isBefore(checkoutOpens) -> Next(
            "Time to check out",
            "Leave by ${formatMoment(stay.checkOutAt, stay.timeZone)}.",
            TripAction.Checkout,
        )
        stay.phase == "checked_out" -> Next("You are checked out", action = TripAction.Checkout)
        stay.phase == "checked_in" ->
            Next("Checked in", "Checkout steps open ${formatMoment(stay.checkOutOpensAt, stay.timeZone)}.")
        stay.phase == "arrival_ready" || stay.phase == "check_in_open" ->
            Next("Check-in soon", "Check-in is ${formatMoment(stay.checkInAt, stay.timeZone)}.")
        else -> Next(
            "You are booked",
            if (stay.arrival != null) {
                "Check-in is ${formatMoment(stay.checkInAt, stay.timeZone)}."
            } else {
                "Entry details open ${formatMoment(stay.arrivalOpensAt, stay.timeZone)}."
            },
        )
    }
}

private fun declinedNote(booking: Booking): String {
    val released = "Any card hold is released."
    if (booking.declineReason.isEmpty()) return released
    return "${booking.hostName} said: “${booking.declineReason}”\n\n$released"
}

private fun guestNext(
    booking: Booking,
    stay: TripStay?,
    reviews: BookingReviews?,
    now: Instant,
): Next = when (booking.status) {
    BookingStatus.Requested -> Next(
        "Waiting for ${booking.hostName}",
        if (booking.paymentStatus == "authorized") {
            "Answer due in 12 hours, or by check-in if sooner. Card on hold, charged only if approved."
        } else {
            "Confirming card hold. Charged only if approved."
        },
    )
    BookingStatus.Pending -> if (booking.isConfirmingPayment()) {
        Next("${booking.hostName} said yes", "Taking payment. Don’t pay again.")
    } else {
        Next("Pay to confirm", "${booking.hostName} approved these dates.", TripAction.Pay)
    }
    BookingStatus.Declined ->
        Next("${booking.hostName} can not host these dates", declinedNote(booking), TripAction.Rebook)
    BookingStatus.Cancelled -> Next("Booking cancelled", action = TripAction.Rebook)
    BookingStatus.Completed ->
        stay?.let { stayNext(booking, it, reviews, now) } ?: finishedStay(booking, reviews)
    BookingStatus.Confirmed -> stay?.let { stayNext(booking, it, reviews, now) } ?: Next("You are booked")
}

private fun currentStep(booking: Booking, stay: TripStay?, reviewed: Boolean): Int {
    if (booking.status == BookingStatus.Requested || booking.status == BookingStatus.Pending) return 1
    val phase = stay?.phase ?: if (booking.status == BookingStatus.Completed) "completed" else "upcoming"
    return when (phase) {
        "completed" -> if (reviewed) STEP_COUNT else REVIEW_STEP
        "checked_out" -> REVIEW_STEP
        "checked_in" -> 3
        else -> 2
    }
}

private fun stepsFor(booking: Booking, stay: TripStay?, reviewed: Boolean): List<TripStep> {
    if (booking.status == BookingStatus.Declined || booking.status == BookingStatus.Cancelled) return emptyList()
    val current = currentStep(booking, stay, reviewed)
    val requested = booking.status == BookingStatus.Requested
    fun moment(iso: String?, day: String) =
        if (stay != null && !iso.isNullOrEmpty()) formatMoment(iso, stay.timeZone) else formatDay(day)
    val steps = listOf(
        "Request sent" to "",
        (if (requested) "${booking.hostName} approves" else "${booking.hostName} approved") to
            (if (requested) "Card charged then." else ""),
        "Check-in" to moment(stay?.checkInAt, booking.startsOn),
        "Checkout" to moment(stay?.checkOutAt, booking.endsOn),
        "Review" to "",
    )
    return steps.mapIndexed { index, (label, detail) ->
        val state = when {
            index < current -> StepState.Done
            index == current -> StepState.Now
            else -> StepState.Todo
        }
        TripStep(label, detail, state)
    }
}

internal fun totalLabel(booking: Booking): String = when {
    booking.status == BookingStatus.Cancelled || booking.status == BookingStatus.Declined -> "Total"
    booking.paymentStatus == "succeeded" -> "Total paid"
    booking.paymentStatus == "authorized" -> "Total on hold"
    else -> "Total"
}

fun tripCard(
    booking: Booking,
    stay: TripStay?,
    reviews: BookingReviews? = null,
    now: Instant = Instant.now(),
): TripCardModel {
    val next = guestNext(booking, stay, reviews, now)
    val open = booking.status == BookingStatus.Requested || booking.status == BookingStatus.Pending
    return TripCardModel(
        headline = next.headline,
        note = next.note,
        action = next.action,
        totalLabel = totalLabel(booking),
        canWithdraw = open && !booking.isConfirmingPayment(),
        steps = stepsFor(booking, stay, reviews?.hasMine == true),
    )
}
