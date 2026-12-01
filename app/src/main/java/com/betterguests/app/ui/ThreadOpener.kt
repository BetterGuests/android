package com.betterguests.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.toastMessage
import com.betterguests.ui.BGErrorToast
import com.betterguests.ui.rememberBGErrorToast
import java.io.IOException
import kotlinx.coroutines.launch

class ThreadOpener(
    val opening: Boolean,
    val aboutBooking: (bookingId: String) -> Unit,
    val aboutListing: (listingId: String) -> Unit,
)

@Composable
fun rememberThreadOpener(member: MemberSource?, onOpened: (conversationId: String) -> Unit): ThreadOpener {
    val scope = rememberCoroutineScope()
    val toast = rememberBGErrorToast()
    val opened by rememberUpdatedState(onOpened)
    var opening by remember { mutableStateOf(false) }
    BGErrorToast(toast)
    fun open(bookingId: String?, listingId: String?) {
        if (member == null || opening) return
        opening = true
        scope.launch {
            try {
                opened(member.openConversation(bookingId, listingId).id)
            } catch (failure: IOException) {
                toast.show(toastMessage(failure))
            } finally {
                opening = false
            }
        }
    }
    return ThreadOpener(opening, { open(it, null) }, { open(null, it) })
}
