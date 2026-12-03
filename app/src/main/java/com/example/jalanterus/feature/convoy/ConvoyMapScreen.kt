package com.example.jalanterus.feature.convoy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.navigation.GoogleNavigator
import com.example.jalanterus.core.navigation.decodePolyline
import com.example.jalanterus.feature.demo.DemoRoomContext
import com.example.jalanterus.ui.components.LargeActionButton
import com.example.jalanterus.ui.components.MapOverlay
import com.example.jalanterus.ui.components.NavMap
import com.example.jalanterus.ui.components.formatDuration

@Composable
fun ConvoyMapScreen(
    vm: ConvoyMapViewModel,
    navigator: GoogleNavigator,
    demoRoom: DemoRoomContext,
    modifier: Modifier = Modifier,
) {
    val s by vm.uiState.collectAsState()
    val eta by navigator.deviceEtaSec.collectAsState()
    val simulating by navigator.simulating.collectAsState()
    val route = s.route
    val overlay = remember(route) {
        route?.let { r ->
            MapOverlay(
                line = r.polyline?.let(::decodePolyline).orEmpty(),
                markers = r.stops.mapIndexed { i, p -> "Stop ${i + 1}: ${p.name}" to p.position } + ("Destination: ${r.destination.name}" to r.destination.position),
            )
        }
    }

    Column(modifier.fillMaxSize()) {
        NavMap(navigator, Modifier.fillMaxWidth().weight(1f), overlay)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("DEMO ROOM: route comes from a local stand-in, not Firebase", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
            if (route == null) {
                Text("No convoy route received yet. Following and recovery are unavailable until the host sets one.")
            } else {
                Text("Shared route v${route.version}", style = MaterialTheme.typography.titleMedium)
                Text("Destination: ${route.destination.name}")
                route.stops.forEachIndexed { i, p -> Text("Stop ${i + 1}: ${p.name}") }
                Text("Travel mode: ${if (route.travelMode == TravelMode.TWO_WHEELER) "Motorcycle" else "Car"}")
                route.etaSec?.let { Text("Shared ETA (convoy, at publish): ${formatDuration(it)}") }
                if (s.navigating) eta?.let { Text("Your ETA (this phone): ${formatDuration(it)}") }
            }
            if (simulating) Text("SIMULATED LOCATION", color = MaterialTheme.colorScheme.error)

            if (s.routeChangedSincePlan) {
                Text("The convoy route changed to v${route?.version}. Your guidance still uses v${s.plannedVersion}.", color = MaterialTheme.colorScheme.error)
                LargeActionButton("Update my guidance", vm::replan)
            }
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (s.navigating) {
                Text(
                    when (s.guidance) {
                        ConvoyGuidance.OWN_ROUTE -> "Guidance: my own route to the convoy destination (not shared)"
                        ConvoyGuidance.RETURN_TO_CONVOY -> "Guidance: returning to the convoy route (not shared)"
                        else -> "Guidance: following the convoy route"
                    }
                )
                LargeActionButton("Stop navigation", vm::stop)
            } else if (route != null) {
                LargeActionButton(if (s.starting) "Starting…" else "Follow convoy route", { vm.start(ConvoyGuidance.FOLLOW_CONVOY) }, enabled = !s.starting)
                HorizontalDivider()
                Text("Separated from the convoy?", style = MaterialTheme.typography.titleSmall)
                LargeActionButton("Return to Convoy Route", { vm.start(ConvoyGuidance.RETURN_TO_CONVOY) }, enabled = s.canReturnToConvoy && !s.starting)
                if (!s.canReturnToConvoy) Text("Return needs your current location and the route line.")
                LargeActionButton("Use My Own Route", { vm.start(ConvoyGuidance.OWN_ROUTE) }, enabled = !s.starting, secondary = true)
            }

            HorizontalDivider()
            Text("Demo controls (local only)", style = MaterialTheme.typography.titleSmall)
            LargeActionButton("Simulate approved update (backend publishes next version)", demoRoom::publishApprovedUpdate, secondary = true)
            LargeActionButton("Reset room to route v1", demoRoom::reset, secondary = true)
            LargeActionButton("Simulate: move me off the route", { navigator.simulateLocation(DemoRoomContext.OFF_ROUTE_POINT) }, secondary = true)
            if (s.navigating) LargeActionButton("Simulate driving (emulator test)", navigator::simulateDrivingAlongRoute, secondary = true)
            if (simulating) LargeActionButton("Stop simulation", navigator::stopSimulation, secondary = true)
        }
    }
}
