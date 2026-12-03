package com.example.jalanterus.data.voice

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/**
 * SIMULATED VOICE: no audio, no LiveKit. Mirrors the production rules:
 * host-only permission changes (R4/R5), join starts muted (R2), exception set (ADR-05),
 * permission withdrawal unpublishes open mics (R7). LiveKit rejects a modified
 * client's publish under Mute All; here the repository rejects it (VOICE-03).
 */
class FakeVoiceBackend(private val roomContext: RoomContext) : VoiceRepository {

    private val _state = MutableStateFlow(VoiceState())
    override val state: StateFlow<VoiceState> = _state.asStateFlow()

    private val _participants = MutableStateFlow<List<VoiceParticipant>>(emptyList())
    override val participants: StateFlow<List<VoiceParticipant>> = _participants.asStateFlow()

    /** Demo-only simulation toggle; consumed by the next command (matches the music fake's failNext). */
    var failNext: String? = null // e.g. "PROVIDER_UNAVAILABLE"

    private val roomId = "demo"

    private suspend fun requireMe(): Pair<String, Boolean> {
        val uid = roomContext.currentUid.value
            ?: return "" to false
        val me = roomContext.observeMembers(roomId).first()
            .firstOrNull { it.uid == uid }
        return uid to (me?.participation == Participation.ACTIVE)
    }

    private suspend fun amHost(): Boolean {
        val (uid, active) = requireMe()
        if (!active) return false
        return roomContext.observeMembers(roomId).first()
            .firstOrNull { it.uid == uid }?.role == RoomRole.HOST
    }

    private fun consumeFailNext(): CommandResult<Unit>? {
        val reason = failNext
        if (reason != null) {
            failNext = null
            return CommandResult.Rejected(reason, "Voice unavailable (simulated). Voting, AI and SOS keep working.")
        }
        return null
    }

    override suspend fun join(): CommandResult<Unit> {
        consumeFailNext()?.let { return it }
        val (uid, active) = requireMe()
        if (!active) return CommandResult.Rejected("NOT_ACTIVE_MEMBER")
        val s = _state.value
        if (!s.enabled) return CommandResult.Rejected("VOICE_DISABLED")
        val isHost = amHost()
        _participants.value = _participants.value.filter { it.uid != uid } +
            VoiceParticipant(uid = uid, isHost = isHost, connected = true, micMuted = true, speaking = false)
        return CommandResult.Ok(Unit)
    }

    override fun leave() {
        val uid = roomContext.currentUid.value ?: return
        _participants.value = _participants.value.filter { it.uid != uid }
    }

    override suspend fun setMicMuted(muted: Boolean): CommandResult<Unit> {
        val uid = roomContext.currentUid.value ?: return CommandResult.Rejected("NOT_ACTIVE_MEMBER")
        val p = _participants.value.firstOrNull { it.uid == uid }
            ?: return CommandResult.Rejected("NOT_ACTIVE_MEMBER", "Not in the call")
        val s = _state.value
        val effective = VoicePermissions.effectivePublish(s.enabled, s.muteAll, s.exceptions, p.isHost)
        if (!muted && !effective) {
            return CommandResult.Rejected("MUTED_BY_HOST", "Muted by host. Request access when safely stopped.")
        }
        // Granting permission never publishes a track (R7): permission alone keeps micMuted unchanged.
        _participants.value = _participants.value.map {
            if (it.uid == uid) it.copy(micMuted = muted) else it
        }
        return CommandResult.Ok(Unit)
    }

    override suspend fun setEnabled(enabled: Boolean): CommandResult<Unit> {
        if (!amHost()) return CommandResult.Rejected("NOT_HOST")
        consumeFailNext()?.let { return it }
        _state.value = _state.value.copy(enabled = enabled)
        if (!enabled) {
            // Disable removes participants (R4, Proposed enforcement).
            _participants.value = emptyList()
        }
        return CommandResult.Ok(Unit)
    }

    override suspend fun setMuteAll(muteAll: Boolean): CommandResult<Unit> {
        if (!amHost()) return CommandResult.Rejected("NOT_HOST")
        consumeFailNext()?.let { return it }
        _state.value = _state.value.copy(muteAll = muteAll)
        if (muteAll) unpublishOpenMics()
        return CommandResult.Ok(Unit)
    }

    override suspend fun addException(sessionKey: String): CommandResult<Unit> {
        _state.value = _state.value.copy(exceptions = _state.value.exceptions + sessionKey)
        return CommandResult.Ok(Unit)
    }

    override suspend fun removeException(sessionKey: String): CommandResult<Unit> {
        // Idempotent set removal (failure table: "remove called twice").
        val before = _state.value
        _state.value = before.copy(exceptions = before.exceptions - sessionKey)
        if (before.exceptions.isNotEmpty() && _state.value.exceptions.isEmpty()) {
            unpublishOpenMics() // last session ended: restrictions return (R7)
        }
        return CommandResult.Ok(Unit)
    }

    /** Withdrawn permission unpublishes open microphone tracks (R7); host keeps publish (Proposed). */
    private fun unpublishOpenMics() {
        _participants.value = _participants.value.map {
            val permitted = VoicePermissions.effectivePublish(
                _state.value.enabled, _state.value.muteAll, _state.value.exceptions, it.isHost
            )
            if (it.isHost || permitted) it else it.copy(micMuted = true, speaking = false)
        }
    }

    override fun simulateSpeaking(uid: String, speaking: Boolean) {
        // Demo-only: a simulated remote participant appears when it "speaks",
        // so the script works without joining as that user first.
        val existing = _participants.value.firstOrNull { it.uid == uid }
        if (existing == null && speaking) {
            _participants.value = _participants.value +
                VoiceParticipant(uid = uid, isHost = false, connected = true, micMuted = true, speaking = true)
            return
        }
        _participants.value = _participants.value.map {
            if (it.uid == uid) it.copy(speaking = speaking) else it
        }
    }

    override fun reset() {
        _state.value = VoiceState()
        _participants.value = emptyList()
        failNext = null
    }
}
