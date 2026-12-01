package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.BookingReviews
import com.betterguests.app.data.CheckoutEntry
import com.betterguests.app.data.CheckoutStep
import com.betterguests.app.data.CheckoutWindow
import com.betterguests.app.data.GuestCashBack
import com.betterguests.app.data.PhotoDesk
import com.betterguests.app.data.PhotoFiles
import com.betterguests.app.data.PhotoStatus
import com.betterguests.app.data.QueuedPhoto
import com.betterguests.app.data.ScreenMemory
import com.betterguests.app.data.formatCents
import com.betterguests.app.data.leaveStay
import com.betterguests.app.data.photosStep
import com.betterguests.app.data.resumedStep
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.TripStay
import com.betterguests.app.data.checkoutWindow
import com.betterguests.app.data.showsCashBackPhotos
import com.betterguests.app.data.showsCheckout
import com.betterguests.app.data.skippingPhotosLeaves
import com.betterguests.app.data.stepAfterPhotos
import com.betterguests.app.data.toastMessage
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val CHECKED_OUT_NOTICE = "You are checked out."

data class CheckoutPage(val stay: TripStay, val cashBack: GuestCashBack?)

data class CheckoutState(
    val load: Load<CheckoutPage> = Load.Loading,
    val step: CheckoutStep = CheckoutStep.Items,
    val ticked: Set<Int> = emptySet(),
    val leaving: Boolean = false,
    val reviews: Load<BookingReviews> = Load.Loading,
    val problem: String? = null,
    val notice: String? = null,
    val unavailable: Boolean = false,
    val queue: List<String> = emptyList(),
    val photoIndex: Int = 0,
    val cheer: String? = null,
) {
    val currentPhoto: QueuedPhoto?
        get() {
            val key = queue.getOrNull(photoIndex) ?: return null
            val bundles = (load as? Load.Ready)?.value?.cashBack?.bundles.orEmpty()
            return bundles.firstNotNullOfOrNull { bundle ->
                bundle.chores.firstOrNull { it.key == key }?.let { QueuedPhoto(bundle, it) }
            }
        }
}

private const val BUNDLE_CHEER_MS = 2_400L
private const val SAVED_STEP = "checkout_step"
private const val SAVED_TICKS = "checkout_ticked"
private const val SAVED_QUEUE = "checkout_queue"
private const val SAVED_INDEX = "checkout_index"
private const val LIST_BREAK = "\n"

class CheckoutViewModel(
    private val member: MemberSource,
    private val bookingId: String,
    private val memory: ScreenMemory,
    files: PhotoFiles,
    val entry: CheckoutEntry = CheckoutEntry.Checkout,
    private val clock: () -> Instant = Instant::now,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        CheckoutState(
            ticked = saved(SAVED_TICKS).mapNotNull(String::toIntOrNull).toSet(),
            queue = saved(SAVED_QUEUE),
            photoIndex = memory[SAVED_INDEX]?.toIntOrNull() ?: 0,
        ),
    )
    val state: StateFlow<CheckoutState> = mutableState

    val photos = PhotoDesk(memory, files, viewModelScope) { taskKey, photo ->
        member.submitTaskPhoto(bookingId, taskKey, photo)
    }

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(load = Load.Loading) }
        viewModelScope.launch {
            try {
                val stay = member.tripStay(bookingId) ?: throw IOException("No stay for this booking")
                val cashBack = cashBack()
                if (!allows(stay)) {
                    mutableState.update { it.copy(unavailable = true) }
                    return@launch
                }
                open(CheckoutPage(stay, cashBack))
            } catch (_: IOException) {
                mutableState.update { it.copy(load = Load.Failed) }
            }
        }
    }

    private suspend fun allows(stay: TripStay): Boolean = when (entry) {
        CheckoutEntry.Photos -> showsCashBackPhotos(stay)
        CheckoutEntry.Checkout ->
            showsCheckout(stay, if (stay.phase == "completed") reviewsOrNull() else null)
    }

    private fun open(page: CheckoutPage) {
        val saved = CheckoutStep.entries.firstOrNull { it.name == memory[SAVED_STEP] }
        val step = when (entry) {
            CheckoutEntry.Checkout ->
                resumedStep(saved, checkoutWindow(page.stay, clock()), page.cashBack?.sentPhotos ?: 0)
            CheckoutEntry.Photos -> saved ?: openingPhotos(page.cashBack)
        }
        mutableState.update { it.copy(load = Load.Ready(page)) }
        go(step)
    }

    private fun openingPhotos(cashBack: GuestCashBack?): CheckoutStep {
        if (cashBack == null) throw IOException("No cash back for this booking")
        val waiting = cashBack.queue.map { it.chore.key }
        queuePhotos(waiting, 0)
        return photosStep(waiting.size, cashBack.canEarn, cashBack.verified)
    }

    fun refreshCashBack() {
        if (mutableState.value.load !is Load.Ready || photos.state.value.sending) return
        viewModelScope.launch { cashBack()?.let(::show) }
    }

    fun startPhotos() {
        val waiting = (mutableState.value.load as? Load.Ready)?.value?.cashBack?.queue.orEmpty()
        photos.discard()
        queuePhotos(waiting.map { it.chore.key }, 0)
        if (waiting.isEmpty()) afterPhotos() else go(CheckoutStep.Coach)
    }

    fun skipPhotoOffer(onLeave: () -> Unit) {
        val window = window() ?: return
        if (skippingPhotosLeaves(entry, window)) onLeave() else go(CheckoutStep.Leave)
    }

    fun skipPhoto() {
        photos.discard()
        advancePhoto()
    }

    fun sendPhoto() {
        val queued = mutableState.value.currentPhoto ?: return
        photos.send(
            onSent = { draft ->
                markSent(draft.taskKey)
                cashBack()?.let(::show)
                cheerFor(queued.bundle.key)
                advancePhoto()
            },
        )
    }

    private fun advancePhoto() {
        val state = mutableState.value
        if (state.photoIndex + 1 < state.queue.size) {
            queuePhotos(state.queue, state.photoIndex + 1)
        } else {
            afterPhotos()
        }
    }

    private fun afterPhotos() {
        window()?.let { go(stepAfterPhotos(entry, it)) }
    }

    private fun window(): CheckoutWindow? =
        (mutableState.value.load as? Load.Ready)?.value?.let { checkoutWindow(it.stay, clock()) }

    private fun queuePhotos(queue: List<String>, index: Int) {
        keep(SAVED_QUEUE, queue)
        memory[SAVED_INDEX] = index.toString()
        mutableState.update { it.copy(queue = queue, photoIndex = index) }
    }

    private fun markSent(taskKey: String) {
        val cashBack = (mutableState.value.load as? Load.Ready)?.value?.cashBack ?: return
        show(cashBack.marking(taskKey, PhotoStatus.Checking))
    }

    private fun show(cashBack: GuestCashBack) {
        mutableState.update { state ->
            val current = (state.load as? Load.Ready)?.value ?: return@update state
            state.copy(load = Load.Ready(current.copy(cashBack = cashBack)))
        }
    }

    private fun cheerFor(bundleKey: String) {
        val bundle = (mutableState.value.load as? Load.Ready)?.value?.cashBack?.bundles
            ?.firstOrNull { it.key == bundleKey && it.isOnTrack } ?: return
        val cheer = "${bundle.label} done · +${formatCents(bundle.amountCents)} on track"
        mutableState.update { it.copy(cheer = cheer) }
        viewModelScope.launch {
            delay(BUNDLE_CHEER_MS)
            mutableState.update { if (it.cheer == cheer) it.copy(cheer = null) else it }
        }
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
        val offers = (mutableState.value.load as? Load.Ready)?.value?.cashBack?.offersPhotos == true
        go(if (offers) CheckoutStep.Offer else CheckoutStep.Leave)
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

    private suspend fun cashBack(): GuestCashBack? = try {
        member.guestCashBack(bookingId)
    } catch (_: IOException) {
        null
    }

    private suspend fun reviewsOrNull(): BookingReviews? = try {
        member.bookingReviews(bookingId)
    } catch (_: IOException) {
        null
    }
}
