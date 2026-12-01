package com.betterguests.app.data

const val TYPING_VISIBLE_MS = 6_000L
const val TYPING_PING_MS = 3_000L

enum class TypingSignal { Typing, Idle }

class TypingPinger {
    private var lastPingAt: Long? = null
    private var showing = false

    fun next(draft: String, now: Long): TypingSignal? {
        if (draft.isBlank()) return stop()
        val last = lastPingAt
        if (last != null && now - last < TYPING_PING_MS) return null
        lastPingAt = now
        showing = true
        return TypingSignal.Typing
    }

    fun stop(): TypingSignal? {
        val wasShowing = showing
        reset()
        return TypingSignal.Idle.takeIf { wasShowing }
    }

    fun reset() {
        lastPingAt = null
        showing = false
    }
}
