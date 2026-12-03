package com.example.jalanterus.feature.sos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.jalanterus.data.sos.SosDetailCategory
import com.example.jalanterus.data.sos.SosEndedByRole
import com.example.jalanterus.data.sos.SosIncident
import com.example.jalanterus.data.sos.SosOutcome
import com.example.jalanterus.data.sos.SosResponseKind
import com.example.jalanterus.data.sos.SosStatus
import com.example.jalanterus.feature.sos.demo.StandInRoomControls

/**
 * DRAFT DEMO SCREEN — replaceable by ANIQ's final UI. Exercises every SOS action and shows
 * resulting state. Status is always shown as text, never colour alone (UX-01/UX-04).
 */
@Composable
fun SosDemoScreen(viewModel: SosViewModel, room: StandInRoomControls) {
    val ui by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("JalanTerus — SOS demo (draft UI)", style = MaterialTheme.typography.titleMedium)
        Text("Acting as: ${ui.actingAs}${if (ui.iAmHost) " (host)" else ""} · ${ui.simulatedNowLabel} · ${ui.routeVersionLabel}")
        room.Controls()
        ui.cancellationMessage?.let { Text(it) }

        // --- SOS-02: placeholder vote card; the SOS alert renders above it when active ---
        if (ui.topAlertPriority == null) {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("PLACEHOLDER VOTE CARD (ordinary popup)", style = MaterialTheme.typography.labelSmall)
                    Text("Vote: change destination to R&R Serdang?")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {}) { Text("Accept") }
                        OutlinedButton(onClick = {}) { Text("Reject") }
                    }
                }
            }
        }

        // --- SOS-02: priority alert ---
        ui.alertIncident?.let { alert ->
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("SOS ALERT (priority ${ui.topAlertPriority}, above other popups)", fontWeight = FontWeight.Bold)
                    Text("${alert.senderName}${alert.detailCategory?.let { " — ${it.label}" } ?: ""} — ${statusText(alert)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.respond(alert.incidentId, SosResponseKind.SEEN) }) { Text("Seen") }
                        Button(onClick = { viewModel.respond(alert.incidentId, SosResponseKind.HELPING) }) { Text("I Will Help") }
                        Button(onClick = { viewModel.navigateToSender(alert.incidentId) }) { Text("Navigate to Member") }
                    }
                    OutlinedButton(onClick = { viewModel.dismissAlert(alert.incidentId) }) { Text("Dismiss") }
                }
            }
        }

        // --- SOS-01 Proposed: single SOS button + 5-second confirmation countdown ---
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (ui.confirmation == null) {
                    Button(onClick = { viewModel.startConfirmation() }, modifier = Modifier.height(56.dp).fillMaxWidth()) {
                        Text("SOS", fontWeight = FontWeight.Bold)
                    }
                    ui.pendingCreate?.let { p ->
                        when (p.state) {
                            PendingState.SENDING -> Text("Sending…")
                            PendingState.NOT_SENT -> Text("Not sent, retrying (${ui.pendingCreateReason ?: "unknown"})")
                        }
                        OutlinedButton(onClick = { viewModel.retryCreate() }) { Text("Retry send") }
                    }
                } else {
                    val c = ui.confirmation
                    if (c != null) {
                        Text("Confirm SOS? (expires in ${c.remainingMs / 1000} s)", fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.confirmSos() }) { Text("Confirm SOS") }
                            OutlinedButton(onClick = { viewModel.cancelConfirmation() }) { Text("Cancel") }
                        }
                    }
                }
                ui.lastRejection?.let { Text("Rejected: ${it}", style = MaterialTheme.typography.bodySmall) }
            }
        }

        // --- U-08 Proposed: Add Emergency Details (sender, Active incident) ---
        val detailsTarget = ui.incidents.find { it.incidentId == ui.detailsPromptIncidentId }
        if (detailsTarget != null) {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Add Emergency Details (TODO(U-08) proposed list)", fontWeight = FontWeight.Bold)
                    SosDetailCategory.entries.forEach { cat ->
                        OutlinedButton(onClick = { viewModel.saveDetails(detailsTarget.incidentId, cat) }) {
                            Text(if (detailsTarget.detailCategory == cat) "[${cat.label}]" else cat.label)
                        }
                    }
                    OutlinedButton(onClick = { viewModel.closeDetailsPrompt() }) { Text("Skip") }
                }
            }
        }

        // --- SOS-07: simulated notification tap ---
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("SIMULATED NOTIFICATION, delivery not validated", style = MaterialTheme.typography.labelSmall)
                if (ui.incidents.isEmpty()) Text("(no incidents yet)")
                ui.incidents.forEach { inc ->
                    OutlinedButton(onClick = { viewModel.simulateNotificationTap(inc.incidentId) }) {
                        Text("Simulate notification tap — #${inc.incidentId.take(6)} (${statusText(inc)})")
                    }
                }
            }
        }

        // --- incident list (SOS-08, SOS-05, SOS-06, SOS-10, SOS-09) ---
        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Incidents", fontWeight = FontWeight.Bold)
                Text("Notification attempts so far: ${ui.notificationAttemptCount}")
                if (ui.incidents.isEmpty()) Text("(none)")
                ui.incidents.forEach { inc ->
                    HorizontalDivider()
                    IncidentRow(incident = inc, ui = ui, viewModel = viewModel)
                }
            }
        }

        // --- focused incident (SOS-07 tap / banner open) ---
        ui.incidents.find { it.incidentId == ui.focusedIncidentId }?.let { inc ->
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Opened from notification/banner — current state:", fontWeight = FontWeight.Bold)
                    Text("${inc.senderName}${inc.detailCategory?.let { " — ${it.label}" } ?: ""} — ${statusText(inc)}")
                    RespondersText(ui, inc.incidentId)
                    OutlinedButton(onClick = { viewModel.focusIncident(null) }) { Text("Close") }
                }
            }
        }

        ui.simNavLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        if (ui.senderDisconnected) Text("SIMULATION: sender disconnected — incident NOT ended (SOS-06)")
        if (ui.notificationsDenied) Text("SIMULATION: notifications denied — active SOS shown on open (SOS-07)")
    }
}

@Composable
private fun IncidentRow(
    incident: SosIncident,
    ui: SosUiState,
    viewModel: SosViewModel,
) {
    val iAmSender = incident.senderUid == ui.currentUid
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "#${incident.incidentId.take(6)} — ${incident.senderName}" +
                (incident.detailCategory?.let { " — ${it.label}" } ?: " — no category") +
                " — ${statusText(incident)}"
        )
        ui.markers.find { it.incidentId == incident.incidentId }?.let { m ->
            val live = m.livePosition
            val liveTxt = live?.let {
                "live position (%.4f, %.4f), age %ds".format(it.position.lat, it.position.lng, (m.liveAgeMs ?: 0) / 1000)
            } ?: "no fresh live position — activation pin shown (TODO(U-10) threshold)"
            Text(
                "activation pin: (${m.activationLat?.let { a -> "%.4f".format(a) } ?: "unavailable"}, " +
                    "${m.activationLng?.let { b -> "%.4f".format(b) } ?: "unavailable"}) · $liveTxt",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        RespondersText(ui, incident.incidentId)
        if (incident.status == SosStatus.ACTIVE) {
            if (iAmSender) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.openDetailsPrompt(incident.incidentId) }) { Text("Add Emergency Details") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.endSos(incident.incidentId, SosOutcome.RESOLVED) }) { Text("Problem Resolved") }
                    Button(onClick = { viewModel.endSos(incident.incidentId, SosOutcome.CANCELLED) }) { Text("Cancel SOS") }
                }
            } else if (ui.iAmHost) {
                HostEndControls(incident, viewModel)
            } else {
                OutlinedButton(onClick = {
                    viewModel.endSos(incident.incidentId, SosOutcome.RESOLVED)
                }) { Text("Try End (expected NOT_SOS_AUTHORITY)") }
            }
        }
    }
}

@Composable
private fun HostEndControls(incident: SosIncident, viewModel: SosViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val hostConfirmStage = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        if (hostConfirmStage.value) {
            Text("End this member's SOS? Requires a second confirmation tap.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    hostConfirmStage.value = false
                    viewModel.endSos(incident.incidentId, SosOutcome.RESOLVED, hostConfirmed = true)
                }) { Text("Confirm End SOS (host, confirmed)") }
                OutlinedButton(onClick = { hostConfirmStage.value = false }) { Text("Back") }
            }
            OutlinedButton(onClick = {
                // Host WITHOUT the flag: demonstrates CONFIRMATION_REQUIRED.
                viewModel.endSos(incident.incidentId, SosOutcome.RESOLVED, hostConfirmed = false)
            }) { Text("Try End without confirmation (expected CONFIRMATION_REQUIRED)") }
        } else {
            OutlinedButton(onClick = { hostConfirmStage.value = true }) { Text("End SOS (host)") }
        }
    }
}

@Composable
private fun RespondersText(ui: SosUiState, incidentId: String) {
    val responders = ui.respondersByIncident[incidentId].orEmpty()
    if (responders.isEmpty()) {
        Text("Responders: (none yet)", style = MaterialTheme.typography.bodySmall)
    } else {
        Text(
            "Responders: " + responders.joinToString { r ->
                listOfNotNull(
                    "Seen".takeIf { r.seen }, "Helping".takeIf { r.helping }, "Navigating".takeIf { r.navigating },
                ).joinToString(prefix = "${r.name} (", postfix = ")").ifEmpty { "${r.name} (no flags)" }
            },
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun statusText(inc: SosIncident): String = when (inc.status) {
    SosStatus.ACTIVE -> "Active"
    SosStatus.RESOLVED ->
        if (inc.endedByRole == SosEndedByRole.HOST) "Resolved — ended by host" else "Resolved — ended by sender"
    SosStatus.CANCELLED ->
        if (inc.endedByRole == SosEndedByRole.HOST) "Cancelled — ended by host" else "Cancelled — ended by sender"
}
