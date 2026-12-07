package com.betterguests.app.data

import org.json.JSONObject

const val REPORT_DETAILS_MAX = 4000
const val ALREADY_REPORTED = "You already reported this. We are looking into it."

enum class ReportReason(val wire: String, val label: String) {
    Inaccurate("inaccurate", "The listing is not accurate"),
    NotReal("not_real", "This place is not real"),
    Scam("scam", "It looks like a scam"),
    Unsafe("unsafe", "It feels unsafe"),
    OffPlatformPayment("off_platform_payment", "Asked to pay outside Better Guests"),
    Harassment("harassment", "Harassment or abuse"),
    Discrimination("discrimination", "Discrimination"),
    PropertyDamage("property_damage", "Damage to the property"),
    Other("other", "Something else"),
}

/** The same reasons the server accepts for each target. */
enum class ReportTarget(val wire: String, val title: String, val reasons: List<ReportReason>) {
    Listing(
        "listing",
        "Report this listing",
        listOf(ReportReason.Inaccurate, ReportReason.NotReal, ReportReason.Scam, ReportReason.Other),
    ),
    Host(
        "host",
        "Report this host",
        listOf(
            ReportReason.Scam,
            ReportReason.OffPlatformPayment,
            ReportReason.Harassment,
            ReportReason.Discrimination,
            ReportReason.Unsafe,
            ReportReason.Other,
        ),
    ),
    Guest(
        "guest",
        "Report this guest",
        listOf(
            ReportReason.PropertyDamage,
            ReportReason.Scam,
            ReportReason.OffPlatformPayment,
            ReportReason.Harassment,
            ReportReason.Discrimination,
            ReportReason.Unsafe,
            ReportReason.Other,
        ),
    ),
}

/** What is being reported. The server wants exactly one anchor id for the subject. */
sealed interface ReportSubject {
    val target: ReportTarget

    data class OfListing(val id: String) : ReportSubject {
        override val target = ReportTarget.Listing
    }

    data class OfConversation(val id: String, override val target: ReportTarget) : ReportSubject

    data class OfBooking(val id: String, override val target: ReportTarget) : ReportSubject
}

class ReportRequest(val subject: ReportSubject, val reason: ReportReason, details: String) {
    val details: String = details.trim().take(REPORT_DETAILS_MAX)

    val canSend: Boolean get() = this.details.isNotEmpty()

    fun toJson(): JSONObject = JSONObject()
        .put("target", subject.target.wire)
        .put("reason", reason.wire)
        .put("details", details)
        .apply {
            when (subject) {
                is ReportSubject.OfListing -> put("listing_id", subject.id)
                is ReportSubject.OfConversation -> put("conversation_id", subject.id)
                is ReportSubject.OfBooking -> put("booking_id", subject.id)
            }
        }
}

/** The target for reporting the other person in a conversation. */
fun Conversation.reportTarget(): ReportTarget = if (isHost) ReportTarget.Guest else ReportTarget.Host
