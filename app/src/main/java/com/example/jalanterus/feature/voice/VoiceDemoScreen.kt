package com.example.jalanterus.feature.voice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * DRAFT demo screen (replaceable by ANIQ). SIMULATED VOICE: no audio.
 * Host controls are large single taps (UX-04); every state is readable as text.
 */
@Composable
fun VoiceDemoScreen(vm: VoiceViewModel = viewModel()) {
    val ui by vm.uiState.collectAsState()
    val a = vm.actions

    Scaffold { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text("SIMULATED VOICE: no audio, no LiveKit")
            Text("Acting as: ${ui.actingAs}" + if (ui.isHost) " (host)" else " (member)")
            if (ui.unavailable) Text("Voice unavailable — voting, AI and SOS keep working.")
            if (ui.micPermissionDenied) Text("Microphone permission denied — listen-only.")
            ui.lastError?.let { Text("Last result: $it") }

            Text("Voice: enabled=${ui.state.enabled} muteAll=${ui.state.muteAll} " +
                "exceptions=${ui.state.exceptions.joinToString()}")

            // --- Acting as ---
            Row {
                listOf("host", "m1", "m2").forEach { uid ->
                    OutlinedButton(onClick = { a.actAs(uid) }, modifier = Modifier.padding(end = 8.dp)) {
                        Text(uid)
                    }
                }
            }

            if (!ui.isHost) {
                // --- Member panel (VOICE-01/02/03) ---
                val me = ui.me
                if (me == null) {
                    Button(onClick = a.join, modifier = Modifier.fillMaxWidth()) { Text("Join Walkie-Talkie") }
                } else {
                    Text(if (me.connected) "Connected (muted)" else "Not connected")
                    Text(if (me.micMuted) "Your mic: muted" else "Your mic: live")
                    if (ui.iCanPublish) {
                        if (me.micMuted) {
                            Button(onClick = { a.setMicMuted(false) }, modifier = Modifier.fillMaxWidth()) { Text("Unmute") }
                        } else {
                            Button(onClick = { a.setMicMuted(true) }, modifier = Modifier.fillMaxWidth()) { Text("Mute") }
                        }
                    } else {
                        Text("Muted by host. Request access when safely stopped.")
                    }
                    OutlinedButton(onClick = a.leave, modifier = Modifier.fillMaxWidth()) { Text("Leave") }
                }
            } else {
                // --- Host panel (VOICE-02) ---
                Button(onClick = { a.setEnabled(!ui.state.enabled) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.state.enabled) "Disable voice" else "Enable voice")
                }
                Button(onClick = { a.setMuteAll(!ui.state.muteAll) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ui.state.muteAll) "Lift Mute All" else "Mute All")
                }
            }

            // --- Participant list with speaking indicators (VOICE-01) ---
            Text("Participants:")
            ui.participants.forEach { p ->
                val flags = buildString {
                    if (p.speaking) append(" [SPEAKING]")
                    if (p.micMuted) append(" [muted]") else append(" [mic live]")
                }
                Text("  ${p.uid}$flags")
            }
            Row {
                OutlinedButton(onClick = { a.simulateSpeaking("m2", true) }) { Text("m2 speaking") }
                OutlinedButton(onClick = { a.simulateSpeaking("m2", false) }) { Text("m2 silent") }
            }

            // --- Session simulation (VOICE-04; backend hooks in production) ---
            Text("Simulate sessions (backend does this in production):")
            Row {
                OutlinedButton(onClick = { a.addException("round_r1") }) { Text("Round open") }
                OutlinedButton(onClick = { a.removeException("round_r1") }) { Text("Round close") }
            }
            Row {
                OutlinedButton(onClick = { a.addException("ai_s1") }) { Text("AI start") }
                OutlinedButton(onClick = { a.removeException("ai_s1") }) { Text("AI close") }
            }

            // --- Failure / permission toggles (demo only) ---
            Row {
                OutlinedButton(onClick = a.failNextProviderUnavailable) { Text("Fail next: provider") }
                OutlinedButton(onClick = a.toggleMicPermissionDenied) { Text("Mic permission denied") }
            }
            OutlinedButton(onClick = a.reset) { Text("Reset") }
        }
    }
}
