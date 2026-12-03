package com.example.jalanterus.feature.convoy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.core.model.PersonalNavigator
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.feature.solo.routeError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConvoyGuidance { FOLLOW_CONVOY, RETURN_TO_CONVOY, OWN_ROUTE }

data class ConvoyUiState(
    val route: SharedRoute? = null,
    val activePurpose: PersonalNavPurpose? = null,
    val guidance: ConvoyGuidance? = null,
    val plannedVersion: Int? = null,
    val hasMyLocation: Boolean = false,
    val starting: Boolean = false,
    val error: String? = null,
) {
    val navigating get() = activePurpose != null && guidance != null
    /** NAV-03: canonical route changed while this phone follows an older plan -> prompt to re-plan. */
    val routeChangedSincePlan get() = navigating && route != null && plannedVersion != route.version
    val canReturnToConvoy get() = route?.polyline != null && hasMyLocation
}

private data class Local(
    val guidance: ConvoyGuidance? = null,
    val plannedVersion: Int? = null,
    val starting: Boolean = false,
    val error: String? = null,
)

/**
 * Renders the canonical route from RoomContext (NAV-02) and drives only this phone's guidance (NAV-03, NAV-04).
 * Never computes, merges, or writes route versions (rule R3).
 */
class ConvoyMapViewModel(
    roomContext: RoomContext,
    private val navigator: PersonalNavigator,
    private val myLocation: StateFlow<LatLng?>,
    roomId: String,
) : ViewModel() {
    private val local = MutableStateFlow(Local())

    val uiState: StateFlow<ConvoyUiState> = combine(
        roomContext.observeRoute(roomId), navigator.activePurpose, myLocation, local,
    ) { route, purpose, me, l ->
        ConvoyUiState(route, purpose, l.guidance.takeIf { purpose != null }, l.plannedVersion, me != null, l.starting, l.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConvoyUiState())

    fun start(guidance: ConvoyGuidance) {
        val route = uiState.value.route ?: return
        val waypoints = when (guidance) {
            ConvoyGuidance.FOLLOW_CONVOY -> RecoveryLogic.convoyWaypoints(route)
            ConvoyGuidance.OWN_ROUTE -> RecoveryLogic.ownRouteWaypoints(route)
            ConvoyGuidance.RETURN_TO_CONVOY -> myLocation.value?.let { RecoveryLogic.returnToConvoyWaypoints(route, it) }
                ?: return local.update { it.copy(error = "Return to Convoy Route needs your location and the route line. Try Use My Own Route.") }
        }
        val purpose = when (guidance) {
            // TODO(contract): PersonalNavPurpose has no "follow convoy" value; following the canonical route reuses RETURN_TO_CONVOY.
            ConvoyGuidance.FOLLOW_CONVOY, ConvoyGuidance.RETURN_TO_CONVOY -> PersonalNavPurpose.RETURN_TO_CONVOY
            ConvoyGuidance.OWN_ROUTE -> PersonalNavPurpose.OWN_ROUTE
        }
        local.update { it.copy(starting = true, error = null) }
        viewModelScope.launch {
            when (val r = navigator.start(purpose, waypoints, route.travelMode)) {
                is CommandResult.Ok -> local.update { Local(guidance, route.version) }
                is CommandResult.Rejected -> local.update {
                    val hint = if (guidance == ConvoyGuidance.RETURN_TO_CONVOY) " You can use My Own Route instead." else ""
                    it.copy(starting = false, error = routeError(r.reason, route.travelMode) + hint)
                }
            }
        }
    }

    /** Re-plan the same choice against the latest canonical version. */
    fun replan() = local.value.guidance?.let(::start)

    fun stop() {
        navigator.stop()
        local.update { Local() }
    }
}
