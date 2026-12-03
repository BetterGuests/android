package com.betterguests.app.data

interface ScreenMemory {
    operator fun get(key: String): String?

    operator fun set(key: String, value: String?)
}
