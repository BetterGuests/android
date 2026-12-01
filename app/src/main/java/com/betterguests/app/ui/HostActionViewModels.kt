package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.Booking
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.PhotoDecision
import com.betterguests.app.data.PhotoOutcome
import com.betterguests.app.data.RequestOutcome
import com.betterguests.app.data.Verdict
import com.betterguests.app.data.answerRequest
import com.betterguests.app.data.sendPhotoReview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Answering(val bookingId: String, val verdict: Verdict)

data class DecisionState(
    val busy: Answering? = null,
    val refusal: String? = null,
    val idLapsed: Boolean = false,
    val notice: String? = null,
    val skipped: List<String> = emptyList(),
)

class DecisionViewModel(private val member: MemberSource) : ViewModel() {
    private val mutableState = MutableStateFlow(DecisionState())
    val state: StateFlow<DecisionState> = mutableState

    fun answer(request: Booking, verdict: Verdict, reason: String = "", onSettled: (Booking?) -> Unit) {
        if (mutableState.value.busy != null) return
        mutableState.update { it.copy(busy = Answering(request.id, verdict), refusal = null) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                val outcome = answerRequest(member, request, verdict, reason)
                mutableState.update {
                    when (outcome) {
                        is RequestOutcome.Decided -> it.copy(notice = outcome.notice, idLapsed = false)
                        RequestOutcome.IdRequired -> it.copy(idLapsed = true)
                        is RequestOutcome.Refused -> it.copy(refusal = outcome.explanation)
                    }
                }
                onSettled((outcome as? RequestOutcome.Decided)?.booking)
                mutableState.update { it.copy(busy = null) }
            }
        }
    }

    fun skip(bookingId: String) {
        mutableState.update { it.copy(skipped = it.skipped - bookingId + bookingId) }
    }

    fun noticeShown() {
        mutableState.update { it.copy(notice = null) }
    }

    fun refusalShown() {
        mutableState.update { it.copy(refusal = null) }
    }
}

data class ReviewResult(val label: String, val text: String)

data class PhotoReviewState(
    val busyId: String? = null,
    val problem: String? = null,
    val result: ReviewResult? = null,
)

class PhotoReviewViewModel(private val member: MemberSource) : ViewModel() {
    private val mutableState = MutableStateFlow(PhotoReviewState())
    val state: StateFlow<PhotoReviewState> = mutableState

    fun review(
        submissionId: String,
        label: String,
        decision: PhotoDecision,
        note: String,
        isCleaningFee: Boolean,
        onSettled: (reviewed: Boolean) -> Unit,
    ) {
        if (mutableState.value.busyId != null) return
        mutableState.update { it.copy(busyId = submissionId, problem = null) }
        viewModelScope.launch {
            withContext(NonCancellable) {
                val outcome = sendPhotoReview(member, submissionId, decision, note, isCleaningFee)
                mutableState.update {
                    when (outcome) {
                        is PhotoOutcome.Reviewed -> it.copy(result = ReviewResult(label, outcome.explanation))
                        is PhotoOutcome.Refused -> it.copy(problem = outcome.explanation)
                    }
                }
                onSettled(outcome is PhotoOutcome.Reviewed)
                mutableState.update { it.copy(busyId = null) }
            }
        }
    }

    fun problemShown() {
        mutableState.update { it.copy(problem = null) }
    }

    fun dismissResult() {
        mutableState.update { it.copy(result = null) }
    }
}
