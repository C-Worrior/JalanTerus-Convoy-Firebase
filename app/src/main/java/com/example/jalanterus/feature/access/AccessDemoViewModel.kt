package com.example.jalanterus.feature.access

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.ui.components.reasonText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccessDemoUiState(
    val s: AccessDemoState = AccessDemoState(),
    /** In-flight command label ("Sending vote…"). Never shown as a final decision (UX-01 R3). */
    val pending: String? = null,
    val error: String? = null,
    val nowMs: Long = 0,
)

class AccessDemoViewModel(
    private val now: () -> Long = System::currentTimeMillis,
    private val latencyMs: Long = 700, // simulated network delay so "Sending…" is visible
) : ViewModel() {
    private val _ui = MutableStateFlow(AccessDemoUiState(nowMs = now()))
    val ui = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            while (true) {
                delay(1000)
                val t = now()
                _ui.update { it.copy(nowMs = t, s = AccessDemoLogic.tick(it.s, t)) }
            }
        }
    }

    /** Simulated backend call: shows pending, then applies the confirmed result or a plain-text reason. */
    private fun send(label: String, command: (AccessDemoState, Long) -> CommandResult<AccessDemoState>) {
        if (_ui.value.pending != null) return // one command at a time; extra taps ignored
        _ui.update { it.copy(pending = label, error = null) }
        viewModelScope.launch {
            delay(latencyMs)
            _ui.update { u ->
                when (val r = command(u.s, now())) {
                    is CommandResult.Ok -> u.copy(s = r.value, pending = null)
                    is CommandResult.Rejected -> u.copy(pending = null, error = reasonText(r.reason))
                }
            }
        }
    }

    // Device-local choices apply immediately.
    fun actAs(role: DemoRole) = _ui.update { it.copy(s = it.s.copy(role = role, sosEndArmed = false), error = null) }
    fun toggleAiMute() = _ui.update { it.copy(s = it.s.copy(aiAudioMuted = !it.s.aiAudioMuted)) }
    fun onVoiceTranscript(text: String) = _ui.update { it.copy(s = AccessDemoLogic.onVoiceTranscript(it.s, text)) }
    fun simulateIncomingSos() = _ui.update { it.copy(s = AccessDemoLogic.incomingSos(it.s)) }
    fun reset() = _ui.update { AccessDemoUiState(nowMs = now()) }
    fun selectDuration(sec: Int) = _ui.update { u ->
        when (val r = AccessDemoLogic.selectDuration(u.s, sec)) {
            is CommandResult.Ok -> u.copy(s = r.value, error = null)
            is CommandResult.Rejected -> u.copy(error = reasonText(r.reason))
        }
    }

    fun startVote() = send("Starting vote…") { s, t -> AccessDemoLogic.startVote(s, t) }
    fun castVote(choice: VoteChoice) = send("Sending vote…") { s, t -> AccessDemoLogic.castVote(s, choice, t) }
    fun endVoting() = send("Ending vote…") { s, _ -> AccessDemoLogic.endVoting(s) }
    fun hostResolve(approve: Boolean) = send("Sending host decision…") { s, _ -> AccessDemoLogic.hostResolve(s, approve) }
    fun sendChat(text: String) = send("Sending message…") { s, _ -> AccessDemoLogic.sendChat(s, text) }
    fun sendSos(type: String) = send("Sending SOS…") { s, _ -> AccessDemoLogic.sendSos(s, type) }
    fun respondSos(response: String) = send("Sending response…") { s, _ -> AccessDemoLogic.respondSos(s, response) }
    fun senderEndSos(how: String) = send("Ending SOS…") { s, _ -> AccessDemoLogic.senderEndSos(s, how) }
    fun music(action: String) = send("Sending to music…") { s, _ -> AccessDemoLogic.music(s, action) }

    /** First tap arms, second tap ends (the single deliberate confirmation for host SOS end). */
    fun hostEndSosTap() {
        if (!_ui.value.s.sosEndArmed) _ui.update { it.copy(s = it.s.copy(sosEndArmed = true)) }
        else send("Ending SOS…") { s, _ -> AccessDemoLogic.hostEndSos(s) }
    }

    /** UX-03: called only from the driver's Approve/Decline tap handlers. Never from voice, notifications or timers. */
    fun driverDecision(approve: Boolean) = send("Sending decision…") { s, _ -> AccessDemoLogic.driverDecision(s, approve) }
}
