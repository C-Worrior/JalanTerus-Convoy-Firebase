package com.example.jalanterus.data.vote

import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.ChangeType
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.ProposalSource
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.RoundSummary
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.core.model.VotingGateway
import kotlinx.coroutines.flow.Flow

enum class VoteMode {
    TIMED,
    FREE,
}

enum class ClosedBy {
    DEADLINE,
    HOST,
}

enum class HostFallbackDecision {
    APPROVE,
    KEEP,
}

/** Proposed change payload (Proposed, U-12). */
data class ProposedChange(
    val type: ChangeType,
    val place: Place,
    val stopIndex: Int? = null,
)

data class StartedRound(
    val roundId: String,
    val expiresAtMs: Long,
)

/**
 * Extended round view for AH SENG's draft VotingDemoScreen and ANIQ's final voting UI.
 * Wraps the shared [RoundSummary] contract with mode, electorate, and expiry details.
 */
data class RoundDetail(
    val summary: RoundSummary,
    val mode: VoteMode,
    val durationSec: Int,
    val openedAtMs: Long,
    val closedAtMs: Long?,
    val closedBy: ClosedBy?,
    val eligibleVoters: Set<Uid>,
    val absentCount: Int,
    val baseRouteVersion: Int,
    val awaitingHostExpiresAtMs: Long?,
    val hostDecision: HostFallbackDecision?,
    val applyAttempts: Int,
    val appliedRouteVersion: Int?,
    val applyFailureReason: String?,
) {
    val roundId: String get() = summary.roundId
    val status: RoundStatus get() = summary.status
    val applyStatus: ApplyStatus? get() = summary.applyStatus
    val source: ProposalSource get() = summary.source
    val changeType: ChangeType get() = summary.changeType
    val place: Place get() = summary.place
    val expiresAtMs: Long get() = summary.expiresAtMs
    val acceptCount: Int get() = summary.acceptCount
    val rejectCount: Int get() = summary.rejectCount
    val iAmEligible: Boolean get() = summary.iAmEligible
    val myVote: VoteChoice? get() = summary.myVote
}

/**
 * Full route-and-voting command contract for VOTE-01..VOTE-13.
 * Extends [VotingGateway] so one implementation serves both VotingViewModel and ANIQ's AI assistant.
 */
interface VoteRepository : VotingGateway {
    suspend fun setInitialRoute(
        roomId: String,
        destination: Place,
        stops: List<Place> = emptyList(),
        travelMode: TravelMode = TravelMode.DRIVE,
    ): CommandResult<SharedRoute>

    suspend fun startVote(
        roomId: String,
        change: ProposedChange,
        mode: VoteMode = VoteMode.TIMED,
        durationSec: Int = DEFAULT_DURATION_SEC,
        requestId: String? = null,
    ): CommandResult<StartedRound>

    suspend fun endVote(
        roomId: String,
        roundId: String,
    ): CommandResult<RoundSummary>

    suspend fun resolveInconclusiveVote(
        roomId: String,
        roundId: String,
        decision: HostFallbackDecision,
    ): CommandResult<RoundSummary>

    suspend fun retryRouteApply(
        roomId: String,
        roundId: String,
    ): CommandResult<SharedRoute>

    fun observeActiveRoundDetail(roomId: String): Flow<RoundDetail?>

    fun observeLastRoundDetail(roomId: String): Flow<RoundDetail?>

    fun observeRoute(roomId: String): Flow<SharedRoute?>

    companion object {
        const val MIN_DURATION_SEC: Int = 15
        const val MAX_DURATION_SEC: Int = 120
        const val DEFAULT_DURATION_SEC: Int = 30
        const val AWAITING_HOST_TIMEOUT_MS: Long = 120_000L // 2 minutes (VOTE-12)
    }
}