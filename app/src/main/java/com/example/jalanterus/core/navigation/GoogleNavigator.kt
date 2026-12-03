package com.example.jalanterus.core.navigation

import android.app.Activity
import android.app.Application
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.core.model.PersonalNavigator
import com.example.jalanterus.core.model.TravelMode
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.Waypoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.google.android.gms.maps.model.LatLng as GmsLatLng

sealed interface NavigatorState {
    data object NotStarted : NavigatorState
    data object Starting : NavigatorState
    data object Ready : NavigatorState
    data class Failed(val reason: String) : NavigatorState
}

/**
 * Real device-local guidance through the Google Navigation SDK (NAV-01, NAV-03, NAV-04).
 * Holds no RoomContext and has no route-write method: personal routes can never reach the convoy route.
 */
class GoogleNavigator(private val app: Application) : PersonalNavigator {
    private var navigator: Navigator? = null

    private val _state = MutableStateFlow<NavigatorState>(NavigatorState.NotStarted)
    val state: StateFlow<NavigatorState> = _state.asStateFlow()

    private val _activePurpose = MutableStateFlow<PersonalNavPurpose?>(null)
    override val activePurpose: StateFlow<PersonalNavPurpose?> = _activePurpose.asStateFlow()

    /** Remaining seconds to the final destination on this phone (labelled "Your ETA", U-18). */
    private val _deviceEtaSec = MutableStateFlow<Int?>(null)
    val deviceEtaSec: StateFlow<Int?> = _deviceEtaSec.asStateFlow()

    private val _myLocation = MutableStateFlow<LatLng?>(null)
    val myLocation: StateFlow<LatLng?> = _myLocation.asStateFlow()

    private val _simulating = MutableStateFlow(false)
    val simulating: StateFlow<Boolean> = _simulating.asStateFlow()

    /** Shows the Navigation SDK terms if needed, then obtains the navigator. Call only after location permission is granted. */
    fun attach(activity: Activity) {
        if (_state.value == NavigatorState.Starting || _state.value == NavigatorState.Ready) return
        _state.value = NavigatorState.Starting
        if (NavigationApi.areTermsAccepted(app)) {
            requestNavigator(activity)
        } else {
            NavigationApi.showTermsAndConditionsDialog(activity, "JalanTerus") { accepted ->
                if (accepted) requestNavigator(activity) else _state.value = NavigatorState.Failed("TERMS_NOT_ACCEPTED")
            }
        }
    }

    private fun requestNavigator(activity: Activity) {
        NavigationApi.getNavigator(activity, object : NavigationApi.NavigatorListener {
            override fun onNavigatorReady(nav: Navigator) {
                navigator = nav
                nav.addArrivalListener { event ->
                    if (event.isFinalDestination) stop() else nav.continueToNextDestination()
                }
                nav.addRemainingTimeOrDistanceChangedListener(30, 100) {
                    _deviceEtaSec.value = nav.currentTimeAndDistance?.seconds
                }
                NavigationApi.getRoadSnappedLocationProvider(app)?.addLocationListener { loc ->
                    _myLocation.value = LatLng(loc.latitude, loc.longitude)
                }
                _state.value = NavigatorState.Ready
            }

            override fun onError(errorCode: Int) {
                _state.value = NavigatorState.Failed(
                    when (errorCode) {
                        NavigationApi.ErrorCode.NOT_AUTHORIZED -> "NOT_AUTHORIZED"
                        NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "TERMS_NOT_ACCEPTED"
                        NavigationApi.ErrorCode.NETWORK_ERROR -> "NETWORK_ERROR"
                        NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "LOCATION_PERMISSION_MISSING"
                        else -> "NAVIGATOR_ERROR_$errorCode"
                    }
                )
            }
        })
    }

    override suspend fun start(
        purpose: PersonalNavPurpose,
        waypoints: List<LatLng>,
        travelMode: TravelMode,
    ): CommandResult<Unit> {
        val nav = navigator ?: return CommandResult.Rejected("NAVIGATOR_NOT_READY")
        if (waypoints.isEmpty()) return CommandResult.Rejected("NO_DESTINATION")
        val options = RoutingOptions().travelMode(
            when (travelMode) {
                TravelMode.DRIVE -> RoutingOptions.TravelMode.DRIVING
                TravelMode.TWO_WHEELER -> RoutingOptions.TravelMode.TWO_WHEELER
            }
        )
        val status = suspendCancellableCoroutine { cont ->
            nav.setDestinations(waypoints.map { Waypoint.builder().setLatLng(it.lat, it.lng).build() }, options)
                .setOnResultListener { if (cont.isActive) cont.resume(it) }
        }
        if (status != Navigator.RouteStatus.OK) return CommandResult.Rejected(status.name)
        nav.startGuidance()
        _deviceEtaSec.value = nav.currentTimeAndDistance?.seconds
        _activePurpose.value = purpose
        return CommandResult.Ok(Unit)
    }

    override fun stop() {
        navigator?.run {
            stopGuidance()
            clearDestinations()
        }
        _activePurpose.value = null
        _deviceEtaSec.value = null
    }

    // --- Navigation SDK simulator: for emulator testing only, labelled SIMULATED on screen. ---

    fun simulateDrivingAlongRoute() {
        navigator?.simulator?.simulateLocationsAlongExistingRoute() ?: return
        _simulating.value = true
    }

    fun simulateLocation(at: LatLng) {
        navigator?.simulator?.setUserLocation(GmsLatLng(at.lat, at.lng)) ?: return
        _simulating.value = true
    }

    fun stopSimulation() {
        navigator?.simulator?.unsetUserLocation()
        _simulating.value = false
    }
}
