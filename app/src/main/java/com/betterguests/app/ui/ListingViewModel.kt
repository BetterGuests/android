package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.BookedRange
import com.betterguests.app.data.ListingReads
import com.betterguests.app.data.ListingReviews
import com.betterguests.app.data.ListingReviewSummary
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.runCatchingIo
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ListingExtras(
    val reviews: Load<ListingReviews> = Load.Loading,
    val summary: ListingReviewSummary? = null,
    val booked: List<BookedRange>? = null,
    val bookedSettled: Boolean = false,
)

class ListingViewModel(
    private val source: StaysSource,
    private val reads: ListingReads,
    private val id: String,
) : ViewModel() {
    private val mutableStay = MutableStateFlow<Load<Stay?>>(Load.Loading)
    val stay: StateFlow<Load<Stay?>> = mutableStay

    private val mutableExtras = MutableStateFlow(ListingExtras())
    val extras: StateFlow<ListingExtras> = mutableExtras

    private var request: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        request?.cancel()
        mutableStay.value = Load.Loading
        mutableExtras.value = ListingExtras()
        request = viewModelScope.launch {
            val found = try {
                source.stay(id)
            } catch (_: IOException) {
                mutableStay.value = Load.Failed
                return@launch
            }
            if (found != null) {
                launch {
                    val reviews = runCatchingIo { reads.listingReviews(id) }
                        .fold({ Load.Ready(it) }, { Load.Failed })
                    mutableExtras.update { it.copy(reviews = reviews) }
                }
                launch {
                    runCatchingIo { reads.reviewSummary(id) }.onSuccess { summary ->
                        mutableExtras.update { it.copy(summary = summary) }
                    }
                }
                launch {
                    val booked = runCatchingIo { source.bookedDates(id) }.getOrNull()
                    mutableExtras.update { it.copy(booked = booked, bookedSettled = true) }
                }
            }
            mutableStay.value = Load.Ready(found)
        }
    }
}
