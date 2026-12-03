package com.example.jalanterus.data.sos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SOS-05 authority matrix: sender / host x confirmation flag / other member / already ended. */
class SosRulesTest {

    private fun activeIncident(senderUid: String = "sender") = SosIncident(
        incidentId = "inc-1", senderUid = senderUid, senderName = "Sara",
        activationLocation = null, createdAtMs = 0L,
    )

    @Test fun `sender can end own incident without confirmation`() {
        val d = SosRules.endDecision("sender", activeIncident(), actorIsHost = false, hostConfirmed = false)
        assertTrue(d is EndSosDecision.Allowed)
    }

    @Test fun `host with confirmation can end`() {
        val d = SosRules.endDecision("host", activeIncident(), actorIsHost = true, hostConfirmed = true)
        assertTrue(d is EndSosDecision.Allowed)
    }

    @Test fun `host without confirmation gets CONFIRMATION_REQUIRED`() {
        val d = SosRules.endDecision("host", activeIncident(), actorIsHost = true, hostConfirmed = false)
        assertEquals("CONFIRMATION_REQUIRED", (d as EndSosDecision.Denied).reason)
    }

    @Test fun `other member gets NOT_SOS_AUTHORITY`() {
        val d = SosRules.endDecision("m1", activeIncident(), actorIsHost = false, hostConfirmed = true)
        assertEquals("NOT_SOS_AUTHORITY", (d as EndSosDecision.Denied).reason)
    }

    @Test fun `already ended returns SOS_NOT_ACTIVE`() {
        val ended = activeIncident().copy(status = SosStatus.RESOLVED)
        val d = SosRules.endDecision("sender", ended, actorIsHost = false, hostConfirmed = false)
        assertEquals("SOS_NOT_ACTIVE", (d as EndSosDecision.Denied).reason)
    }

    @Test fun `host who is the sender ends as sender`() {
        // Host-sender: actorIsHost true but actor == sender -> allowed even without flag.
        val d = SosRules.endDecision("host", activeIncident(senderUid = "host"), actorIsHost = true, hostConfirmed = false)
        assertTrue(d is EndSosDecision.Allowed)
    }
}
