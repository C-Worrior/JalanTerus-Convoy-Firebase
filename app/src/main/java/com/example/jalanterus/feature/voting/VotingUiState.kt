package com.example.jalanterus.feature.voting

import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.vote.RoundDetail

/**
 * UI state contract for VOTE-01..VOTE-13.
 * Consumed by AH SENG's draft VotingDemoScreen and later by ANIQ's final voting UI.
 * Pending command status is kept strictly separate from confirmed backend state.
 */
data class VotingUiState(
    val currentUid: Uid? = null,
    val roomId: String? = null,
    val members: List<RoomMember> = emptyList(),
    val route: SharedRoute? = null,
    val activeRound: RoundDetail? = null,
    val lastRound: RoundDetail? = null,
    val nowMs: Long = 0L,
    val isPendingCommand: Boolean = false,
    val pendingCommandLabel: String? = null,
    val lastOutcomeMessage: String? = null,
    val lastRejectionReason: String? = null,
) {
    val isHost: Boolean
        get() = currentUid != null && members.any { it.uid == currentUid && it.role == RoomRole.HOST }

    /** Display-only countdown derived from authoritative expiresAtMs (VOTE-05). */
    val remainingVoteSec: Long?
        get() {
            val round = activeRound ?: return null
            if (round.status != RoundStatus.OPEN) return null
            return ((round.expiresAtMs - nowMs).coerceAtLeast(0L) + 999L) / 1_000L
        }

    /** True between expiresAtMs and recorded finalization (Stack §7: show "Closing..."). */
    val isClosing: Boolean
        get() {
            val round = activeRound ?: return false
            return round.status == RoundStatus.OPEN && nowMs >= round.expiresAtMs
        }

    /** Display-only countdown for the 2-minute Awaiting Host window (VOTE-12). */
    val remainingAwaitingHostSec: Long?
        get() {
            val round = activeRound ?: return null
            val expiry = round.awaitingHostExpiresAtMs ?: return null
            if (round.status != RoundStatus.AWAITING_HOST) return null
            return ((expiry - nowMs).coerceAtLeast(0L) + 999L) / 1_000L
        }

    /** Readable outcome string for UX-01 (never relies on colour or audio alone). */
    val latestOutcomeText: String?
        get() {
            val round = activeRound ?: lastRound ?: return null
            val tallyText = "${round.acceptCount} Accept, ${round.rejectCount} Reject, ${round.absentCount} did not vote"
            val applyText = when (round.applyStatus) {
                ApplyStatus.APPLYING -> " — Applying route…"
                ApplyStatus.APPLIED -> " — Applied (v${round.appliedRouteVersion ?: "?"})"
                ApplyStatus.APPLY_FAILED -> " — Apply Failed (${round.applyFailureReason ?: "retry available"})"
                null -> ""
            }
            return when (round.status) {
                RoundStatus.OPEN -> if (isClosing) "Closing… ($tallyText)" else "Open ($tallyText)"
                RoundStatus.APPROVED -> "Approved ($tallyText)$applyText"
                RoundStatus.REJECTED -> "Rejected ($tallyText) — Route unchanged"
                RoundStatus.AWAITING_HOST -> "Tie — Waiting for host ($tallyText)"
                RoundStatus.KEPT -> "Kept ($tallyText) — Route unchanged"
            }
        }
}