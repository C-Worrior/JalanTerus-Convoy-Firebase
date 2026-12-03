package com.example.jalanterus.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.data.voice.FakeVoiceBackend
import com.example.jalanterus.data.voice.VoiceParticipant
import com.example.jalanterus.data.voice.VoicePermissions
import com.example.jalanterus.data.voice.VoiceState
import com.example.jalanterus.feature.voice.demo.FakeRoomContextForVoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Draft demo wiring only: builds its own fakes until AH SENG's RoomContext and the
 * shared demo launcher are merged. ANIQ's final UI replaces the screen, not this state logic.
 */
class VoiceViewModel(
    private val roomContext: FakeRoomContextForVoice = FakeRoomContextForVoice(),
    private val repo: FakeVoiceBackend = FakeVoiceBackend(roomContext),
) : ViewModel() {

    private val micPermissionDenied = MutableStateFlow(false)
    private val lastError = MutableStateFlow<Pair<String, String?>?>(null)

    private val initial = VoiceUiState(
        actingAs = "m1", isHost = false, state = VoiceState(),
        me = null, participants = emptyList(), iCanPublish = false,
        lastError = null, micPermissionDenied = false, unavailable = false,
    )

    val uiState: StateFlow<VoiceUiState> = combine(
        repo.state, repo.participants, roomContext.currentUid, micPermissionDenied, lastError,
    ) { s, parts, uid, denied, err ->
        val me = parts.firstOrNull { it.uid == uid }
        val isHost = roomContext.observeMembers("demo").first()
            .firstOrNull { it.uid == uid }?.role == RoomRole.HOST
        VoiceUiState(
            actingAs = uid ?: "nobody",
            isHost = isHost,
            state = s,
            me = me,
            participants = parts,
            iCanPublish = VoicePermissions.effectivePublish(s.enabled, s.muteAll, s.exceptions, isHost),
            lastError = err?.let { (reason, msg) -> if (msg == null) reason else "$reason: $msg" },
            micPermissionDenied = denied,
            unavailable = err?.first == "PROVIDER_UNAVAILABLE",
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    private fun run(block: suspend () -> CommandResult<Unit>) {
        viewModelScope.launch {
            when (val r = block()) {
                is CommandResult.Ok -> lastError.value = null
                is CommandResult.Rejected -> lastError.value = r.reason to r.message
            }
        }
    }

    val actions = VoiceActions(
        join = { run { repo.join() } },
        leave = { repo.leave() },
        setMicMuted = { muted ->
            if (!muted && micPermissionDenied.value) {
                lastError.value = "MIC_PERMISSION_DENIED" to "Listen-only: microphone permission denied."
            } else {
                run { repo.setMicMuted(muted) }
            }
        },
        setEnabled = { e -> run { repo.setEnabled(e) } },
        setMuteAll = { m -> run { repo.setMuteAll(m) } },
        addException = { k -> run { repo.addException(k) } },
        removeException = { k -> run { repo.removeException(k) } },
        simulateSpeaking = { u, s -> repo.simulateSpeaking(u, s) },
        failNextProviderUnavailable = { repo.failNext = "PROVIDER_UNAVAILABLE" },
        toggleMicPermissionDenied = { micPermissionDenied.value = !micPermissionDenied.value },
        actAs = { roomContext.actAs(it) },
        reset = {
            repo.reset()
            micPermissionDenied.value = false
            lastError.value = null
        },
    )
}
