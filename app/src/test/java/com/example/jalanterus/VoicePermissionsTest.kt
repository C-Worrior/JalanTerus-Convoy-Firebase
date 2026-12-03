package com.example.jalanterus

import com.example.jalanterus.data.voice.VoicePermissions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VOICE-04, ADR-05: truth table of enabled × muteAll × exceptions, plus host rule. */
class VoicePermissionsTest {

    private fun effective(enabled: Boolean, muteAll: Boolean, exceptions: Set<String>, isHost: Boolean = false) =
        VoicePermissions.effectivePublish(enabled, muteAll, exceptions, isHost)

    @Test
    fun `enabled and unrestricted allows publish`() {
        assertTrue(effective(true, false, emptySet()))
    }

    @Test
    fun `disabled blocks everyone`() {
        assertFalse(effective(false, false, emptySet()))
    }

    @Test
    fun `muteAll blocks members`() {
        assertFalse(effective(true, true, emptySet()))
    }

    @Test
    fun `any exception lifts muteAll for members`() {
        assertTrue(effective(true, true, setOf("round_r1")))
        assertTrue(effective(true, true, setOf("ai_s1")))
    }

    @Test
    fun `host keeps publish during muteAll`() {
        // Proposed rule (VOICE-02/03); ADR-05 host exception.
        assertTrue(effective(true, true, emptySet(), isHost = true))
    }

    @Test
    fun `host blocked when voice disabled`() {
        assertFalse(effective(false, true, emptySet(), isHost = true))
    }

    @Test
    fun `overlap - removing one of two exceptions keeps permission, removing last restores restriction`() {
        var exceptions = setOf("ai_s1", "round_r1")
        assertTrue(effective(true, true, exceptions))

        exceptions -= "round_r1" // round closes, set not empty
        assertTrue(effective(true, true, exceptions))

        exceptions -= "ai_s1" // last session ends, restrictions return
        assertTrue(exceptions.isEmpty())
        assertFalse(effective(true, true, exceptions))
    }
}
