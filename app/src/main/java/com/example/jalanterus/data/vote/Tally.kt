package com.example.jalanterus.data.vote

import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.core.model.VoteChoice

/**
 * Result of closing a voting round under VOTE-07 (most-votes-wins, no quorum).
 *
 * `outcome` is always one of [RoundStatus.APPROVED], [RoundStatus.REJECTED], or
 * [RoundStatus.AWAITING_HOST].
 */
data class TallyResult(
    val acceptCount: Int,
    val rejectCount: Int,
    val absentCount: Int,
    val outcome: RoundStatus,
)

/**
 * Pure reference tally logic for VOTE-07 (LOCAL SIMULATION ONLY).
 *
 * Production authority boundary: the trusted copy must live in `functions/src/lib/tally.ts`
 * and run inside the backend round finalization transaction (ADR-10). Android clients must
 * never compute authoritative vote outcomes.
 */
object Tally {
    fun evaluate(
        eligibleVoters: Set<Uid>,
        votes: Map<Uid, VoteChoice>,
    ): TallyResult {
        var acceptCount = 0
        var rejectCount = 0

        // Defensively count only votes cast by UIDs on the frozen eligibleVoters list (VOTE-02, VOTE-07).
        for (uid in eligibleVoters) {
            when (votes[uid]) {
                VoteChoice.ACCEPT -> acceptCount++
                VoteChoice.REJECT -> rejectCount++
                null -> Unit
            }
        }

        val absentCount = eligibleVoters.size - acceptCount - rejectCount
        val outcome = when {
            acceptCount > rejectCount -> RoundStatus.APPROVED
            rejectCount > acceptCount -> RoundStatus.REJECTED
            else -> RoundStatus.AWAITING_HOST
        }

        return TallyResult(
            acceptCount = acceptCount,
            rejectCount = rejectCount,
            absentCount = absentCount,
            outcome = outcome,
        )
    }
}