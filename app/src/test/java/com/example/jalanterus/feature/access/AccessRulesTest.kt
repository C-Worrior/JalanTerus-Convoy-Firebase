package com.example.jalanterus.feature.access

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.ui.components.countdownText
import com.example.jalanterus.ui.components.reasonText
import com.example.jalanterus.ui.components.roundOutcomeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessRulesTest {
    private val t0 = 1_000_000L

    private fun <T> ok(r: CommandResult<T>): T = (r as? CommandResult.Ok)?.value ?: error("expected Ok, got $r")
    private fun reason(r: CommandResult<*>): String = (r as CommandResult.Rejected).reason

    private fun opened(role: DemoRole = DemoRole.HOST) = ok(AccessDemoLogic.startVote(AccessDemoState(role = role), t0))

    @Test fun `UX-01 outcome is readable text with tally and non-voters`() {
        val s = ok(AccessDemoLogic.castVote(opened(), VoteChoice.ACCEPT, t0))
        val closed = AccessDemoLogic.tick(s, t0 + 30_000)
        assertEquals(
            "Approved 3-2, 1 did not vote. Route updated",
            roundOutcomeText(closed.round!!, AccessDemoLogic.ELIGIBLE),
        )
    }

    @Test fun `UX-01 countdown is text and shows Closing at deadline`() {
        assertEquals("30 s left", countdownText(t0 + 30_000, t0))
        assertEquals("1 s left", countdownText(t0 + 1, t0))
        assertEquals("Closing…", countdownText(t0, t0))
    }

    @Test fun `UX-01 duration defaults to 30 and only 15-120 is accepted`() {
        assertEquals(30, AccessDemoState().durationSec)
        assertEquals("INVALID_DURATION", reason(AccessDemoLogic.selectDuration(AccessDemoState(), 10)))
        assertEquals("INVALID_DURATION", reason(AccessDemoLogic.selectDuration(AccessDemoState(), 121)))
        assertEquals(15, ok(AccessDemoLogic.selectDuration(AccessDemoState(), 15)).durationSec)
        assertEquals(t0 + 30_000, opened().round!!.expiresAtMs)
    }

    @Test fun `UX-01 host End Voting closes early, member is rejected`() {
        assertEquals("NOT_HOST", reason(AccessDemoLogic.endVoting(opened(DemoRole.MEMBER))))
        val s = ok(AccessDemoLogic.endVoting(ok(AccessDemoLogic.castVote(opened(), VoteChoice.REJECT, t0))))
        assertEquals(RoundStatus.REJECTED, s.round!!.status)
        assertTrue(roundOutcomeText(s.round, AccessDemoLogic.ELIGIBLE, s.closedByHost).contains("Closed early by host"))
    }

    @Test fun `tie waits for host, then single-tap Keep resolves`() {
        val tied = AccessDemoLogic.tick(opened(), t0 + 30_000)
        assertEquals(RoundStatus.AWAITING_HOST, tied.round!!.status)
        assertTrue(roundOutcomeText(tied.round, AccessDemoLogic.ELIGIBLE).endsWith("Waiting for host"))
        assertEquals(RoundStatus.KEPT, ok(AccessDemoLogic.hostResolve(tied, approve = false)).round!!.status)
    }

    @Test fun `double tap vote is idempotent and a changed vote is rejected`() {
        val once = ok(AccessDemoLogic.castVote(opened(), VoteChoice.ACCEPT, t0))
        assertEquals(once, ok(AccessDemoLogic.castVote(once, VoteChoice.ACCEPT, t0)))
        assertEquals("VOTE_FINAL", reason(AccessDemoLogic.castVote(once, VoteChoice.REJECT, t0)))
        assertEquals("ROUND_BUSY", reason(AccessDemoLogic.startVote(once, t0)))
    }

    @Test fun `UX-03 spoken approve never approves a Co-Pilot proposal, only the driver tap does`() {
        val heard = AccessDemoLogic.onVoiceTranscript(AccessDemoState(), "approve")
        assertEquals(CopilotProposalStatus.PENDING, heard.copilot)
        assertEquals("NOT_DRIVER", reason(AccessDemoLogic.driverDecision(heard.copy(role = DemoRole.MEMBER), true)))
        val approved = ok(AccessDemoLogic.driverDecision(heard, true))
        assertEquals(CopilotProposalStatus.APPROVED, approved.copilot)
        assertEquals("PROPOSAL_NOT_PENDING", reason(AccessDemoLogic.driverDecision(approved, true)))
    }

    @Test fun `UX-02 AI works by text and quick replies, every reply is text`() {
        val s = ok(AccessDemoLogic.sendChat(AccessDemoState(aiAudioMuted = true), "Suggest another place"))
        assertTrue(s.chat.last().fromAi && s.chat.last().text.isNotBlank())
        assertEquals("INVALID_INPUT", reason(AccessDemoLogic.sendChat(AccessDemoState(), "  ")))
    }

    @Test fun `host ending another member's SOS needs exactly one confirmation tap`() {
        val incoming = AccessDemoLogic.incomingSos(AccessDemoState())
        assertEquals("CONFIRMATION_REQUIRED", reason(AccessDemoLogic.hostEndSos(incoming)))
        assertEquals("NOT_SOS_AUTHORITY", reason(AccessDemoLogic.hostEndSos(incoming.copy(role = DemoRole.MEMBER, sosEndArmed = true))))
        assertFalse(ok(AccessDemoLogic.hostEndSos(incoming.copy(sosEndArmed = true))).sos!!.active)
    }

    @Test fun `rejection reasons are plain text, unknown codes still readable`() {
        assertEquals("Only the host can do that.", reasonText("NOT_HOST"))
        assertEquals("Couldn't complete that (SOMETHING_NEW).", reasonText("SOMETHING_NEW"))
    }
}
