package com.example.jalanterus.feature.sos.demo

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.core.model.PersonalNavigator
import com.example.jalanterus.core.model.TravelMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Recording start of a simulated personal navigation session (SOS-03). */
data class NavStart(
    val purpose: PersonalNavPurpose,
    val waypoints: List<LatLng>,
    val travelMode: TravelMode,
)

/**
 * DEMO-ONLY stand-in for ANIQ's PersonalNavigator. Records calls so tests and the demo can
 * assert purpose TO_SOS_SENDER, target waypoints, and that the convoy route is never touched
 * (this class has no route write at all — NAV-04).
 */
class RecordingNavigator : PersonalNavigator {

    private val _activePurpose = MutableStateFlow<PersonalNavPurpose?>(null)
    override val activePurpose: StateFlow<PersonalNavPurpose?> = _activePurpose.asStateFlow()

    private val _starts = MutableStateFlow<List<NavStart>>(emptyList())
    val starts: StateFlow<List<NavStart>> = _starts.asStateFlow()

    override suspend fun start(
        purpose: PersonalNavPurpose,
        waypoints: List<LatLng>,
        travelMode: TravelMode,
    ): CommandResult<Unit> {
        _starts.value = _starts.value + NavStart(purpose, waypoints, travelMode)
        _activePurpose.value = purpose
        return CommandResult.Ok(Unit)
    }

    override fun stop() { _activePurpose.value = null }

    fun reset() { _starts.value = emptyList(); _activePurpose.value = null }
}
