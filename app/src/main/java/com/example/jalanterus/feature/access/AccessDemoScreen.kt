package com.example.jalanterus.feature.access

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.ui.components.LargeActionButton
import com.example.jalanterus.ui.components.OutcomeText
import com.example.jalanterus.ui.components.countdownText
import com.example.jalanterus.ui.components.roundOutcomeText

/** Demo of UX-01..UX-04 with simulated commands. Everything here works with the mic denied and volume at 0. */
@Composable
fun AccessDemoScreen(vm: AccessDemoViewModel = viewModel { AccessDemoViewModel() }) {
    val ui by vm.ui.collectAsState()
    val s = ui.s
    val isHost = s.role == DemoRole.HOST
    val busy = ui.pending != null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // SOS outranks vote cards, AI prompts and music (SOS-02 R3): always first.
        s.sos?.takeIf { it.active }?.let { sos ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                OutcomeText("SOS: ${sos.statusText}", Modifier.padding(12.dp), MaterialTheme.typography.titleMedium)
            }
        }

        Text("Voice, Buttons & Text (SIMULATED)", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(isHost, { vm.actAs(DemoRole.HOST) }, { Text("Act as host / driver") })
            FilterChip(!isHost, { vm.actAs(DemoRole.MEMBER) }, { Text("Act as member") })
        }
        // Pending is progress only, never a decision (UX-01 R3). Errors are plain text.
        ui.pending?.let { OutcomeText(it) }
        ui.error?.let { OutcomeText("Not done: $it", style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.error)) }

        Section("Voting") {
            val round = s.round
            if (round == null || round.status != RoundStatus.OPEN) {
                Text("Vote duration: ${s.durationSec} s")
                AccessDemoLogic.DURATIONS.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { sec ->
                            FilterChip(
                                selected = s.durationSec == sec, onClick = { vm.selectDuration(sec) },
                                label = { Text("$sec s") },
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Vote duration $sec seconds" },
                            )
                        }
                    }
                }
                LargeActionButton("Propose stop: Tapah R&R", vm::startVote, enabled = !busy)
            }
            if (round != null) {
                if (round.status == RoundStatus.OPEN) OutcomeText(countdownText(round.expiresAtMs, ui.nowMs), style = MaterialTheme.typography.titleLarge)
                OutcomeText(roundOutcomeText(round, AccessDemoLogic.ELIGIBLE, s.closedByHost))
                round.myVote?.let { Text("Your vote: ${if (it == VoteChoice.ACCEPT) "Accept" else "Reject"}") }
                if (round.status == RoundStatus.OPEN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LargeActionButton("Accept", { vm.castVote(VoteChoice.ACCEPT) }, Modifier.weight(1f), !busy, accessibilityLabel = "Accept proposal")
                        LargeActionButton(
                            "Reject", { vm.castVote(VoteChoice.REJECT) }, Modifier.weight(1f), !busy, accessibilityLabel = "Reject proposal",
                            secondary = true,
                        )
                    }
                    if (isHost) LargeActionButton("End Voting", vm::endVoting, enabled = !busy, accessibilityLabel = "End voting now (host)")
                }
                if (round.status == RoundStatus.AWAITING_HOST && isHost) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LargeActionButton("Approve", { vm.hostResolve(true) }, Modifier.weight(1f), !busy, accessibilityLabel = "Host approves tied proposal")
                        LargeActionButton("Keep", { vm.hostResolve(false) }, Modifier.weight(1f), !busy, accessibilityLabel = "Host keeps current route")
                    }
                }
            }
        }

        Section("AI assistant (SIMULATED AI)") { AiChat(ui, vm, busy) }

        Section("SOS") {
            val sos = s.sos?.takeIf { it.active }
            when {
                sos == null -> {
                    s.sos?.let { OutcomeText(it.statusText) }
                    Text("Send SOS: pick a type")
                    AccessDemoLogic.SOS_TYPES.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { type ->
                                LargeActionButton(
                                    "SOS: $type", { vm.sendSos(type) }, Modifier.weight(1f), !busy, accessibilityLabel = "Send SOS, type $type",
                                )
                            }
                        }
                    }
                    OutlinedButton(vm::simulateIncomingSos, Modifier.fillMaxWidth()) { Text("Simulate: Ali sends SOS") }
                }
                sos.sender == SosSender.ME -> {
                    LargeActionButton("Problem Resolved", { vm.senderEndSos("Problem Resolved") }, enabled = !busy)
                    LargeActionButton("Cancel SOS", { vm.senderEndSos("Cancelled") }, enabled = !busy)
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LargeActionButton("Seen", { vm.respondSos("Seen") }, Modifier.weight(1f), !busy, accessibilityLabel = "Mark SOS as seen")
                        LargeActionButton("I Will Help", { vm.respondSos("Helping") }, Modifier.weight(1f), !busy)
                    }
                    LargeActionButton(
                        "Navigate to Member", { vm.respondSos("Navigating to Ali (simulated, convoy route unchanged)") },
                        enabled = !busy, accessibilityLabel = "Navigate to Ali",
                    )
                    if (isHost) LargeActionButton(
                        if (s.sosEndArmed) "Tap again to confirm End SOS" else "End SOS (host)", vm::hostEndSosTap, enabled = !busy,
                    )
                }
            }
        }

        Section("Co-Pilot proposal (driver)") {
            Text("Co-pilot proposes: add stop Tapah R&R")
            OutcomeText(
                when (s.copilot) {
                    CopilotProposalStatus.PENDING -> "Waiting for driver"
                    CopilotProposalStatus.APPROVED -> "Approved by driver"
                    CopilotProposalStatus.DECLINED -> "Declined by driver"
                }
            )
            if (s.copilot == CopilotProposalStatus.PENDING && isHost) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LargeActionButton("Approve", { vm.driverDecision(true) }, Modifier.weight(1f), !busy, accessibilityLabel = "Driver approves co-pilot change")
                    LargeActionButton("Decline", { vm.driverDecision(false) }, Modifier.weight(1f), !busy, accessibilityLabel = "Driver declines co-pilot change")
                }
            }
            // UX-03 check: speech goes to the voice handler, which has no approve path.
            OutlinedButton({ vm.onVoiceTranscript("approve") }, Modifier.fillMaxWidth()) { Text("Simulate: driver says \"approve\"") }
            s.voiceNote?.let { OutcomeText(it) }
        }

        if (isHost) Section("Music (host, SIMULATED)") {
            OutcomeText(if (s.musicPlaying) "Playing track ${s.track}" else "Paused on track ${s.track}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LargeActionButton(if (s.musicPlaying) "Pause" else "Play", { vm.music(if (s.musicPlaying) "pause" else "play") }, Modifier.weight(1f), !busy)
                LargeActionButton("Skip", { vm.music("skip") }, Modifier.weight(1f), !busy, accessibilityLabel = "Skip track")
            }
        }

        OutlinedButton(vm::reset, Modifier.fillMaxWidth()) { Text("Reset demo") }
    }
}

@Composable
private fun AiChat(ui: AccessDemoUiState, vm: AccessDemoViewModel, busy: Boolean) {
    val context = LocalContext.current
    var draft by rememberSaveable { mutableStateOf("") }
    var micNote by rememberSaveable { mutableStateOf<String?>(null) }
    // Proposed (UX-02 R4): remember denial for this screen and stop re-prompting.
    var micDenied by rememberSaveable { mutableStateOf(false) }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micDenied = !granted
        micNote = if (granted) MIC_GRANTED_NOTE else MIC_DENIED_NOTE
    }

    ui.s.chat.forEach { line ->
        Text((if (line.fromAi) "Assistant: " else "You: ") + line.text)
    }
    // AI speech is always also text (UX-02); audio is per-device and optional (AI-08).
    Row {
        Text(
            if (ui.s.aiAudioMuted) "AI audio muted on this device" else "AI audio on (would play, simulated)",
            Modifier.weight(1f),
        )
        Switch(
            checked = !ui.s.aiAudioMuted, onCheckedChange = { vm.toggleAiMute() },
            modifier = Modifier.semantics { contentDescription = "AI audio on this device" },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LargeActionButton("Yes, let's go", { vm.sendChat("Yes, let's go") }, Modifier.weight(1f), !busy)
        LargeActionButton("Suggest another place", { vm.sendChat("Suggest another place") }, Modifier.weight(1f), !busy)
    }
    OutlinedTextField(draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("Type to the assistant") })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LargeActionButton("Send", { vm.sendChat(draft); draft = "" }, Modifier.weight(1f), !busy && draft.isNotBlank(), accessibilityLabel = "Send message")
        // Mic is requested only here, at the voice task, never at startup (UX-02 R4).
        OutlinedButton(
            onClick = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                when {
                    granted -> micNote = MIC_GRANTED_NOTE
                    micDenied -> micNote = MIC_DENIED_NOTE
                    else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            modifier = Modifier.weight(1f).heightIn(min = 64.dp),
        ) { Text(if (micDenied) "Voice unavailable" else "Speak") }
    }
    micNote?.let { OutcomeText(it) }
}

private const val MIC_DENIED_NOTE = "Microphone not allowed. Use the buttons or type instead."
// TODO(U-02) speech-to-text path is Decision required (ILMU STT gated by S2).
private const val MIC_GRANTED_NOTE = "Microphone allowed, but speech input isn't built yet (U-02). Please type."

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}
