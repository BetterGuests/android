package com.betterguests.app.data

import java.util.Base64
import org.json.JSONObject

const val FEEDBACK_MESSAGE_MAX = 4000
const val FEEDBACK_SCREENSHOT_MAX_BYTES = 2 shl 20
const val FEEDBACK_PAGE_MAX = 300

enum class FeedbackKind(val label: String, val prompt: String) {
    Bug("Report a bug", "What went wrong?"),
    Idea("Share an idea", "What is your idea?"),
}

enum class FeedbackStep(val wire: String, val label: String) {
    General("general", "Something else"),
    Booking("booking", "Booking a stay"),
    HostApproval("host_approval", "Host approval"),
    Arrival("arrival", "Arriving"),
    Checkout("checkout", "Checking out"),
    Reviews("reviews", "Reviews"),
    Payout("payout", "Payouts"),
}

class FeedbackRequest(
    val kind: FeedbackKind,
    val step: FeedbackStep,
    message: String,
    page: String,
    val screenshot: ByteArray?,
) {
    val message: String = message.trim().take(FEEDBACK_MESSAGE_MAX)
    val page: String = page.take(FEEDBACK_PAGE_MAX)

    val canSend: Boolean get() = this.message.isNotEmpty()

    /** The server reads the screenshot as base64 bytes. */
    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind.name.lowercase())
        .put("step", step.wire)
        .put("message", message)
        .put("platform", "android")
        .put("page", page)
        .apply { screenshot?.let { put("screenshot", Base64.getEncoder().encodeToString(it)) } }
}
