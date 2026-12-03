package com.betterguests.app.data

import java.io.IOException
import java.net.HttpURLConnection
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import org.json.JSONObject

const val MAX_DECLINE_REASON = 500
const val VERIFICATION_REQUIRED = "verification_required"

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
    1 -> "1 request waiting."
    else -> "$count requests waiting."
}

val Booking.hostStatusLabel: String
    get() = when (status) {
        BookingStatus.Requested -> "Waiting for your answer"
        BookingStatus.Declined -> "Request denied"
        BookingStatus.Cancelled -> "Booking cancelled"
        BookingStatus.Confirmed -> "Confirmed"
        BookingStatus.Completed -> "Finished"
    }

private fun asSentence(reason: String): String {
    val text = reason.replaceFirstChar { it.uppercase() }
    return if (text.isNotEmpty() && text.last() in ".!?") text else "$text."
}

private fun refusalReason(failure: IOException): String {
    val refusal = failure as? ApiException
    return when {
        refusal == null || refusal.status == ApiException.UNREACHABLE -> "You are offline. Try again."
        refusal.status >= HttpURLConnection.HTTP_INTERNAL_ERROR -> "Something went wrong. Try again."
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
            "Approved. ${request.guestName} is confirmed.",
        )
        Verdict.Reject -> RequestOutcome.Decided(
            member.declineBooking(request.id, reason),
            "Request from ${request.guestName} denied.",
        )
    }
} catch (failure: IOException) {
    if ((failure as? ApiException)?.code == VERIFICATION_REQUIRED) {
        RequestOutcome.IdRequired
    } else {
        RequestOutcome.Refused(requestRefusal(request.guestName, failure))
    }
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
