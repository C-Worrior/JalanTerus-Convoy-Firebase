package com.example.jalanterus.data.voice

import com.example.jalanterus.core.model.CommandResult
import kotlinx.coroutines.flow.StateFlow

/** RTDB rooms/{r}/voice mirror (03 §3.5). Written only by the backend in production. */
data class VoiceState(
    val enabled: Boolean = true,
    val muteAll: Boolean = false,
    val exceptions: Set<String> = emptySet(), // keys: round_{roundId}, ai_{sessionId}
    val livekitRoomName: String = "room_demo",
)

/** Device-local mirror of one call participant. */
data class VoiceParticipant(
    val uid: String,
    val isHost: Boolean,
    val connected: Boolean,
    val micMuted: Boolean, // R2: join never opens the mic
    val speaking: Boolean,
)

/**
 * Voice actions consumed by the ViewModel (04 §10 logical operations).
 * Production: voice Cloud Functions + LiveKit Android SDK. Local phase: FakeVoiceBackend.
 */
interface VoiceRepository {
    val state: StateFlow<VoiceState>
    val participants: StateFlow<List<VoiceParticipant>>

    suspend fun join(): CommandResult<Unit>          // issueVoiceToken + connect, starts muted
    fun leave()
    suspend fun setMicMuted(muted: Boolean): CommandResult<Unit> // local track action
    suspend fun setEnabled(enabled: Boolean): CommandResult<Unit>       // updateSpeakingPermissions, host
    suspend fun setMuteAll(muteAll: Boolean): CommandResult<Unit>       // updateSpeakingPermissions, host
    suspend fun addException(sessionKey: String): CommandResult<Unit>  // backend hook (round/AI start)
    suspend fun removeException(sessionKey: String): CommandResult<Unit> // backend hook; idempotent
    fun simulateSpeaking(uid: String, speaking: Boolean) // demo only: active-speaker event
    fun reset()
}
