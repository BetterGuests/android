package com.betterguests.app.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

enum class CancelledBy { Guest, Host, Expired, Team }

enum class RefundState { None, Pending, Succeeded, Failed, Returned }

private fun refundState(key: String): RefundState =
    RefundState.entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: RefundState.None

data class Cancellation(val cancelledBy: CancelledBy, val refundCents: Long, val refund: RefundState) {
    val headline: String = when (cancelledBy) {
        CancelledBy.Expired -> "The request ran out of time"
        CancelledBy.Team -> "Better Guests cancelled this stay"
        CancelledBy.Host -> "The host cancelled"
        CancelledBy.Guest -> "The guest cancelled"
    }

    fun outcome(viewerIsGuest: Boolean): String {
        val money = formatCents(refundCents)
        val card = if (viewerIsGuest) "your card" else "the guest"
        return when {
            refund == RefundState.Failed ->
                "The $money refund to $card failed. Our team will send it another way."
            refund == RefundState.Returned ->
                "$money was returned to ${if (viewerIsGuest) "you" else "the guest"} another way."
            refundCents > 0 -> {
                val moved = if (refund == RefundState.Succeeded) "was refunded to" else "is on its way back to"
                "$money $moved $card."
            }
            cancelledBy == CancelledBy.Expired || cancelledBy == CancelledBy.Team -> "No charge was made."
            else -> "No refund was due."
        }
    }
}

data class StayReport(
    val details: String,
    val resolved: Boolean,
    val refundFailed: Boolean,
    val refundCents: Long,
    val note: String,
) {
    val title: String = if (resolved) "Report reviewed" else "Problem reported"

    val status: String = buildString {
        append(
            if (resolved) {
                "Refund: ${formatCents(refundCents)}. $note"
            } else {
                "In review. The host payout is on hold."
            },
        )
        if (refundFailed) append(" The refund failed. Our team will send it another way.")
    }
}

data class CancellationOptions(
    val viewerIsGuest: Boolean,
    val canCancel: Boolean,
    val amountCents: Long,
    val cleaningFeeCents: Long,
    val refundCents: Long,
    val freeUntil: String,
    val canReport: Boolean,
    val reportClosesAt: String,
    val cancellation: Cancellation?,
    val report: StayReport?,
) {
    fun warning(timeZone: String): String {
        if (!viewerIsGuest) {
            return "Your guest gets back all ${formatCents(refundCents)}. These dates stay blocked.\n" +
                "Three cancellations in 12 months pause the listing."
        }
        return buildList {
            add("You get back ${formatCents(refundCents)} of ${formatCents(amountCents)}.")
            if (cleaningFeeCents > 0) add("That includes your whole ${formatCents(cleaningFeeCents)} cleaning fee.")
            if (freeUntil.isNotEmpty()) add("Full refund until ${formatMoment(freeUntil, timeZone)}.")
        }.joinToString("\n")
    }

    val cancelledNotice: String
        get() {
            val refunded = cancellation?.refundCents ?: 0
            return when {
                refunded <= 0 -> "Booking cancelled."
                viewerIsGuest -> "Booking cancelled. ${formatCents(refunded)} is on its way back to your card."
                else -> "Booking cancelled. Your guest gets ${formatCents(refunded)} back."
            }
        }
}

const val REQUEST_CANCELLED = "Request cancelled"

fun parseCancellationOptions(json: JSONObject): CancellationOptions {
    val cancellation = json.optJSONObject("cancellation")
    val report = json.optJSONObject("report")
    return CancellationOptions(
        viewerIsGuest = json.text("role") != "host",
        canCancel = json.optBoolean("can_cancel"),
        amountCents = json.optLong("amount_cents"),
        cleaningFeeCents = json.optLong("cleaning_fee_cents"),
        refundCents = json.optLong("refund_cents"),
        freeUntil = json.text("free_until"),
        canReport = json.optBoolean("can_report"),
        reportClosesAt = json.text("report_closes_at"),
        cancellation = cancellation?.let { found ->
            Cancellation(
                CancelledBy.entries.firstOrNull { it.name.equals(found.text("cancelled_by"), ignoreCase = true) }
                    ?: CancelledBy.Guest,
                found.optLong("refund_cents"),
                refundState(found.text("refund_status")),
            )
        },
        report = report?.let {
            StayReport(
                details = it.text("details"),
                resolved = it.text("status") == "resolved",
                refundFailed = it.text("refund_status") == "failed",
                refundCents = it.optLong("refund_cents"),
                note = it.text("note"),
            )
        },
    )
}

data class PendingReview(
    val bookingId: String,
    val listingTitle: String,
    val authorIsGuest: Boolean,
    val subjectName: String,
) {
    val title: String = "Review ${if (authorIsGuest) listingTitle else subjectName}"
    val detail: String? = listingTitle.takeUnless { authorIsGuest }
}

fun parsePendingReviews(json: JSONObject): List<PendingReview> = json.optJSONArray("pending").objects().map {
    PendingReview(
        it.text("booking_id"),
        it.text("listing_title"),
        it.text("role") != "host",
        it.text("subject_name"),
    )
}

data class BookingReviews(
    val listingTitle: String,
    val subjectName: String,
    val canReview: Boolean,
    val windowClosesAt: String,
    val hasMine: Boolean,
    val hasTheirs: Boolean,
)

fun parseBookingReviews(json: JSONObject): BookingReviews = BookingReviews(
    listingTitle = json.text("listing_title"),
    subjectName = json.text("subject_name"),
    canReview = json.optBoolean("can_review"),
    windowClosesAt = json.text("window_closes_at"),
    hasMine = json.optJSONObject("mine") != null,
    hasTheirs = json.optJSONObject("theirs") != null,
)

data class TripNotification(
    val id: String,
    val bookingId: String,
    val forGuest: Boolean,
    val kind: String,
    val title: String,
    val read: Boolean,
)

fun parseNotifications(json: JSONObject): List<TripNotification> =
    json.optJSONArray("notifications").objects().map {
        TripNotification(
            it.text("id"),
            it.text("booking_id"),
            it.text("role") == "guest",
            it.text("kind"),
            it.text("title"),
            it.text("read_at").isNotEmpty(),
        )
    }

val CELEBRATION_FRAMES = setOf("notification", READY_FRAME)

val TRIP_FRAMES = setOf("notification", "booking", READY_FRAME)

private val cashBackKinds = setOf("cashback_paid", "cashback_earned")
private val dollars = Regex("""\$[\d,]+(?:\.\d{2})?""")

data class CashBackNews(
    val notificationId: String,
    val bookingId: String,
    val amount: String,
    val hostReviewed: Boolean,
)

fun pickCelebration(items: List<TripNotification>, alreadyShown: Set<String>): CashBackNews? {
    val due = items.firstOrNull {
        !it.read && it.forGuest && it.kind in cashBackKinds && it.id !in alreadyShown
    } ?: return null
    return CashBackNews(
        notificationId = due.id,
        bookingId = due.bookingId,
        amount = dollars.find(due.title)?.value.orEmpty(),
        hostReviewed = items.any { it.kind == "review_published" && it.bookingId == due.bookingId },
    )
}

private val closingDay = DateTimeFormatter.ofPattern("MMMM d", Locale.US)

fun formatClosingDay(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching { closingDay.format(OffsetDateTime.parse(iso).atZoneSameInstant(zone)) }.getOrDefault("")

internal fun momentOf(iso: String): Instant? = runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
