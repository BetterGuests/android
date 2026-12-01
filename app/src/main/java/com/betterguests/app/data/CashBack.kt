package com.betterguests.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONObject

private const val CAP_PERCENT = 25

enum class PhotoStatus { Todo, Checking, Approved, Rejected }

data class GuestChore(
    val status: PhotoStatus,
    val shareCents: Long,
    val key: String = "",
    val label: String = "",
    val hint: String = "",
    val note: String = "",
) {
    val onTrack: Boolean = status == PhotoStatus.Checking || status == PhotoStatus.Approved
}

data class GuestBundle(val key: String, val label: String, val amountCents: Long, val chores: List<GuestChore>) {
    val onTrackCents: Long
        get() = when {
            chores.isEmpty() -> 0
            chores.all { it.shareCents > 0 } -> chores.filter { it.onTrack }.sumOf { it.shareCents }
            else -> amountCents * chores.count { it.onTrack } / chores.size
        }

    val isDone: Boolean get() = chores.all { it.status == PhotoStatus.Approved }

    val isOnTrack: Boolean get() = chores.all { it.onTrack }

    val status: PhotoStatus
        get() = when {
            isDone -> PhotoStatus.Approved
            chores.any { it.status == PhotoStatus.Rejected } -> PhotoStatus.Rejected
            chores.any { it.status == PhotoStatus.Checking } -> PhotoStatus.Checking
            else -> PhotoStatus.Todo
        }

    val line: String
        get() = when (status) {
            PhotoStatus.Approved -> "Accepted by your host"
            PhotoStatus.Rejected -> "Your host did not accept a photo"
            else -> "${chores.count { it.status != PhotoStatus.Todo }} of ${chores.size} sent"
        }

    val rejectedNotes: List<String>
        get() = chores.filter { it.status == PhotoStatus.Rejected && it.note.isNotEmpty() }
            .map { "${it.label}: ${it.note}" }
}

data class QueuedPhoto(val bundle: GuestBundle, val chore: GuestChore)

enum class PhotoWindow { Before, Open, Closed }

data class GuestCashBack(
    val verified: Boolean,
    val canEarn: Boolean,
    val earnedCents: Long,
    val expectedCents: Long,
    val capCents: Long,
    val cleaningFeeCents: Long,
    val settlement: String,
    val refund: RefundState,
    val bundles: List<GuestBundle>,
    val photosOpenAt: String = "",
    val photosCloseAt: String = "",
) {
    private val chores = bundles.flatMap { it.chores }
    private val offeredCents = bundles.sumOf { it.amountCents }

    val maxBackCents: Long = minOf(offeredCents, capCents)
    val totalPhotos: Int = chores.size
    val sentPhotos: Int = chores.count { it.status != PhotoStatus.Todo }
    val photosToTake: Int = totalPhotos - sentPhotos
    val offersPhotos: Boolean = photosToTake > 0 && (canEarn || !verified)
    val backName: String = if (cleaningFeeCents > 0) "Cleaning fee back" else "Cash back"
    val onTrackCents: Long =
        if (cleaningFeeCents > 0) expectedCents else minOf(bundles.sumOf { it.onTrackCents }, capCents)
    val approved: Boolean =
        chores.any { it.onTrack } && chores.filter { it.onTrack }.all { it.status == PhotoStatus.Approved }
    private val undelivered: Boolean = refund == RefundState.Pending || refund == RefundState.Failed
    val paidOut: Boolean = !undelivered && (earnedCents > 0 || settlement == "settled")
    val finalCents: Long = if (paidOut) earnedCents else onTrackCents

    val queue: List<QueuedPhoto> = bundles.flatMap { bundle ->
        bundle.chores.filter { it.status == PhotoStatus.Todo }.map { QueuedPhoto(bundle, it) }
    }

    val capNote: String = if (maxBackCents >= offeredCents) {
        ""
    } else {
        "Bundles add up to ${formatCents(offeredCents)}. For this stay you can get " +
            "${formatCents(maxBackCents)} back, $CAP_PERCENT% of what you pay."
    }

    val headline: String
        get() {
            val amount = formatCents(finalCents)
            return when {
                refund == RefundState.Failed -> "$amount did not reach your card."
                paidOut -> "$amount back."
                approved || refund == RefundState.Pending -> "$amount on the way."
                else -> "$amount waiting on your host."
            }
        }

    private val undeliveredNote: String
        get() {
            val name = backName.lowercase()
            return when {
                refund == RefundState.Failed ->
                    "Your $name did not reach your card. Our team has to send it another way."
                refund == RefundState.Pending && settlement == "settled" -> "Your $name is being sent to your card."
                else -> ""
            }
        }

    val deliveryLine: String
        get() = undeliveredNote.ifEmpty {
            if (paidOut) {
                "It was sent to your card."
            } else {
                "Back on your card after your host’s 72-hour photo review."
            }
        }

    fun photoWindow(now: Instant): PhotoWindow {
        val opens = momentOf(photosOpenAt)
        val closes = momentOf(photosCloseAt)
        return when {
            opens != null && now.isBefore(opens) -> PhotoWindow.Before
            closes != null && now.isBefore(closes) -> PhotoWindow.Open
            else -> PhotoWindow.Closed
        }
    }

    fun photosNote(now: Instant, zone: ZoneId = ZoneId.systemDefault()): String {
        val window = photoWindow(now)
        return when {
            window == PhotoWindow.Before -> "Photos open ${formatWhen(photosOpenAt, zone)}."
            window == PhotoWindow.Closed -> "The photo window for this stay has closed."
            queue.isNotEmpty() -> "Send the rest by ${formatWhen(photosCloseAt, zone)}."
            else -> ""
        }
    }

    fun marking(taskKey: String, status: PhotoStatus): GuestCashBack = copy(
        bundles = bundles.map { bundle ->
            bundle.copy(chores = bundle.chores.map { if (it.key == taskKey) it.copy(status = status) else it })
        },
    )
}

private val whenFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

fun formatWhen(iso: String, zone: ZoneId = ZoneId.systemDefault()): String =
    momentOf(iso)?.let { whenFormat.format(it.atZone(zone)) }.orEmpty()

private fun photoStatus(key: String): PhotoStatus = when (key) {
    "checking" -> PhotoStatus.Checking
    "approved" -> PhotoStatus.Approved
    "rejected", "retake" -> PhotoStatus.Rejected
    else -> PhotoStatus.Todo
}

private fun parseGuestChore(json: JSONObject) = GuestChore(
    status = photoStatus(json.text("status")),
    shareCents = json.optLong("share_cents"),
    key = json.text("key"),
    label = json.text("label"),
    hint = json.text("hint"),
    note = json.text("note"),
)

fun parseGuestCashBack(json: JSONObject): GuestCashBack = GuestCashBack(
    verified = json.optBoolean("verified"),
    canEarn = json.optBoolean("can_earn"),
    earnedCents = json.optLong("earned_cents"),
    expectedCents = json.optLong("expected_cents"),
    capCents = json.optLong("cap_cents"),
    cleaningFeeCents = json.optLong("cleaning_fee_cents"),
    settlement = json.text("settlement_status"),
    refund = RefundState.entries.firstOrNull { it.name.equals(json.text("cashback_refund"), ignoreCase = true) }
        ?: RefundState.None,
    bundles = json.optJSONArray("bundles").objects().map { bundle ->
        GuestBundle(
            bundle.text("key"),
            bundle.text("label"),
            bundle.optLong("amount_cents"),
            bundle.optJSONArray("tasks").objects().map(::parseGuestChore),
        )
    },
    photosOpenAt = json.text("photos_open_at"),
    photosCloseAt = json.text("photos_close_at"),
)
