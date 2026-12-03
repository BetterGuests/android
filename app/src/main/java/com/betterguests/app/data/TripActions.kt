package com.betterguests.app.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

enum class CancelledBy { Guest, Host, Expired, Team }

data class Cancellation(val cancelledBy: CancelledBy) {
    val headline: String = when (cancelledBy) {
        CancelledBy.Expired -> "The request ran out of time"
        CancelledBy.Team -> "Better Guests cancelled this stay"
        CancelledBy.Host -> "The host cancelled"
        CancelledBy.Guest -> "The guest cancelled"
    }
}

data class StayReport(
    val details: String,
    val resolved: Boolean,
    val note: String,
) {
    val title: String = if (resolved) "Report reviewed" else "Problem reported"

    val status: String = if (resolved) note else "In review."
}

data class CancellationOptions(
    val viewerIsGuest: Boolean,
    val canCancel: Boolean,
    val canReport: Boolean,
    val reportClosesAt: String,
    val cancellation: Cancellation?,
    val report: StayReport?,
) {
    val warning: String
        get() = if (viewerIsGuest) {
            "The host will be told. Your dates are released."
        } else {
            "Your guest will be told. These dates stay blocked.\nThree cancellations in 12 months pause the listing."
        }

    val cancelledNotice: String = "Booking cancelled."
}

const val REQUEST_CANCELLED = "Request cancelled"

fun parseCancellationOptions(json: JSONObject): CancellationOptions {
    val cancellation = json.optJSONObject("cancellation")
    val report = json.optJSONObject("report")
    return CancellationOptions(
        viewerIsGuest = json.text("role") != "host",
        canCancel = json.optBoolean("can_cancel"),
        canReport = json.optBoolean("can_report"),
        reportClosesAt = json.text("report_closes_at"),
        cancellation = cancellation?.let { found ->
            Cancellation(
                CancelledBy.entries.firstOrNull { it.name.equals(found.text("cancelled_by"), ignoreCase = true) }
                    ?: CancelledBy.Guest,
            )
        },
        report = report?.let {
            StayReport(
                details = it.text("details"),
                resolved = it.text("status") == "resolved",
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

val TRIP_FRAMES = setOf("notification", "booking", READY_FRAME)

private val closingDay = DateTimeFormatter.ofPattern("MMMM d", Locale.US)

fun formatClosingDay(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    runCatching { closingDay.format(OffsetDateTime.parse(iso).atZoneSameInstant(zone)) }.getOrDefault("")

internal fun momentOf(iso: String): Instant? = runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
