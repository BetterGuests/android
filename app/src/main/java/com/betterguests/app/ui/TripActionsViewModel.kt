package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.Booking
import com.betterguests.app.data.CancellationOptions
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.REQUEST_CANCELLED
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.toastMessage
import java.io.IOException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val CHECKED_IN_NOTICE = "You are checked in."

sealed interface TripConfirm {
    data object Withdraw : TripConfirm

    data class CancelBooking(val terms: CancellationOptions) : TripConfirm
}

data class TripActionState(
    val confirm: TripConfirm? = null,
    val busy: Boolean = false,
    val problem: String? = null,
    val notice: String? = null,
)

class TripActionsViewModel(private val member: MemberSource) : ViewModel() {
    private val mutableState = MutableStateFlow(TripActionState())
    val state: StateFlow<TripActionState> = mutableState

    fun askToWithdraw() {
        mutableState.update { it.copy(confirm = TripConfirm.Withdraw) }
    }

    fun askToCancel(terms: CancellationOptions) {
        mutableState.update { it.copy(confirm = TripConfirm.CancelBooking(terms)) }
    }

    fun keep() {
        mutableState.update { it.copy(confirm = null) }
    }

    fun checkIn(bookingId: String, onCheckedIn: (TripStay) -> Unit, onSettled: () -> Unit) {
        act(onSettled) {
            onCheckedIn(member.checkIn(bookingId))
            CHECKED_IN_NOTICE
        }
    }

    fun withdraw(bookingId: String, onCancelled: (Booking) -> Unit) {
        mutableState.update { it.copy(confirm = null) }
        act {
            val booking = member.cancelRequest(bookingId)
            onCancelled(booking)
            REQUEST_CANCELLED
        }
    }

    fun cancel(bookingId: String, terms: CancellationOptions, onSettled: () -> Unit) {
        act(onSettled) { member.cancelStay(bookingId, terms.refundCents).cancelledNotice }
    }

    private fun act(onSettled: () -> Unit = {}, request: suspend () -> String) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    val notice = request()
                    mutableState.update { it.copy(confirm = null, notice = notice) }
                } catch (failure: IOException) {
                    mutableState.update { it.copy(confirm = null, problem = toastMessage(failure)) }
                }
                onSettled()
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }

    fun noticeShown() {
        mutableState.update { it.copy(notice = null) }
    }
}
