package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.DateSelection
import com.betterguests.app.data.GuestCounts
import com.betterguests.app.data.MemberSource
import com.betterguests.app.data.Quote
import com.betterguests.app.data.SearchWhen
import com.betterguests.app.data.Stay
import com.betterguests.app.data.StayFilters
import com.betterguests.app.data.StaysSource
import com.betterguests.app.data.destinationNamed
import com.betterguests.app.data.groupByRegion
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

sealed interface Load<out T> {
    data object Loading : Load<Nothing>

    data object Failed : Load<Nothing>

    data class Ready<T>(val value: T) : Load<T>
}

data class SearchCriteria(
    val where: String = "",
    val party: GuestCounts = GuestCounts(),
    val region: String? = null,
    val time: SearchWhen = SearchWhen(),
) {
    val dates: DateSelection = time.chosenDates
    val guests: Int = party.seated
    val isEmpty: Boolean = where.isBlank() && guests == 0 && region == null && time.text.isEmpty()

    fun matches(stay: Stay): Boolean {
        if (region != null && groupByRegion(listOf(stay)).single().title != region) return false
        val wanted = where.trim()
        val placeFits = wanted.isEmpty() ||
            destinationNamed(wanted)?.holds(stay) == true ||
            stay.location.contains(wanted, ignoreCase = true) ||
            stay.title.contains(wanted, ignoreCase = true)
        return placeFits && stay.guests >= guests
    }
}

class ExploreViewModel(private val source: StaysSource) : ViewModel() {
    private val mutableStays = MutableStateFlow<Load<List<Stay>>>(Load.Loading)
    val stays: StateFlow<Load<List<Stay>>> = mutableStays

    val criteria = MutableStateFlow(SearchCriteria())
    val filters = MutableStateFlow(StayFilters())

    fun clearSearch() {
        criteria.value = SearchCriteria()
        filters.value = StayFilters()
    }

    init {
        refresh()
    }

    fun refresh() {
        mutableStays.value = Load.Loading
        viewModelScope.launch {
            mutableStays.value = try {
                Load.Ready(source.stays())
            } catch (_: IOException) {
                Load.Failed
            }
        }
    }
}

data class DatedQuote(val dates: DateSelection, val load: Load<Quote>)

class QuoteViewModel(
    private val source: StaysSource,
    private val id: String,
    private val member: MemberSource? = null,
) : ViewModel() {
    private val mutableQuote = MutableStateFlow<DatedQuote?>(null)
    val quote: StateFlow<DatedQuote?> = mutableQuote
    private var request: Job? = null

    fun choose(dates: DateSelection) {
        val current = mutableQuote.value
        if (current?.dates == dates && current.load != Load.Failed) return
        request?.cancel()
        val start = dates.start
        val end = dates.end
        if (start == null || end == null) {
            mutableQuote.value = null
            return
        }
        mutableQuote.value = DatedQuote(dates, Load.Loading)
        request = viewModelScope.launch {
            val load = try {
                Load.Ready(member?.quote(id, start, end) ?: source.quote(id, start, end))
            } catch (_: IOException) {
                Load.Failed
            }
            mutableQuote.value = DatedQuote(dates, load)
        }
    }
}
