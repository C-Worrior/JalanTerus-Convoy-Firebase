package com.example.jalanterus.feature.access

import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.ChangeType
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.CommandResult.Ok
import com.example.jalanterus.core.model.CommandResult.Rejected
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.ProposalSource
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.RoundSummary
import com.example.jalanterus.core.model.VoteChoice

/*
 * SIMULATED backend for the UX-01..UX-04 demo. It stands in for AH SENG's voting, KHAI's SOS,
 * DANISH's music and ANIQ's Co-Pilot commands only so every control can be exercised with taps.
 * It is NOT their business logic; final screens consume the owners' real ViewModels instead.
 */

enum class DemoRole { HOST, MEMBER }
enum class SosSender { ME, ALI }
enum class CopilotProposalStatus { PENDING, APPROVED, DECLINED }

data class ChatLine(val fromAi: Boolean, val text: String)

data class SosIncident(
    val sender: SosSender,
    val type: String,
    val active: Boolean = true,
    val statusText: String,
)

data class AccessDemoState(
    val role: DemoRole = DemoRole.HOST,
    val durationSec: Int = AccessDemoLogic.DEFAULT_DURATION,
    val round: RoundSummary? = null,
    val closedByHost: Boolean = false,
    val chat: List<ChatLine> = listOf(ChatLine(true, AccessDemoLogic.FIRST_AI_LINE)),
    val aiAudioMuted: Boolean = false,
    val sos: SosIncident? = null,
    val sosEndArmed: Boolean = false,
    val copilot: CopilotProposalStatus = CopilotProposalStatus.PENDING,
    val voiceNote: String? = null,
    val musicPlaying: Boolean = false,
    val track: Int = 1,
)

object AccessDemoLogic {
    const val ELIGIBLE = 6
    const val DEFAULT_DURATION = 30
    val DURATIONS = listOf(15, 30, 60, 90, 120) // UX-01: default 30 s, range 15-120 s
    // TODO(U-08) emergency type list is Decision required; these are placeholders.
    val SOS_TYPES = listOf("Breakdown", "Medical", "Accident", "Other")
    const val FIRST_AI_LINE = "What kind of place does the group want? (food, fuel, rest stop…)"

    private val demoPlace = Place("demo-tapah", "Tapah R&R", LatLng(4.19, 101.26))

    fun selectDuration(s: AccessDemoState, sec: Int): CommandResult<AccessDemoState> =
        if (sec in 15..120) Ok(s.copy(durationSec = sec)) else Rejected("INVALID_DURATION")

    /** Opens a round with 4 scripted votes (2-2) so your vote decides, and abstaining gives a host fallback. */
    fun startVote(s: AccessDemoState, nowMs: Long): CommandResult<AccessDemoState> {
        if (s.durationSec !in 15..120) return Rejected("INVALID_DURATION")
        if (s.round?.status == RoundStatus.OPEN) return Rejected("ROUND_BUSY")
        val round = RoundSummary(
            roundId = "r$nowMs", source = ProposalSource.MEMBER, changeType = ChangeType.ADD_STOP,
            place = demoPlace, status = RoundStatus.OPEN, expiresAtMs = nowMs + s.durationSec * 1000L,
            acceptCount = 2, rejectCount = 2, iAmEligible = true, myVote = null, applyStatus = null,
        )
        return Ok(s.copy(round = round, closedByHost = false))
    }

    fun castVote(s: AccessDemoState, choice: VoteChoice, nowMs: Long): CommandResult<AccessDemoState> {
        val r = s.round ?: return Rejected("ROUND_NOT_FOUND")
        if (r.status != RoundStatus.OPEN || nowMs >= r.expiresAtMs) return Rejected("ROUND_CLOSED")
        if (r.myVote == choice) return Ok(s) // idempotent retry or double tap
        if (r.myVote != null) return Rejected("VOTE_FINAL")
        val voted = if (choice == VoteChoice.ACCEPT) r.copy(acceptCount = r.acceptCount + 1)
        else r.copy(rejectCount = r.rejectCount + 1)
        return Ok(s.copy(round = voted.copy(myVote = choice)))
    }

    fun endVoting(s: AccessDemoState): CommandResult<AccessDemoState> {
        if (s.role != DemoRole.HOST) return Rejected("NOT_HOST")
        val r = s.round ?: return Rejected("ROUND_NOT_FOUND")
        if (r.status != RoundStatus.OPEN) return Rejected("ROUND_CLOSED")
        return Ok(s.copy(round = finalize(r), closedByHost = true))
    }

    fun hostResolve(s: AccessDemoState, approve: Boolean): CommandResult<AccessDemoState> {
        if (s.role != DemoRole.HOST) return Rejected("NOT_HOST")
        val r = s.round ?: return Rejected("ROUND_NOT_FOUND")
        if (r.status != RoundStatus.AWAITING_HOST) return Rejected("NOT_AWAITING_HOST")
        val done = if (approve) r.copy(status = RoundStatus.APPROVED, applyStatus = ApplyStatus.APPLIED)
        else r.copy(status = RoundStatus.KEPT)
        return Ok(s.copy(round = done))
    }

    /** Deadline reached: close the round (the real backend does this; the UI shows "Closing…" meanwhile). */
    fun tick(s: AccessDemoState, nowMs: Long): AccessDemoState {
        val r = s.round ?: return s
        return if (r.status == RoundStatus.OPEN && nowMs >= r.expiresAtMs) s.copy(round = finalize(r)) else s
    }

    private fun finalize(r: RoundSummary): RoundSummary = when {
        r.acceptCount > r.rejectCount -> r.copy(status = RoundStatus.APPROVED, applyStatus = ApplyStatus.APPLIED)
        r.acceptCount < r.rejectCount -> r.copy(status = RoundStatus.REJECTED)
        else -> r.copy(status = RoundStatus.AWAITING_HOST)
    }

    /** AI text path (UX-01, UX-02): every reply is text; audio is optional and mutable per device. */
    fun sendChat(s: AccessDemoState, text: String): CommandResult<AccessDemoState> {
        val t = text.trim()
        if (t.isEmpty()) return Rejected("INVALID_INPUT")
        val reply = when (t) {
            "Yes, let's go" -> "Okay, sending Tapah R&R to the group vote."
            "Suggest another place" -> "Noted. Any preference for budget or area?"
            else -> "Got it: \"$t\". Anything else, like budget or area?"
        }
        return Ok(s.copy(chat = s.chat + ChatLine(false, t) + ChatLine(true, reply)))
    }

    fun sendSos(s: AccessDemoState, type: String): CommandResult<AccessDemoState> {
        if (s.sos?.active == true) return Ok(s) // one active incident in the demo; repeat tap is idempotent
        return Ok(s.copy(sos = SosIncident(SosSender.ME, type, statusText = "SOS active: you, $type. Help requested."), sosEndArmed = false))
    }

    fun incomingSos(s: AccessDemoState): AccessDemoState =
        s.copy(sos = SosIncident(SosSender.ALI, "Breakdown", statusText = "Help needed: Ali, Breakdown"), sosEndArmed = false)

    fun respondSos(s: AccessDemoState, response: String): CommandResult<AccessDemoState> {
        val sos = s.sos?.takeIf { it.active } ?: return Rejected("SOS_NOT_ACTIVE")
        if (sos.sender == SosSender.ME) return Rejected("NOT_ELIGIBLE")
        return Ok(s.copy(sos = sos.copy(statusText = "Help needed: Ali, ${sos.type}. You: $response")))
    }

    /** Sender ends with "Problem Resolved" or "Cancel SOS". */
    fun senderEndSos(s: AccessDemoState, how: String): CommandResult<AccessDemoState> {
        val sos = s.sos?.takeIf { it.active } ?: return Rejected("SOS_NOT_ACTIVE")
        if (sos.sender != SosSender.ME) return Rejected("NOT_SOS_AUTHORITY")
        return Ok(s.copy(sos = sos.copy(active = false, statusText = "SOS ended by you: $how")))
    }

    /** Host ends someone else's SOS: the one deliberate confirmation tap (SOS-05, UX-04 R7). */
    fun hostEndSos(s: AccessDemoState): CommandResult<AccessDemoState> {
        val sos = s.sos?.takeIf { it.active } ?: return Rejected("SOS_NOT_ACTIVE")
        if (s.role != DemoRole.HOST) return Rejected("NOT_SOS_AUTHORITY")
        if (!s.sosEndArmed) return Rejected("CONFIRMATION_REQUIRED")
        return Ok(s.copy(sos = sos.copy(active = false, statusText = "SOS ended by host"), sosEndArmed = false))
    }

    /** UX-03: the ONLY path that approves a Co-Pilot change. Called from the Approve/Decline tap handler only. */
    fun driverDecision(s: AccessDemoState, approve: Boolean): CommandResult<AccessDemoState> {
        if (s.role != DemoRole.HOST) return Rejected("NOT_DRIVER") // demo: "host" switch doubles as the driver
        if (s.copilot != CopilotProposalStatus.PENDING) return Rejected("PROPOSAL_NOT_PENDING")
        return Ok(s.copy(copilot = if (approve) CopilotProposalStatus.APPROVED else CopilotProposalStatus.DECLINED))
    }

    /**
     * UX-03 R6: speech never approves a Co-Pilot change. There is deliberately no approve intent here.
     * TODO(U-02) voice grammar for voting/duration/End Voting is Decision required; until then voice only shows text.
     */
    fun onVoiceTranscript(s: AccessDemoState, transcript: String): AccessDemoState =
        s.copy(voiceNote = "Heard \"$transcript\". Voice can't approve Co-Pilot changes. Tap Approve or Decline.")

    fun music(s: AccessDemoState, action: String): CommandResult<AccessDemoState> {
        if (s.role != DemoRole.HOST) return Rejected("NOT_HOST")
        return Ok(
            when (action) {
                "play" -> s.copy(musicPlaying = true)
                "pause" -> s.copy(musicPlaying = false)
                else -> s.copy(track = s.track + 1)
            }
        )
    }
}
