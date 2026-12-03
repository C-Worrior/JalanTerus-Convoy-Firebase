package com.example.jalanterus.feature.solo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.navigation.GoogleNavigator
import com.example.jalanterus.ui.components.LargeActionButton
import com.example.jalanterus.ui.components.NavMap
import com.example.jalanterus.ui.components.formatDuration

@Composable
fun SoloNavScreen(vm: SoloNavViewModel, navigator: GoogleNavigator, modifier: Modifier = Modifier) {
    val s by vm.uiState.collectAsState()
    val eta by navigator.deviceEtaSec.collectAsState()
    val simulating by navigator.simulating.collectAsState()

    Column(modifier.fillMaxSize()) {
        NavMap(navigator, Modifier.fillMaxWidth().weight(1f))
        Column(
            Modifier.fillMaxWidth().weight(if (s.navigating) 0.45f else 1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (s.navigating) {
                Text("Navigating to ${s.destination?.name}", style = MaterialTheme.typography.titleMedium)
                eta?.let { Text("Your ETA (this phone): ${formatDuration(it)}") }
                if (simulating) Text("SIMULATED LOCATION", color = MaterialTheme.colorScheme.error)
                LargeActionButton("Stop navigation", vm::stop)
                LargeActionButton("Simulate driving (emulator test)", navigator::simulateDrivingAlongRoute, secondary = true)
                if (simulating) LargeActionButton("Stop simulation", navigator::stopSimulation, secondary = true)
            } else {
                Plan(s, vm)
            }
        }
    }
}

@Composable
private fun Plan(s: SoloNavUiState, vm: SoloNavViewModel) {
    Text("Solo navigation", style = MaterialTheme.typography.titleMedium)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = s.query,
            onValueChange = vm::onQueryChange,
            label = { Text("Search a place") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            modifier = Modifier.weight(1f),
        )
        Button(vm::search, enabled = !s.searching && s.query.isNotBlank()) { Text(if (s.searching) "Searching…" else "Search") }
    }
    s.results.forEach { p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(p.name, Modifier.weight(1f))
            TextButton({ vm.setDestination(p) }, Modifier.semantics { contentDescription = "Go to ${p.name}" }) { Text("Go here") }
            TextButton({ vm.addStop(p) }, Modifier.semantics { contentDescription = "Add ${p.name} as a stop" }) { Text("Add stop") }
        }
    }
    s.stops.forEachIndexed { i, p ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Stop ${i + 1}: ${p.name}", Modifier.weight(1f))
            TextButton({ vm.removeStop(i) }, Modifier.semantics { contentDescription = "Remove stop ${p.name}" }) { Text("Remove") }
        }
    }
    Text("Destination: ${s.destination?.name ?: "not set — search and tap Go here"}")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(s.travelMode == TravelMode.DRIVE, { vm.setTravelMode(TravelMode.DRIVE) }, { Text("Car") })
        FilterChip(s.travelMode == TravelMode.TWO_WHEELER, { vm.setTravelMode(TravelMode.TWO_WHEELER) }, { Text("Motorcycle") })
    }
    s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    LargeActionButton(if (s.starting) "Starting…" else "Start navigation", vm::start, enabled = s.destination != null && !s.starting)
    if (s.destination != null || s.stops.isNotEmpty()) LargeActionButton("Clear plan", vm::clearPlan, secondary = true)
}
