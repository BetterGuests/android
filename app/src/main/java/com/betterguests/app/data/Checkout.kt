package com.betterguests.app.data

import java.time.Duration
import java.time.Instant

private const val MAX_ITEMS = 6
private const val MAX_ITEM_LENGTH = 90

val DEFAULT_CHECKOUT_ITEMS = listOf(
    "Pack your things. Check drawers, chargers and the shower.",
    "Close the windows and turn off the lights.",
    "Lock up and leave the keys where your host asked.",
)

private val bullet = Regex("""^\s*(?:[-*•·]|\d+[.)])\s*""")
private val sentenceBreak = Regex("""(?<=[.!?])\s+(?=[A-Z])""")

fun checkoutChecklist(instructions: String): List<String> {
    val lines = instructions.split(Regex("\n+")).map { it.replace(bullet, "").trim() }.filter(String::isNotEmpty)
    val pieces = if (lines.size > 1) lines else lines.firstOrNull()?.split(sentenceBreak).orEmpty()
    val items = pieces.map(String::trim).filter { it.length > 1 }.map {
        if (it.length > MAX_ITEM_LENGTH) "${it.take(MAX_ITEM_LENGTH - 1).trimEnd()}…" else it
    }
    return items.take(MAX_ITEMS).ifEmpty { DEFAULT_CHECKOUT_ITEMS }
}

enum class CheckoutWindow { NotYet, Open, Done, None }

private val stayingPhases = setOf("check_in_open", "checked_in")
private val leftPhases = setOf("checked_out", "completed")

fun checkoutWindow(stay: TripStay, now: Instant): CheckoutWindow = when {
    stay.phase in leftPhases -> CheckoutWindow.Done
    stay.phase !in stayingPhases -> CheckoutWindow.None
    momentOf(stay.checkOutOpensAt)?.let(now::isBefore) == true -> CheckoutWindow.NotYet
    else -> CheckoutWindow.Open
}

fun showsCheckout(stay: TripStay, reviews: BookingReviews?): Boolean =
    if (stay.phase == "completed") reviews?.canReview ?: true
    else stay.phase in stayingPhases || stay.phase == "checked_out"

fun timeUntil(iso: String, now: Instant): String {
    val left = momentOf(iso)?.let { Duration.between(now, it) } ?: return "now"
    if (left.isNegative || left.isZero) return "now"
    if (left.toDays() >= 2) return "${left.toDays()} days"
    val hours = left.toHours()
    val minutes = (left.minusHours(hours).toMillis() + 59_999) / 60_000
    return when {
        hours == 0L -> "${minutes}m"
        minutes == 60L -> "${hours + 1}h"
        minutes > 0 -> "${hours}h ${minutes}m"
        else -> "${hours}h"
    }
}

enum class CheckoutStep(val stage: Int?) {
    Locked(null),
    Items(0),
    Offer(1),
    Coach(1),
    Photos(1),
    Leave(2),
    Review(3),
    Sent(null),
    Done(null),
}

val CHECKOUT_STAGES = listOf("Checklist", "Photos", "Check out", "Review")

suspend fun leaveStay(member: MemberSource, bookingId: String, phase: String): TripStay {
    if (phase == "check_in_open") member.checkIn(bookingId)
    return member.checkOut(bookingId)
}

fun openingStep(window: CheckoutWindow, photosSent: Int): CheckoutStep = when {
    window == CheckoutWindow.NotYet -> CheckoutStep.Locked
    window == CheckoutWindow.Done -> CheckoutStep.Review
    photosSent > 0 -> CheckoutStep.Leave
    else -> CheckoutStep.Items
}

enum class CheckoutEntry(val from: String?) {
    Checkout(null),
    Photos("photos"),
    ;

    companion object {
        fun from(value: String?): CheckoutEntry = if (value == Photos.from) Photos else Checkout
    }
}

fun checkoutRoute(bookingId: String, entry: CheckoutEntry = CheckoutEntry.Checkout): String =
    "trip/$bookingId/checkout" + entry.from?.let { "?from=$it" }.orEmpty()

private val tasksRoute = Regex("""trip/([^/?]+)/tasks""")

fun currentRoute(route: String): String =
    tasksRoute.matchEntire(route)?.let { checkoutRoute(it.groupValues[1], CheckoutEntry.Photos) } ?: route

private val photoPhases = stayingPhases + leftPhases

fun showsCashBackPhotos(stay: TripStay): Boolean = stay.phase in photoPhases

fun photosStep(toSend: Int, canEarn: Boolean, verified: Boolean): CheckoutStep = when {
    toSend == 0 -> CheckoutStep.Sent
    !verified -> CheckoutStep.Offer
    canEarn -> CheckoutStep.Coach
    else -> CheckoutStep.Sent
}

fun stepAfterPhotos(entry: CheckoutEntry, window: CheckoutWindow): CheckoutStep = when {
    entry == CheckoutEntry.Checkout || window == CheckoutWindow.Open -> CheckoutStep.Leave
    window == CheckoutWindow.Done -> CheckoutStep.Review
    else -> CheckoutStep.Sent
}

fun skippingPhotosLeaves(entry: CheckoutEntry, window: CheckoutWindow): Boolean =
    entry == CheckoutEntry.Photos && window != CheckoutWindow.Open

private val reviewSteps = setOf(CheckoutStep.Review, CheckoutStep.Done)

fun resumedStep(saved: CheckoutStep?, window: CheckoutWindow, photosSent: Int): CheckoutStep {
    val opening = openingStep(window, photosSent)
    return when {
        saved == null || saved == CheckoutStep.Locked || window == CheckoutWindow.NotYet -> opening
        window == CheckoutWindow.Done && saved !in reviewSteps -> opening
        else -> saved
    }
}
