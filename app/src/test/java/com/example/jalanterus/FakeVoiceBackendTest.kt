package com.example.jalanterus

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.data.voice.FakeVoiceBackend
import com.example.jalanterus.feature.voice.demo.FakeRoomContextForVoice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VOICE-01 to VOICE-04 via the fake. Covers the guide Â§9 scenarios:
 * join muted, Mute All blocks self-unmute, exceptions never auto-open mics,
 * withdrawal mutes open mics, host-only checks, idempotent removal.
 */
class FakeVoiceBackendTest {

    private fun backend() = FakeVoiceBackend(FakeRoomContextForVoice())

    private val room = FakeRoomContextForVoice()
    private val backend = FakeVoiceBackend(room)

    private suspend fun joinAs(uid: String) {
        room.actAs(uid)
        backend.join()
    }

    private fun participant(uid: String) = backend.participants.value.first { it.uid == uid }

    private suspend fun okOrReason(r: CommandResult<Unit>) = when (r) {
        is CommandResult.Ok -> null
        is CommandResult.Rejected -> r.reason
    }

    @Test
    fun `join starts muted`() = runBlocking {
        joinAs("m1")
        val p = participant("m1")
        assertTrue(p.connected)
        assertTrue(p.micMuted) // R2: joining never opens the microphone
        assertNull(okOrReason(backend.join()))
    }

    @Test
    fun `mute and unmute work when unrestricted`() = runBlocking {
        joinAs("m1")
        assertEquals(null, okOrReason(backend.setMicMuted(false)))
        assertFalse(participant("m1").micMuted)
        assertEquals(null, okOrReason(backend.setMicMuted(true)))
        assertTrue(participant("m1").micMuted)
    }

    @Test
    fun `unmute under Mute All is rejected`() = runBlocking {
        room.actAs("host")
        backend.setMuteAll(true)
        joinAs("m1")
        assertEquals("MUTED_BY_HOST", okOrReason(backend.setMicMuted(false)))
        assertTrue(participant("m1").micMuted)
    }

    @Test
    fun `host lifts Mute All and unmute works again`() = runBlocking {
        room.actAs("host")
        backend.setMuteAll(true)
        joinAs("m1")
        room.actAs("host") // only the host may lift Mute All (VOICE-03)
        backend.setMuteAll(false)
        room.actAs("m1")
        assertEquals(null, okOrReason(backend.setMicMuted(false)))
        assertFalse(participant("m1").micMuted)
    }

    @Test
    fun `granting an exception never unmutes`() = runBlocking {
        room.actAs("host")
        backend.setMuteAll(true)
        joinAs("m1")
        backend.addException("ai_s1") // VOICE-04: permission granted, mic stays muted
        assertTrue(participant("m1").micMuted)
        assertEquals(null, okOrReason(backend.setMicMuted(false))) // member may now unmute by tap
        assertFalse(participant("m1").micMuted)
    }

    @Test
    fun `withdrawing last exception mutes an open mic and restores restriction`() = runBlocking {
        room.actAs("host")
        backend.setMuteAll(true)
        joinAs("m1")
        backend.addException("ai_s1")
        backend.addException("round_r1")
        backend.setMicMuted(false) // member chose to speak
        backend.removeException("round_r1") // overlap: permission kept
        assertFalse(participant("m1").micMuted)
        backend.removeException("ai_s1") // last session ended
        assertTrue(participant("m1").micMuted) // R7: open track unpublished
        assertEquals("MUTED_BY_HOST", okOrReason(backend.setMicMuted(false)))
    }

    @Test
    fun `host keeps publish during Mute All`() = runBlocking {
        joinAs("host") // host must be in the call to control its own mic
        backend.setMuteAll(true)
        assertEquals(null, okOrReason(backend.setMicMuted(false)))
        assertFalse(participant("host").micMuted)
    }

    @Test
    fun `non-host permission change gives NOT_HOST`() = runBlocking {
        joinAs("m1")
        assertEquals("NOT_HOST", okOrReason(backend.setEnabled(false)))
        assertEquals("NOT_HOST", okOrReason(backend.setMuteAll(true)))
    }

    @Test
    fun `disable removes participants and join gives VOICE_DISABLED`() = runBlocking {
        joinAs("m1")
        room.actAs("host")
        backend.setEnabled(false)
        assertTrue(backend.participants.value.isEmpty())
        room.actAs("m1")
        assertEquals("VOICE_DISABLED", okOrReason(backend.join()))
    }

    @Test
    fun `exception removal is idempotent`() = runBlocking {
        backend.addException("ai_s1")
        backend.removeException("ai_s1")
        assertEquals(null, okOrReason(backend.removeException("ai_s1"))) // second remove: still Ok
        assertTrue(backend.state.value.exceptions.isEmpty())
    }

    @Test
    fun `provider unavailable leaves state unchanged`() = runBlocking {
        backend.failNext = "PROVIDER_UNAVAILABLE"
        assertEquals("PROVIDER_UNAVAILABLE", okOrReason(backend.join()))
        assertTrue(backend.participants.value.isEmpty())
    }

    @Test
    fun `failNext is consumed once`() = runBlocking {
        backend.failNext = "PROVIDER_UNAVAILABLE"
        backend.join()
        assertEquals(null, okOrReason(backend.join()))
    }

    @Test
    fun `not in the call - mic action rejected`() = runBlocking {
        room.actAs("m1")
        assertEquals("NOT_ACTIVE_MEMBER", okOrReason(backend.setMicMuted(false)))
    }

    @Test
    fun `reset clears everything`() = runBlocking {
        joinAs("m1")
        backend.addException("ai_s1")
        backend.failNext = "PROVIDER_UNAVAILABLE"
        backend.reset()
        assertTrue(backend.participants.value.isEmpty())
        assertTrue(backend.state.value.exceptions.isEmpty())
        assertNull(backend.failNext)
    }
}
