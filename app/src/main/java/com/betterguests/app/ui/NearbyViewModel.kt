package com.betterguests.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.betterguests.app.data.DrivingRoute
import com.betterguests.app.data.LatLon
import com.betterguests.app.data.ListingReads
import com.betterguests.app.data.NEARBY_MIN_QUERY_LENGTH
import com.betterguests.app.data.NearbyPlace
import com.betterguests.app.data.runCatchingIo
import com.betterguests.app.data.searchNearby
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val SEARCH_DELAY_MS = 300L

data class NearbySearch(
    val text: String = "",
    val results: Load<List<NearbyPlace>>? = null,
    val listOpen: Boolean = false,
    val selected: NearbyPlace? = null,
    val route: DrivingRoute? = null,
) {
    val showsList: Boolean = listOpen && text.trim().length >= NEARBY_MIN_QUERY_LENGTH
    val pins: List<NearbyPlace> = (results as? Load.Ready)?.value.orEmpty()
}

class NearbyViewModel(private val reads: ListingReads, private val listingId: String) : ViewModel() {
    private val mutableSearch = MutableStateFlow(NearbySearch())
    val search: StateFlow<NearbySearch> = mutableSearch

    private val remembered = mutableMapOf<String, List<NearbyPlace>>()
    private var searching: Job? = null
    private var routing: Job? = null

    fun type(text: String, origin: LatLon) {
        routing?.cancel()
        mutableSearch.update { it.copy(text = text, listOpen = true, selected = null, route = null) }
        find(origin, SEARCH_DELAY_MS)
    }

    fun submit(origin: LatLon) {
        mutableSearch.update { it.copy(listOpen = true) }
        find(origin, 0)
    }

    private fun find(origin: LatLon, wait: Long) {
        searching?.cancel()
        val term = mutableSearch.value.text.trim()
        if (term.length < NEARBY_MIN_QUERY_LENGTH) {
            mutableSearch.update { it.copy(results = null) }
            return
        }
        val key = term.lowercase()
        val known = remembered[key]
        if (known != null) {
            mutableSearch.update { it.copy(results = Load.Ready(known)) }
            return
        }
        mutableSearch.update { it.copy(results = Load.Loading) }
        searching = viewModelScope.launch {
            delay(wait)
            val found = runCatchingIo { reads.searchNearby(term, origin, listingId) }
            found.onSuccess { remembered[key] = it }
            mutableSearch.update { it.copy(results = found.fold({ places -> Load.Ready(places) }, { Load.Failed })) }
        }
    }

    fun choose(place: NearbyPlace, origin: LatLon) {
        routing?.cancel()
        val straight = DrivingRoute(listOf(origin, place.at), null)
        mutableSearch.update { it.copy(selected = place, route = straight, listOpen = false) }
        routing = viewModelScope.launch {
            runCatchingIo { reads.drivingRoute(origin, place.at) }.onSuccess { driven ->
                mutableSearch.update { it.copy(route = driven) }
            }
        }
    }

    fun clearRoute() {
        routing?.cancel()
        mutableSearch.update { it.copy(selected = null, route = null) }
    }

    fun clear() {
        searching?.cancel()
        routing?.cancel()
        mutableSearch.value = NearbySearch()
    }

    fun searchAgain() {
        clearRoute()
        mutableSearch.update { it.copy(listOpen = true) }
    }
}
