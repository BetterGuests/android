package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.BookingReviews
import com.betterguests.app.data.CheckoutStep
import com.betterguests.app.data.CheckoutWindow
import com.betterguests.app.data.ScreenMemory
import com.betterguests.app.data.leaveStay
import com.betterguests.app.data.resumedStep
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.checkoutWindow
import com.betterguests.app.data.showsCheckout
import com.betterguests.app.data.toastMessage
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val CHECKED_OUT_NOTICE = "You are checked out."

data class CheckoutPage(val stay: TripStay)

data class CheckoutState(
    val load: Load<CheckoutPage> = Load.Loading,
    val step: CheckoutStep = CheckoutStep.Items,
    val ticked: Set<Int> = emptySet(),
    val leaving: Boolean = false,
    val reviews: Load<BookingReviews> = Load.Loading,
    val problem: String? = null,
    val notice: String? = null,
    val unavailable: Boolean = false,
)

private const val SAVED_STEP = "checkout_step"
private const val SAVED_TICKS = "checkout_ticked"
private const val LIST_BREAK = "\n"

class CheckoutViewModel(
    private val member: MemberSource,
    private val bookingId: String,
    private val memory: ScreenMemory,
    private val clock: () -> Instant = Instant::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        CheckoutState(
            ticked = saved(SAVED_TICKS).mapNotNull(String::toIntOrNull).toSet(),
        ),
    )
    val state: StateFlow<CheckoutState> = mutableState

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = Load.Loading) }
        viewModelScope.launch {
            try {
                val stay = member.tripStay(bookingId) ?: throw IOException("No stay for this booking")
                if (!allows(stay)) {
                    mutableState.update { it.copy(unavailable = true) }
                    return@launch
                }
                open(CheckoutPage(stay))
            } catch (_: IOException) {
                mutableState.update { it.copy(load = Load.Failed) }
            }
        }
    }

    private suspend fun allows(stay: TripStay): Boolean =
        showsCheckout(stay, if (stay.phase == "completed") reviewsOrNull() else null)

    private fun open(page: CheckoutPage) {
        val saved = CheckoutStep.entries.firstOrNull { it.name == memory[SAVED_STEP] }
        val step = resumedStep(saved, checkoutWindow(page.stay, clock()))
        mutableState.update { it.copy(load = Load.Ready(page)) }
        go(step)
    }

    private fun saved(key: String): List<String> =
        memory[key]?.split(LIST_BREAK)?.filter(String::isNotEmpty).orEmpty()

    private fun keep(key: String, values: Collection<String>) {
        memory[key] = values.joinToString(LIST_BREAK)
    }

    fun tick(index: Int) {
        mutableState.update {
            it.copy(ticked = if (index in it.ticked) it.ticked - index else it.ticked + index)
        }
        keep(SAVED_TICKS, mutableState.value.ticked.map(Int::toString))
    }

    fun afterChecklist() {
        go(CheckoutStep.Leave)
    }

    fun go(step: CheckoutStep) {
        memory[SAVED_STEP] = step.name
        mutableState.update { it.copy(step = step) }
        if (step == CheckoutStep.Review) loadReviews()
    }

    fun checkOut() {
        val page = (mutableState.value.load as? Load.Ready)?.value ?: return
        if (mutableState.value.leaving) return
        if (checkoutWindow(page.stay, clock()) == CheckoutWindow.Done) {
            go(CheckoutStep.Review)
            return
        }
        mutableState.update { it.copy(leaving = true) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    val left = leaveStay(member, bookingId, page.stay.phase)
                    mutableState.update { state ->
                        val current = (state.load as? Load.Ready)?.value ?: page
                        state.copy(load = Load.Ready(current.copy(stay = left)), notice = CHECKED_OUT_NOTICE)
                    }
                    go(CheckoutStep.Review)
                } catch (failure: IOException) {
                    mutableState.update { it.copy(problem = toastMessage(failure)) }
                } finally {
                    mutableState.update { it.copy(leaving = false) }
                }
            }
        }
    }

    fun loadReviews() {
        mutableState.update { it.copy(reviews = Load.Loading) }
        viewModelScope.launch {
            try {
                val reviews = member.bookingReviews(bookingId)
                mutableState.update { it.copy(reviews = Load.Ready(reviews)) }
                if (reviews.hasMine) go(CheckoutStep.Done)
            } catch (_: IOException) {
                mutableState.update { it.copy(reviews = Load.Failed) }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }

    fun noticeShown() {
        mutableState.update { it.copy(notice = null) }
    }

    private suspend fun reviewsOrNull(): BookingReviews? = try {
        member.bookingReviews(bookingId)
    } catch (_: IOException) {
        null
    }
}
