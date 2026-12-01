package com.betterguests.app.ui

import androidx.lifecycle.SavedStateHandle
import com.betterguests.app.data.ScreenMemory

class SavedStateMemory(private val handle: SavedStateHandle) : ScreenMemory {
    override fun get(key: String): String? = handle.get<String>(key)

    override fun set(key: String, value: String?) {
        if (value == null) handle.remove<String>(key) else handle[key] = value
    }
}
