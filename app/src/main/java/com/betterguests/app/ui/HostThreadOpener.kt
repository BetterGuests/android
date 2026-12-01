package com.betterguests.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.betterguests.app.data.MESSAGES_FAILED
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.ThreadLookup
import com.betterguests.app.data.findThread
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.rememberBGErrorToast
import kotlinx.coroutines.launch

class HostThreadOpener(val opening: Boolean, val open: (bookingId: String) -> Unit)

@Composable
fun rememberHostThreadOpener(
    member: MemberSource,
    onFound: (conversationId: String) -> Unit,
    onMissing: () -> Unit,
): HostThreadOpener {
    val scope = rememberCoroutineScope()
    val toast = rememberBGErrorToast()
    var opening by remember { mutableStateOf(false) }
    BGErrorToast(toast)
    return HostThreadOpener(opening) { bookingId ->
        if (!opening) {
            opening = true
            scope.launch {
                try {
                    when (val lookup = findThread(member, bookingId)) {
                        is ThreadLookup.Found -> onFound(lookup.conversationId)
                        ThreadLookup.Missing -> onMissing()
                        ThreadLookup.Failed -> toast.show(MESSAGES_FAILED)
                    }
                } finally {
                    opening = false
                }
            }
        }
    }
}
