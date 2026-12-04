package com.example.jalanterus.feature.voting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.data.vote.HostFallbackDecision
import com.example.jalanterus.data.vote.ProposedChange
import com.example.jalanterus.data.vote.RoundDetail
import com.example.jalanterus.data.vote.VoteMode
import com.example.jalanterus.data.vote.VoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Voting state holder for VOTE-01..VOTE-13.
 * Depends only on [VoteRepository], [RoomContext], and a read-only clock flow so ANIQ can
 * replace VotingDemoScreen with the final UI without rewriting voting logic.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VotingViewModel(
    private val repository: VoteRepository,
    private val roomContext: RoomContext,
    private val nowMsFlow: StateFlow<Long>,
    initialRoomId: String? = null,
) : ViewModel() {

    private data class RoomVoteObservation(
        val members: List<RoomMember> = emptyList(),
        val route: SharedRoute? = null,
        val activeRound: RoundDetail? = null,
        val lastRound: RoundDetail? = null,
    )

    private data class LocalCommandState(
        val isPendingCommand: Boolean = false,
        val pendingCommandLabel: String? = null,
        val lastOutcomeMessage: String? = null,
        val lastRejectionReason: String? = null,
    )

    private val selectedRoomId = MutableStateFlow(initialRoomId)
    private val localState = MutableStateFlow(LocalCommandState())

    private val observation: Flow<RoomVoteObservation> = selectedRoomId.flatMapLatest { roomId ->
        if (roomId == null) {
            flowOf(RoomVoteObservation())
        } else {
            combine(
                roomContext.observeMembers(roomId),
                repository.observeRoute(roomId),
                repository.observeActiveRoundDetail(roomId),
                repository.observeLastRoundDetail(roomId),
            ) { members, route, activeRound, lastRound ->
                RoomVoteObservation(
                    members = members,
                    route = route,
                    activeRound = activeRound,
                    lastRound = lastRound,
                )
            }
        }
    }

    val uiState: StateFlow<VotingUiState> = combine(
        roomContext.currentUid,
        selectedRoomId,
        observation,
        nowMsFlow,
        localState,
    ) { uid, roomId, obs, nowMs, local ->
        VotingUiState(
            currentUid = uid,
            roomId = roomId,
            members = obs.members,
            route = obs.route,
            activeRound = obs.activeRound,
            lastRound = obs.lastRound,
            nowMs = nowMs,
            isPendingCommand = local.isPendingCommand,
            pendingCommandLabel = local.pendingCommandLabel,
            lastOutcomeMessage = local.lastOutcomeMessage,
            lastRejectionReason = local.lastRejectionReason,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VotingUiState(roomId = initialRoomId),
    )

    fun setRoomId(roomId: String?) {
        selectedRoomId.value = roomId
        localState.update { it.copy(lastOutcomeMessage = null, lastRejectionReason = null) }
    }

    fun setInitialRoute(
        destination: Place,
        stops: List<Place> = emptyList(),
        travelMode: TravelMode = TravelMode.DRIVE,
    ) {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Setting initial route…",
            action = { repository.setInitialRoute(roomId, destination, stops, travelMode) },
            onSuccess = { route ->
                localState.update {
                    it.copy(lastOutcomeMessage = "Initial route v${route.version} set (${route.destination.name}, ${route.travelMode})")
                }
            },
        )
    }

    fun proposeChange(
        change: ProposedChange,
        mode: VoteMode,
        durationSec: Int,
    ) {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Opening voting round…",
            action = { repository.startVote(roomId, change, mode, durationSec) },
            onSuccess = { started ->
                localState.update {
                    it.copy(lastOutcomeMessage = "Round ${started.roundId} opened (${mode.name}, ${durationSec}s)")
                }
            },
        )
    }

    fun submitAiRecommendation(
        aiSessionId: String,
        recommendationId: String,
        place: Place,
    ) {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Submitting AI recommendation…",
            action = { repository.submitAiRecommendation(roomId, aiSessionId, recommendationId, place) },
            onSuccess = { roundId ->
                localState.update {
                    it.copy(lastOutcomeMessage = "AI round $roundId opened with 0 automatic votes")
                }
            },
        )
    }

    fun castVote(choice: VoteChoice) {
        val roomId = selectedRoomId.value ?: return
        val roundId = uiState.value.activeRound?.roundId ?: uiState.value.lastRound?.roundId ?: return
        runCommand(
            label = "Sending vote…",
            action = { repository.castVote(roomId, roundId, choice) },
            onSuccess = {
                localState.update { it.copy(lastOutcomeMessage = "Vote confirmed: $choice") }
            },
        )
    }

    fun endVote() {
        val roomId = selectedRoomId.value ?: return
        val roundId = uiState.value.activeRound?.roundId ?: return
        runCommand(
            label = "Ending vote…",
            action = { repository.endVote(roomId, roundId) },
            onSuccess = { summary ->
                localState.update { it.copy(lastOutcomeMessage = "Host ended voting: ${summary.status}") }
            },
        )
    }

    fun resolveInconclusiveVote(decision: HostFallbackDecision) {
        val roomId = selectedRoomId.value ?: return
        val roundId = uiState.value.activeRound?.roundId ?: uiState.value.lastRound?.roundId ?: return
        runCommand(
            label = "Applying host decision…",
            action = { repository.resolveInconclusiveVote(roomId, roundId, decision) },
            onSuccess = { summary ->
                localState.update {
                    it.copy(lastOutcomeMessage = "Host chose $decision -> ${summary.status} (${summary.applyStatus ?: "done"})")
                }
            },
        )
    }

    fun retryRouteApply(targetRoundId: String? = null) {
        val roomId = selectedRoomId.value ?: return
        val roundId = targetRoundId ?: uiState.value.lastRound?.roundId ?: return
        runCommand(
            label = "Retrying route apply…",
            action = { repository.retryRouteApply(roomId, roundId) },
            onSuccess = { route ->
                localState.update {
                    it.copy(lastOutcomeMessage = "Retry applied route v${route.version} (${route.destination.name})")
                }
            },
        )
    }

    private fun <T> runCommand(
        label: String,
        action: suspend () -> CommandResult<T>,
        onSuccess: (T) -> Unit,
    ) {
        viewModelScope.launch {
            localState.update {
                it.copy(
                    isPendingCommand = true,
                    pendingCommandLabel = label,
                    lastRejectionReason = null,
                )
            }
            try {
                when (val result = action()) {
                    is CommandResult.Ok -> onSuccess(result.value)
                    is CommandResult.Rejected -> {
                        localState.update {
                            it.copy(
                                lastRejectionReason = result.reason,
                                lastOutcomeMessage = result.message ?: result.reason,
                            )
                        }
                    }
                }
            } finally {
                localState.update {
                    it.copy(
                        isPendingCommand = false,
                        pendingCommandLabel = null,
                    )
                }
            }
        }
    }
}