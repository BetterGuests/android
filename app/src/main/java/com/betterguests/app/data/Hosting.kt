package com.betterguests.app.data

import java.time.Instant
import java.time.LocalDate
import org.json.JSONObject

data class HostListing(val id: String, val title: String, val city: String, val published: Boolean)

fun parseHostListings(json: JSONObject): List<HostListing> = json.optJSONArray("listings").objects().map {
    HostListing(it.text("id"), it.text("title"), it.text("city"), it.text("status") == "published")
}

data class ChoreTask(
    val key: String,
    val label: String,
    val hint: String,
    val status: String,
    val photoUrl: String?,
    val submissionId: String?,
) {
    val isWaiting: Boolean = status == "checking"
}

data class ChoreBundle(val label: String, val tasks: List<ChoreTask>)

data class WaitingTask(val bundle: String, val task: ChoreTask)

data class HostCashBack(
    val earnedCents: Long,
    val expectedCents: Long,
    val capCents: Long,
    val cleaningFeeCents: Long,
    val settlesAt: String,
    val settled: Boolean,
    val bundles: List<ChoreBundle>,
    val refundStatus: String = "",
) {
    val moneyBackName: String = if (cleaningFeeCents > 0) "Cleaning fee" else "Cash back"

    val waiting: List<WaitingTask> = bundles.flatMap { bundle ->
        bundle.tasks.filter(ChoreTask::isWaiting).map { WaitingTask(bundle.label, it) }
    }

    val hasReviewed: Boolean = bundles.any { bundle ->
        bundle.tasks.any { it.status == "approved" || it.status == "rejected" }
    }

    val isUndelivered: Boolean = refundStatus == "pending" || refundStatus == "failed"

    val moneyBackLine: String = when {
        !settled -> "$moneyBackName on track"
        isUndelivered -> "$moneyBackName not yet delivered"
        else -> "$moneyBackName returned"
    }

    val moneyBackCents: Long = if (settled && !isUndelivered) earnedCents else expectedCents

    fun marking(submissionId: String, decision: PhotoDecision): HostCashBack = copy(
        bundles = bundles.map { bundle ->
            bundle.copy(
                tasks = bundle.tasks.map {
                    if (it.submissionId == submissionId) it.copy(status = decision.taskStatus) else it
                },
            )
        },
    )

    fun isReviewOpen(now: Instant = Instant.now()): Boolean {
        val deadline = runCatching { Instant.parse(settlesAt) }.getOrNull() ?: return false
        return !settled && deadline > now
    }
}

fun parseHostCashBack(json: JSONObject): HostCashBack = HostCashBack(
    earnedCents = json.optLong("earned_cents"),
    expectedCents = json.optLong("expected_cents"),
    capCents = json.optLong("cap_cents"),
    cleaningFeeCents = json.optLong("cleaning_fee_cents"),
    settlesAt = json.text("settles_at"),
    settled = json.text("settlement_status") == "settled",
    refundStatus = json.text("cashback_refund"),
    bundles = json.optJSONArray("bundles").objects().map { bundle ->
        ChoreBundle(
            bundle.text("label"),
            bundle.optJSONArray("tasks").objects().map {
                ChoreTask(
                    key = it.text("key"),
                    label = it.text("label"),
                    hint = it.text("hint"),
                    status = it.text("status"),
                    photoUrl = it.text("photo_url").ifEmpty { null },
                    submissionId = it.text("submission_id").ifEmpty { null },
                )
            },
        )
    },
)

private val hostedStatuses = setOf(BookingStatus.Pending, BookingStatus.Confirmed, BookingStatus.Completed)

data class HostDay(val arriving: List<Booking>, val leaving: List<Booking>, val staying: List<Booking>) {
    val isEmpty: Boolean = arriving.isEmpty() && leaving.isEmpty() && staying.isEmpty()
}

data class HostOverview(val listings: List<HostListing>, val bookings: List<Booking>) {
    val requests: List<Booking> =
        bookings.filter { it.status == BookingStatus.Requested }.sortedBy(Booking::startsOn)

    val stays: List<Booking> = bookings.filter { it.status in hostedStatuses }

    fun on(day: LocalDate): HostDay {
        val iso = day.toString()
        return HostDay(
            arriving = stays.filter { it.startsOn == iso },
            leaving = stays.filter { it.endsOn == iso },
            staying = stays.filter { it.startsOn < iso && iso < it.endsOn },
        )
    }

    fun isBusy(day: LocalDate): Boolean {
        val iso = day.toString()
        return stays.any { it.startsOn == iso || it.endsOn == iso }
    }
}
