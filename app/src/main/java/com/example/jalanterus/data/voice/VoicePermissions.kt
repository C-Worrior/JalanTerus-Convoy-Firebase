package com.example.jalanterus.data.voice

/**
 * ADR-05 (Proposed): effective member publish permission.
 * Restrictions return only when the exception set is empty (PRD §8 overlap rule).
 * Host keeps publish during Mute All (Proposed).
 */
object VoicePermissions {
    fun effectivePublish(enabled: Boolean, muteAll: Boolean, exceptions: Set<String>, isHost: Boolean): Boolean =
        enabled && (!muteAll || exceptions.isNotEmpty() || isHost)
}
