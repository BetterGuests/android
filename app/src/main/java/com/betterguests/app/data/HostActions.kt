package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONObject

const val MAX_DECLINE_REASON = 500
const val MAX_REVIEW_NOTE = 500
const val VERIFICATION_REQUIRED = "verification_required"
const val NOTE_REQUIRED = "Tell your guest why."
const val MESSAGES_FAILED = "We could not open your messages. Try again."

private const val COMMIT_SHARE = 0.35f
private const val MAX_COMMIT_DISTANCE = 140f

enum class Verdict { Accept, Reject }

fun verdictFor(offset: Float, width: Float): Verdict? {
    if (width <= 0f || abs(offset) < min(MAX_COMMIT_DISTANCE, width * COMMIT_SHARE)) return null
    return if (offset > 0f) Verdict.Accept else Verdict.Reject
}

fun queueOrder(requests: List<Booking>, skipped: List<String>): List<Booking> {
    val fresh = requests.filterNot { it.id in skipped }
    val later = skipped.mapNotNull { id -> requests.firstOrNull { it.id == id } }
    return fresh + later
}

fun requestsLede(count: Int): String = when (count) {
    0 -> "No requests waiting."
    1 -> "1 request waiting. Guests are not charged until you approve."
    else -> "$count requests waiting. Guests are not charged until you approve."
}

val Booking.isApprovable: Boolean
    get() = status == BookingStatus.Requested && paymentStatus == "authorized"

val Booking.hostRequestNote: String
    get() = if (isApprovable) {
        "Answer within 12 hours, or by check-in if that is sooner. They are charged only if you approve."
    } else {
        "We are still confirming the hold on their card."
    }

val Booking.hostStatusLabel: String
    get() = when (status) {
        BookingStatus.Requested -> "Waiting for your answer"
        BookingStatus.Pending ->
            if (paymentStatus == "authorized" || paymentStatus == "succeeded") {
                "Request approved"
            } else {
                "Waiting for payment"
            }
        BookingStatus.Declined -> "Request denied"
        BookingStatus.Cancelled -> "Booking cancelled"
        BookingStatus.Confirmed -> "Confirmed"
        BookingStatus.Completed -> "Finished"
    }

sealed interface ThreadLookup {
    data class Found(val conversationId: String) : ThreadLookup

    data object Missing : ThreadLookup

    data object Failed : ThreadLookup
}

suspend fun findThread(member: MemberSource, bookingId: String): ThreadLookup = try {
    member.conversations().firstOrNull { it.stay?.bookingId == bookingId }
        ?.let { ThreadLookup.Found(it.id) }
        ?: ThreadLookup.Missing
} catch (_: IOException) {
    ThreadLookup.Failed
}

private fun asSentence(reason: String): String {
    val text = reason.replaceFirstChar { it.uppercase() }
    return if (text.isNotEmpty() && text.last() in ".!?") text else "$text."
}

private fun refusalReason(failure: IOException): String {
    val refusal = failure as? ApiException
    return when {
        refusal == null || refusal.status == ApiException.UNREACHABLE -> "You seem to be offline. Try again."
        refusal.status >= HttpURLConnection.HTTP_INTERNAL_ERROR -> "Something broke on our side. Try again."
        refusal.message.isNullOrEmpty() -> "That did not go through. Try again."
        else -> asSentence(refusal.message.orEmpty())
    }
}

fun requestRefusal(guestName: String, failure: IOException): String =
    "We could not update $guestName’s request. ${refusalReason(failure)}"

sealed interface RequestOutcome {
    data class Decided(val booking: Booking, val notice: String) : RequestOutcome

    data object IdRequired : RequestOutcome

    data class Refused(val explanation: String) : RequestOutcome
}

suspend fun answerRequest(
    member: MemberSource,
    request: Booking,
    verdict: Verdict,
    reason: String = "",
): RequestOutcome = try {
    when (verdict) {
        Verdict.Accept -> RequestOutcome.Decided(
            member.approveBooking(request.id),
            "Approved. ${request.guestName} can pay now.",
        )
        Verdict.Reject -> RequestOutcome.Decided(
            member.declineBooking(request.id, reason),
            "Denied. ${request.guestName} was told and your dates are free again.",
        )
    }
} catch (failure: IOException) {
    if ((failure as? ApiException)?.code == VERIFICATION_REQUIRED) {
        RequestOutcome.IdRequired
    } else {
        RequestOutcome.Refused(requestRefusal(request.guestName, failure))
    }
}

enum class PhotoDecision(val key: String, val taskStatus: String) {
    Approve("approve", "approved"),
    Reject("reject", "rejected"),
}

private fun photoRefusal(failure: IOException): String {
    val refusal = failure as? ApiException ?: return "Something went wrong. Try again."
    val message = refusal.message.orEmpty()
    return when {
        refusal.status == HttpURLConnection.HTTP_UNAVAILABLE -> "Photo upload is not ready yet. Try again later."
        refusal.status == HttpURLConnection.HTTP_UNAUTHORIZED -> "Please sign in to see this."
        refusal.status == HttpURLConnection.HTTP_NOT_FOUND -> "We could not find this booking."
        refusal.status == HttpURLConnection.HTTP_FORBIDDEN -> "You do not have access to this."
        message.isEmpty() || refusal.status >= HttpURLConnection.HTTP_INTERNAL_ERROR ->
            "Something went wrong. Try again."
        else -> message
    }
}

sealed interface PhotoOutcome {
    data class Reviewed(val explanation: String) : PhotoOutcome

    data class Refused(val explanation: String) : PhotoOutcome
}

suspend fun sendPhotoReview(
    member: MemberSource,
    submissionId: String,
    decision: PhotoDecision,
    note: String,
    isCleaningFee: Boolean,
): PhotoOutcome = try {
    member.reviewPhoto(submissionId, decision, if (decision == PhotoDecision.Reject) note.trim() else "")
    PhotoOutcome.Reviewed(
        when {
            decision == PhotoDecision.Approve -> "Accepted."
            isCleaningFee -> "Rejected. You keep this share of the cleaning fee."
            else -> "Rejected. This photo will not pay cash back."
        },
    )
} catch (failure: IOException) {
    PhotoOutcome.Refused(photoRefusal(failure))
}

fun reviewLede(trip: HostCashBack, deadline: String, now: Instant = Instant.now()): String {
    if (!trip.isReviewOpen(now)) return "Review closed on $deadline."
    if (trip.waiting.isEmpty()) return if (trip.hasReviewed) "All photos reviewed." else "No photos sent yet."
    val outcome = if (trip.cleaningFeeCents > 0) {
        "share of the cleaning fee goes back to your guest."
    } else {
        "cash back comes out of your payout."
    }
    return "Reject anything not done by $deadline. After that, photos you have not rejected count and their $outcome"
}

data class ReviewSummary(val summary: String, val reviewCount: Int, val updatedAt: String) {
    val label: String =
        "AI summary of $reviewCount host ${if (reviewCount == 1) "review" else "reviews"}"

    val updated: String = runCatching {
        "Updated ${updatedDay.format(OffsetDateTime.parse(updatedAt).withOffsetSameInstant(ZoneOffset.UTC))}"
    }.getOrDefault("")
}

private val updatedDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)

fun parseReviewSummary(json: JSONObject): ReviewSummary = ReviewSummary(
    summary = json.text("summary").trim(),
    reviewCount = json.optInt("review_count"),
    updatedAt = json.text("updated_at"),
)

fun hostRatingLine(reviews: ReviewList): String =
    "★ ${String.format(Locale.US, "%.1f", reviews.average)} · ${reviews.count} " +
        if (reviews.count == 1) "host review" else "host reviews"
