package com.example.jalanterus.feature.solo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.core.model.PersonalNavigator
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.data.place.PlaceSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SoloNavUiState(
    val query: String = "",
    val searching: Boolean = false,
    val results: List<Place> = emptyList(),
    val destination: Place? = null,
    val stops: List<Place> = emptyList(),
    val travelMode: TravelMode = TravelMode.DRIVE,
    val starting: Boolean = false,
    val navigating: Boolean = false,
    val error: String? = null,
)

/** NAV-01 Solo navigation: device-only, no room, no backend (rule R1). */
class SoloNavViewModel(
    private val navigator: PersonalNavigator,
    private val placeSearch: PlaceSearch,
) : ViewModel() {
    private val state = MutableStateFlow(SoloNavUiState())

    val uiState: StateFlow<SoloNavUiState> = combine(state, navigator.activePurpose) { s, purpose ->
        s.copy(navigating = purpose == PersonalNavPurpose.SOLO)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoloNavUiState())

    fun onQueryChange(q: String) = state.update { it.copy(query = q) }

    fun search() {
        val q = state.value.query.trim().ifEmpty { return }
        state.update { it.copy(searching = true, error = null) }
        viewModelScope.launch {
            when (val r = placeSearch.search(q)) {
                is CommandResult.Ok -> state.update {
                    it.copy(searching = false, results = r.value, error = if (r.value.isEmpty()) "No places found for \"$q\"." else null)
                }
                is CommandResult.Rejected -> state.update { it.copy(searching = false, error = searchError(r)) }
            }
        }
    }

    fun setDestination(p: Place) = state.update { it.copy(destination = p, results = emptyList(), query = "") }
    fun addStop(p: Place) = state.update { it.copy(stops = it.stops + p, results = emptyList(), query = "") }
    fun removeStop(index: Int) = state.update { it.copy(stops = it.stops.filterIndexed { i, _ -> i != index }) }
    fun setTravelMode(m: TravelMode) = state.update { it.copy(travelMode = m) }
    fun clearPlan() = state.update { SoloNavUiState() }

    fun start() {
        val s = state.value
        val destination = s.destination ?: return
        state.update { it.copy(starting = true, error = null) }
        viewModelScope.launch {
            // Stops in the order the user added them, then the destination.
            val waypoints = s.stops.map { it.position } + destination.position
            val r = navigator.start(PersonalNavPurpose.SOLO, waypoints, s.travelMode)
            // On failure the destination and stops are kept so the user can edit or retry.
            state.update { it.copy(starting = false, error = (r as? CommandResult.Rejected)?.let { e -> routeError(e.reason, s.travelMode) }) }
        }
    }

    fun stop() = navigator.stop()

    private fun searchError(r: CommandResult.Rejected) = when (r.reason) {
        "MISSING_API_KEY" -> "Search unavailable: MAPS_API_KEY is empty in local.properties."
        else -> "Search failed (${r.reason}). ${r.message.orEmpty()} Check the network and that Places API (New) is enabled."
    }
}

/** Plain-text reason for a failed route request (UX-01: outcomes are shown as text). */
fun routeError(reason: String, mode: TravelMode): String = when (reason) {
    "NO_ROUTE_FOUND" -> if (mode == TravelMode.TWO_WHEELER) "No motorcycle route found. Two-wheeler routing may be unsupported here; try Car." else "No route found. Edit the stops or try again."
    // The Navigation SDK also reports a refused API key as NETWORK_ERROR.
    "NETWORK_ERROR" -> "Route request failed (NETWORK_ERROR). Check the connection, and that the Navigation SDK is enabled for your API key."
    "LOCATION_UNKNOWN", "LOCATION_DISABLED" -> "Your location is unknown. Turn on location (or set one in the emulator) and retry."
    "NAVIGATOR_NOT_READY" -> "Navigation is not ready yet. Allow location and accept the terms on the map first."
    "QUOTA_CHECK_FAILED" -> "Google rejected the request (quota or API key). Check the key's Navigation SDK access."
    else -> "Could not start navigation ($reason). Retry."
}
