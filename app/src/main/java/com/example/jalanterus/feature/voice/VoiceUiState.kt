package com.example.jalanterus.feature.voice

import com.example.jalanterus.data.voice.VoiceState
import com.example.jalanterus.data.voice.VoiceParticipant

/** What ANIQ's final UI consumes. Fields map 1:1 to the demo screen's needs. */
data class VoiceUiState(
    val actingAs: String,
    val isHost: Boolean,
    val state: VoiceState,                    // enabled, muteAll, exceptions
    val me: VoiceParticipant?,                // connected, micMuted, speaking
    val participants: List<VoiceParticipant>, // speaking indicators
    val iCanPublish: Boolean,                 // effectivePublish for the acting user
    val lastError: String?,                   // stable reason codes (04 §1) + message
    val micPermissionDenied: Boolean,         // UX-02: listen-only pass
    val unavailable: Boolean,                 // provider unavailable (panel shows unavailable)
)

/** Host control: single tap, no typing (UX-04). */
data class VoiceActions(
    val join: () -> Unit,
    val leave: () -> Unit,
    val setMicMuted: (Boolean) -> Unit,
    val setEnabled: (Boolean) -> Unit,
    val setMuteAll: (Boolean) -> Unit,
    val addException: (String) -> Unit,
    val removeException: (String) -> Unit,
    val simulateSpeaking: (String, Boolean) -> Unit,
    val failNextProviderUnavailable: () -> Unit,
    val toggleMicPermissionDenied: () -> Unit,
    val actAs: (String) -> Unit,
    val reset: () -> Unit,
)
