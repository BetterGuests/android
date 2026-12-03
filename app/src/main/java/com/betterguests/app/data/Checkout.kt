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
    Leave(1),
    Review(2),
    Done(null),
}

val CHECKOUT_STAGES = listOf("Checklist", "Check out", "Review")

suspend fun leaveStay(member: MemberSource, bookingId: String, phase: String): TripStay {
    if (phase == "check_in_open") member.checkIn(bookingId)
    return member.checkOut(bookingId)
}

fun checkoutRoute(bookingId: String): String = "trip/$bookingId/checkout"

fun openingStep(window: CheckoutWindow): CheckoutStep = when (window) {
    CheckoutWindow.NotYet -> CheckoutStep.Locked
    CheckoutWindow.Done -> CheckoutStep.Review
    else -> CheckoutStep.Items
}

private val reviewSteps = setOf(CheckoutStep.Review, CheckoutStep.Done)

fun resumedStep(saved: CheckoutStep?, window: CheckoutWindow): CheckoutStep {
    val opening = openingStep(window)
    return when {
        saved == null || saved == CheckoutStep.Locked || window == CheckoutWindow.NotYet -> opening
        window == CheckoutWindow.Done && saved !in reviewSteps -> opening
        else -> saved
    }
}
