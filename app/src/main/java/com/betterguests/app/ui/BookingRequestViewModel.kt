package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.ApiException
import com.betterguests.app.data.Booking
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.toastMessage
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BookingRequestState(val sending: Boolean = false, val problem: String? = null)

private fun refusalToast(failure: IOException): String {
    val refusal = failure as? ApiException
    val status = refusal?.status ?: return toastMessage(failure)
    val explained = status in HttpURLConnection.HTTP_BAD_REQUEST until HttpURLConnection.HTTP_INTERNAL_ERROR &&
        status != HttpURLConnection.HTTP_UNAUTHORIZED && !refusal.message.isNullOrEmpty()
    return if (explained) refusal.message.orEmpty() else toastMessage(failure)
}

class BookingRequestViewModel(private val member: MemberSource?) : ViewModel() {
    private val mutableState = MutableStateFlow(BookingRequestState())
    val state: StateFlow<BookingRequestState> = mutableState

    fun send(listingId: String, dates: DateSelection, totalCents: Long?, onSent: (Booking) -> Unit) {
        val source = member ?: return
        val start = dates.start ?: return
        val end = dates.end ?: return
        if (mutableState.value.sending) return
        mutableState.update { it.copy(sending = true) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    onSent(source.requestBooking(listingId, start, end, totalCents))
                } catch (failure: IOException) {
                    mutableState.update { it.copy(problem = refusalToast(failure)) }
                } finally {
                    mutableState.update { it.copy(sending = false) }
                }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }
}
