package com.example.jalanterus.data.vote

import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.ChangeType
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.ProposalSource
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.RoundSummary
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.room.RoomRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * DEMO/TEST ONLY — LOCAL SIMULATION: not real Cloud Functions, RTDB transactions, Cloud Tasks, or Routes API.
 *
 * Implements [VoteRepository] and [com.example.jalanterus.core.model.VotingGateway] for VOTE-01..VOTE-13,
 * AI-05, and AI-07.
 *
 * Production authority boundaries & open decisions:
 * - TODO(S1): Route computation and route tokens are simulated here; real Routes API is gated on spike S1.
 * - TODO(S5): Cloud Tasks deadline finalizer and 2-min Awaiting Host expiry are driven by FakeClock + lazy checks.
 * - TODO(U-02): Voice commands for duration and DONE VOTE remain Decision required; buttons work throughout.
 * - TODO(U-06): Frozen voters with LEFT participation stay eligible for castVote; owner confirmation pending.
 * - TODO(U-07): Individual vote visibility policy is Decision required; summary exposes aggregate counts + myVote.
 * - TODO(U-12): Change types are SET_DESTINATION, ADD_STOP, REMOVE_STOP; reorder is TBD.
 * - TODO(U-25): Host selects travelMode at setInitialRoute; fixed for the room in v1.
 * - TODO(U-27): AI rounds default to TIMED / 30 s unless changed later.
 * - TODO(U-28): Proposals before an initial route exists are refused with ROUTE_NOT_SET.
 */
class FakeVoteBackend(
    private val roomContext: RoomContext,
    private val clock: FakeClock,
    private val onRoutePublished: (roomId: String, route: SharedRoute) -> Unit = { _, _ -> },
) : VoteRepository {

    private data class StoredRound(
        val roundId: String,
        val roomId: String,
        val source: ProposalSource,
        val proposerUid: Uid?,
        val aiSessionId: String?,
        val recommendationId: String?,
        val change: ProposedChange,
        val mode: VoteMode,
        val durationSec: Int,
        val openedAtMs: Long,
        val expiresAtMs: Long,
        val status: RoundStatus,
        val eligibleVoters: Set<Uid>,
        val votes: Map<Uid, VoteChoice>,
        val closedAtMs: Long? = null,
        val closedBy: ClosedBy? = null,
        val baseRouteVersion: Int,
        val awaitingHostExpiresAtMs: Long? = null,
        val hostDecision: HostFallbackDecision? = null,
        val applyStatus: ApplyStatus? = null,
        val applyAttempts: Int = 0,
        val appliedRouteVersion: Int? = null,
        val applyFailureReason: String? = null,
    )

    private data class RoomVoteState(
        val route: SharedRoute? = null,
        val activeRoundId: String? = null,
        val lastRoundId: String? = null,
        val rounds: Map<String, StoredRound> = emptyMap(),
        val requestIdToRoundId: Map<String, String> = emptyMap(),
        val recommendationIdToRoundId: Map<String, String> = emptyMap(),
    )

    private data class BackendSnapshot(
        val rooms: Map<String, RoomVoteState> = emptyMap(),
        val nextRoundSeq: Int = 1,
        val nextRouteSeq: Int = 1,
    )

    private val lock = Any()
    private val liveState = MutableStateFlow(BackendSnapshot())
    private val observedState = MutableStateFlow(BackendSnapshot())

    // Simulation controls (AH-SENG-Development-Guide.md §7)
    @Volatile var failNextReason: String? = null
    @Volatile var latencyMs: Long = 0L
    @Volatile var failNextRouteCalc: Boolean = false
    @Volatile var alwaysFailRouteCalc: Boolean = false

    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    fun setOffline(isOffline: Boolean) {
        synchronized(lock) {
            _offline.value = isOffline
            if (!isOffline) {
                observedState.value = liveState.value
            }
        }
    }

    fun reset() {
        synchronized(lock) {
            failNextReason = null
            latencyMs = 0L
            failNextRouteCalc = false
            alwaysFailRouteCalc = false
            _offline.value = false
            val empty = BackendSnapshot()
            liveState.value = empty
            observedState.value = empty
        }
    }

    // --- Commands ---

    override suspend fun setInitialRoute(
        roomId: String,
        destination: Place,
        stops: List<Place>,
        travelMode: TravelMode,
    ): CommandResult<SharedRoute> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            checkForcedFailure()?.let { return@synchronized it }
            if (_offline.value) return@synchronized offlineRejected()
            val uid = roomContext.currentUid.value ?: return@synchronized authRequired()

            val caller = members.firstOrNull { it.uid == uid }
            if (caller == null || caller.participation != Participation.ACTIVE) {
                return@synchronized notActiveMember()
            }
            if (caller.role != RoomRole.HOST) {
                return@synchronized notHost("Only the host can set the initial route.")
            }

            val snap = liveState.value
            val roomState = snap.rooms[roomId] ?: RoomVoteState()
            if (roomState.route != null) {
                return@synchronized CommandResult.Rejected(
                    reason = "ROUTE_ALREADY_SET",
                    message = "Initial route is already set. Use proposals for later changes.",
                )
            }

            if (destination.placeId.isBlank() || stops.any { it.placeId.isBlank() }) {
                return@synchronized CommandResult.Rejected(
                    reason = "PLACE_UNRESOLVED",
                    message = "Destination and stops must resolve to valid place IDs.",
                )
            }

            val hostFix = locations[uid]
            if (!RoomRules.isHostFixValid(hostFix, clock.now())) {
                return@synchronized CommandResult.Rejected(
                    reason = "HOST_LOCATION_UNAVAILABLE",
                    message = "Host location is unavailable or stale. Wait for a fresh fix and retry.",
                )
            }

            if (consumeRouteCalcFailure()) {
                return@synchronized CommandResult.Rejected(
                    reason = "PROVIDER_UNAVAILABLE",
                    message = "Route calculation failed. Retry setting the initial route.",
                )
            }

            val routeId = "route-${snap.nextRouteSeq}"
            val newRoute = computeSimulatedRoute(
                routeId = routeId,
                version = 1,
                origin = hostFix!!.position,
                destination = destination,
                stops = stops,
                travelMode = travelMode,
            )

            val updatedRoom = roomState.copy(route = newRoute)
            commitLocked(
                snap.copy(
                    rooms = snap.rooms + (roomId to updatedRoom),
                    nextRouteSeq = snap.nextRouteSeq + 1,
                ),
            )
            onRoutePublished(roomId, newRoute)
            CommandResult.Ok(newRoute)
        }
    }

    override suspend fun startVote(
        roomId: String,
        change: ProposedChange,
        mode: VoteMode,
        durationSec: Int,
        requestId: String?,
    ): CommandResult<StartedRound> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            openRoundLocked(
                roomId = roomId,
                source = ProposalSource.MEMBER,
                change = change,
                mode = mode,
                durationSec = durationSec,
                requestId = requestId,
                aiSessionId = null,
                recommendationId = null,
                members = members,
                locations = locations,
            )
        }
    }

    override suspend fun submitAiRecommendation(
        roomId: String,
        aiSessionId: String,
        recommendationId: String,
        place: Place,
    ): CommandResult<String> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            // TODO(U-27): AI rounds default to TIMED / 30 s and SET_DESTINATION.
            val result = openRoundLocked(
                roomId = roomId,
                source = ProposalSource.AI,
                change = ProposedChange(ChangeType.SET_DESTINATION, place),
                mode = VoteMode.TIMED,
                durationSec = VoteRepository.DEFAULT_DURATION_SEC,
                requestId = null,
                aiSessionId = aiSessionId,
                recommendationId = recommendationId,
                members = members,
                locations = locations,
            )
            when (result) {
                is CommandResult.Ok -> CommandResult.Ok(result.value.roundId)
                is CommandResult.Rejected -> result
            }
        }
    }

    override suspend fun castVote(
        roomId: String,
        roundId: String,
        choice: VoteChoice,
    ): CommandResult<Unit> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            checkForcedFailure()?.let { return@synchronized it }
            if (_offline.value) return@synchronized offlineRejected()
            val uid = roomContext.currentUid.value ?: return@synchronized authRequired()

            // Lazy finalization before checking vote acceptance (VOTE-03, VOTE-05, S5).
            val hostOrigin = findHostOrigin(members, locations)
            runDueTimersLocked(roomId, hostOrigin)

            val snap = liveState.value
            val roomState = snap.rooms[roomId] ?: return@synchronized roundNotFound()
            val round = roomState.rounds[roundId] ?: return@synchronized roundNotFound()

            if (round.status != RoundStatus.OPEN) {
                return@synchronized CommandResult.Rejected(
                    reason = "ROUND_CLOSED",
                    message = "Voting has closed with outcome ${round.status}.",
                )
            }

            // VOTE-04 / VOTE-03: membership on the frozen list is the sole voter gate (TODO(U-06)).
            if (uid !in round.eligibleVoters) {
                return@synchronized CommandResult.Rejected(
                    reason = "NOT_ELIGIBLE",
                    message = "You were not on the frozen voter list. You can vote in the next round.",
                )
            }

            val existing = round.votes[uid]
            if (existing != null) {
                return@synchronized if (existing == choice) {
                    CommandResult.Ok(Unit) // Idempotent retry (VOTE-03, AT-08)
                } else {
                    CommandResult.Rejected(
                        reason = "VOTE_FINAL",
                        message = "Your first accepted vote ($existing) is final and cannot be changed.",
                    )
                }
            }

            val updatedRound = round.copy(votes = round.votes + (uid to choice))
            val updatedRoom = roomState.copy(rounds = roomState.rounds + (roundId to updatedRound))
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
            CommandResult.Ok(Unit)
        }
    }

    override suspend fun endVote(
        roomId: String,
        roundId: String,
    ): CommandResult<RoundSummary> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            checkForcedFailure()?.let { return@synchronized it }
            if (_offline.value) return@synchronized offlineRejected()
            val uid = roomContext.currentUid.value ?: return@synchronized authRequired()

            val caller = members.firstOrNull { it.uid == uid }
            if (caller == null || caller.role != RoomRole.HOST) {
                return@synchronized notHost("Only the host can close Free Control early.")
            }

            val hostOrigin = findHostOrigin(members, locations)
            runDueTimersLocked(roomId, hostOrigin)

            val snap = liveState.value
            val roomState = snap.rooms[roomId] ?: return@synchronized roundNotFound()
            val round = roomState.rounds[roundId] ?: return@synchronized roundNotFound()

            if (round.status != RoundStatus.OPEN) {
                return@synchronized CommandResult.Rejected(
                    reason = "ROUND_CLOSED",
                    message = "Round is already closed (${round.status}).",
                )
            }
            if (round.mode != VoteMode.FREE) {
                return@synchronized CommandResult.Rejected(
                    reason = "INVALID_MODE",
                    message = "Only Free Control rounds can be closed early.",
                )
            }

            val closed = finalizeOpenRoundLocked(roomId, roundId, ClosedBy.HOST, hostOrigin)
                ?: return@synchronized roundNotFound()
            CommandResult.Ok(toSummary(closed, uid))
        }
    }

    override suspend fun resolveInconclusiveVote(
        roomId: String,
        roundId: String,
        decision: HostFallbackDecision,
    ): CommandResult<RoundSummary> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            checkForcedFailure()?.let { return@synchronized it }
            if (_offline.value) return@synchronized offlineRejected()
            val uid = roomContext.currentUid.value ?: return@synchronized authRequired()

            val caller = members.firstOrNull { it.uid == uid }
            if (caller == null || caller.role != RoomRole.HOST) {
                return@synchronized notHost("Only the host can resolve a tied vote.")
            }

            val hostOrigin = findHostOrigin(members, locations)
            runDueTimersLocked(roomId, hostOrigin)

            val snap = liveState.value
            val roomState = snap.rooms[roomId] ?: return@synchronized roundNotFound()
            val round = roomState.rounds[roundId] ?: return@synchronized roundNotFound()

            if (round.status != RoundStatus.AWAITING_HOST) {
                return@synchronized CommandResult.Rejected(
                    reason = "NOT_AWAITING_HOST",
                    message = "Round is not awaiting a host decision (status: ${round.status}).",
                )
            }

            when (decision) {
                HostFallbackDecision.KEEP -> {
                    val keptRound = round.copy(
                        status = RoundStatus.KEPT,
                        hostDecision = HostFallbackDecision.KEEP,
                    )
                    val releasedSlot = if (roomState.activeRoundId == roundId) null else roomState.activeRoundId
                    val updatedRoom = roomState.copy(
                        activeRoundId = releasedSlot,
                        lastRoundId = roundId,
                        rounds = roomState.rounds + (roundId to keptRound),
                    )
                    commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
                    CommandResult.Ok(toSummary(keptRound, uid))
                }

                HostFallbackDecision.APPROVE -> {
                    val approvedRound = round.copy(
                        status = RoundStatus.APPROVED,
                        hostDecision = HostFallbackDecision.APPROVE,
                    )
                    val updatedRoom = roomState.copy(
                        rounds = roomState.rounds + (roundId to approvedRound),
                    )
                    commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
                    applyApprovedRouteLocked(roomId, roundId, hostOrigin)
                    val finalRound = liveState.value.rooms[roomId]?.rounds?.get(roundId) ?: approvedRound
                    CommandResult.Ok(toSummary(finalRound, uid))
                }
            }
        }
    }

    override suspend fun retryRouteApply(
        roomId: String,
        roundId: String,
    ): CommandResult<SharedRoute> {
        simulateLatency()
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()

        return synchronized(lock) {
            checkForcedFailure()?.let { return@synchronized it }
            if (_offline.value) return@synchronized offlineRejected()
            val uid = roomContext.currentUid.value ?: return@synchronized authRequired()

            val caller = members.firstOrNull { it.uid == uid }
            if (caller == null || caller.role != RoomRole.HOST) {
                return@synchronized notHost("Only the host can trigger a manual route-apply retry.")
            }

            val hostOrigin = findHostOrigin(members, locations)
            retryApplyInternalLocked(roomId, roundId, hostOrigin)
        }
    }

    /**
     * Simulates Cloud Tasks dispatching `finalizeVote` or `expireAwaitingHost` when [FakeClock] advances (S5).
     * Safe to call repeatedly; idempotent.
     */
    suspend fun runDueTimers(roomId: String) {
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()
        val hostOrigin = findHostOrigin(members, locations)
        synchronized(lock) {
            runDueTimersLocked(roomId, hostOrigin)
        }
    }

    /** Simulates backend automatic route-apply retry task (VOTE-13, retry count/backoff TBD). */
    suspend fun runAutomaticRouteRetry(roomId: String, roundId: String): CommandResult<SharedRoute> {
        val members = roomContext.observeMembers(roomId).first()
        val locations = roomContext.observeLocations(roomId).first()
        val hostOrigin = findHostOrigin(members, locations)
        return synchronized(lock) {
            retryApplyInternalLocked(roomId, roundId, hostOrigin)
        }
    }

    // --- Observers ---

    override fun observeActiveRound(roomId: String): Flow<RoundSummary?> {
        return combine(observedState, roomContext.currentUid) { snap, uid ->
            val roomState = snap.rooms[roomId] ?: return@combine null
            val activeId = roomState.activeRoundId ?: return@combine null
            val round = roomState.rounds[activeId] ?: return@combine null
            toSummary(round, uid)
        }
    }

    override fun observeActiveRoundDetail(roomId: String): Flow<RoundDetail?> {
        return combine(observedState, roomContext.currentUid) { snap, uid ->
            val roomState = snap.rooms[roomId] ?: return@combine null
            val activeId = roomState.activeRoundId ?: return@combine null
            val round = roomState.rounds[activeId] ?: return@combine null
            toDetail(round, uid)
        }
    }

    override fun observeLastRoundDetail(roomId: String): Flow<RoundDetail?> {
        return combine(observedState, roomContext.currentUid) { snap, uid ->
            val roomState = snap.rooms[roomId] ?: return@combine null
            val lastId = roomState.lastRoundId ?: return@combine null
            val round = roomState.rounds[lastId] ?: return@combine null
            toDetail(round, uid)
        }
    }

    override fun observeRoute(roomId: String): Flow<SharedRoute?> {
        return combine(observedState, roomContext.currentUid) { snap, uid ->
            if (uid == null) return@combine null
            snap.rooms[roomId]?.route
        }
    }

    // --- Internal state transitions (always called inside synchronized(lock)) ---

    private fun openRoundLocked(
        roomId: String,
        source: ProposalSource,
        change: ProposedChange,
        mode: VoteMode,
        durationSec: Int,
        requestId: String?,
        aiSessionId: String?,
        recommendationId: String?,
        members: List<RoomMember>,
        locations: Map<Uid, com.example.jalanterus.core.model.LocationFix>,
    ): CommandResult<StartedRound> {
        checkForcedFailure()?.let { return it }
        if (_offline.value) return offlineRejected()
        val uid = roomContext.currentUid.value ?: return authRequired()

        val caller = members.firstOrNull { it.uid == uid }
        if (caller == null || caller.participation != Participation.ACTIVE) {
            return notActiveMember()
        }

        if (durationSec !in VoteRepository.MIN_DURATION_SEC..VoteRepository.MAX_DURATION_SEC) {
            return CommandResult.Rejected(
                reason = "INVALID_DURATION",
                message = "Voting duration must be between ${VoteRepository.MIN_DURATION_SEC} and ${VoteRepository.MAX_DURATION_SEC} seconds.",
            )
        }
        if (change.place.placeId.isBlank()) {
            return CommandResult.Rejected(
                reason = "PLACE_UNRESOLVED",
                message = "Proposed place must resolve to a valid place ID.",
            )
        }

        // Lazy finalization / expiry before slot check (VOTE-11, VOTE-12).
        val hostOrigin = findHostOrigin(members, locations)
        runDueTimersLocked(roomId, hostOrigin)

        val snap = liveState.value
        val roomState = snap.rooms[roomId] ?: RoomVoteState()

        // Idempotency checks (VOTE-01 requestId, AI-05 recommendationId).
        if (requestId != null) {
            val existingId = roomState.requestIdToRoundId[requestId]
            val existingRound = existingId?.let { roomState.rounds[it] }
            if (existingRound != null) {
                return CommandResult.Ok(StartedRound(existingRound.roundId, existingRound.expiresAtMs))
            }
        }
        if (recommendationId != null) {
            val existingId = roomState.recommendationIdToRoundId[recommendationId]
            val existingRound = existingId?.let { roomState.rounds[it] }
            if (existingRound != null) {
                return CommandResult.Ok(StartedRound(existingRound.roundId, existingRound.expiresAtMs))
            }
        }

        // TODO(U-28): Refuse proposals until the host sets an initial route (VOTE-10).
        val currentRoute = roomState.route ?: return CommandResult.Rejected(
            reason = "ROUTE_NOT_SET",
            message = "Host must set the initial route before proposals can open.",
        )

        if (change.type == ChangeType.REMOVE_STOP &&
            currentRoute.stops.none { it.placeId == change.place.placeId }
        ) {
            return CommandResult.Rejected(
                reason = "INVALID_CHANGE",
                message = "Cannot remove a stop that is not on the current route.",
            )
        }

        // VOTE-11 / ADR-11: single active round slot per room.
        val currentActiveId = roomState.activeRoundId
        if (currentActiveId != null) {
            return CommandResult.Rejected(
                reason = "ROUND_BUSY",
                message = currentActiveId,
            )
        }

        val eligibleVoters = members
            .filter { it.participation == Participation.ACTIVE }
            .map { it.uid }
            .toSet()

        val initialVotes = when (source) {
            ProposalSource.MEMBER -> mapOf(uid to VoteChoice.ACCEPT) // VOTE-01
            ProposalSource.AI -> emptyMap() // AI-07: no automatic vote
        }

        val nowMs = clock.now()
        val expiresAtMs = nowMs + durationSec * 1_000L
        val roundId = "round-${snap.nextRoundSeq}"

        val newRound = StoredRound(
            roundId = roundId,
            roomId = roomId,
            source = source,
            proposerUid = if (source == ProposalSource.MEMBER) uid else null,
            aiSessionId = aiSessionId,
            recommendationId = recommendationId,
            change = change,
            mode = mode,
            durationSec = durationSec,
            openedAtMs = nowMs,
            expiresAtMs = expiresAtMs,
            status = RoundStatus.OPEN,
            eligibleVoters = eligibleVoters,
            votes = initialVotes,
            baseRouteVersion = currentRoute.version,
        )

        val updatedReqMap = if (requestId != null) {
            roomState.requestIdToRoundId + (requestId to roundId)
        } else {
            roomState.requestIdToRoundId
        }
        val updatedRecMap = if (recommendationId != null) {
            roomState.recommendationIdToRoundId + (recommendationId to roundId)
        } else {
            roomState.recommendationIdToRoundId
        }

        val updatedRoom = roomState.copy(
            activeRoundId = roundId,
            lastRoundId = roundId,
            rounds = roomState.rounds + (roundId to newRound),
            requestIdToRoundId = updatedReqMap,
            recommendationIdToRoundId = updatedRecMap,
        )
        commitLocked(
            snap.copy(
                rooms = snap.rooms + (roomId to updatedRoom),
                nextRoundSeq = snap.nextRoundSeq + 1,
            ),
        )
        return CommandResult.Ok(StartedRound(roundId, expiresAtMs))
    }

    private fun runDueTimersLocked(roomId: String, hostOrigin: LatLng?) {
        val roomState = liveState.value.rooms[roomId] ?: return
        val activeId = roomState.activeRoundId ?: return
        val round = roomState.rounds[activeId] ?: return
        val nowMs = clock.now()

        if (round.status == RoundStatus.OPEN && nowMs >= round.expiresAtMs) {
            finalizeOpenRoundLocked(roomId, activeId, ClosedBy.DEADLINE, hostOrigin)
            return
        }

        if (round.status == RoundStatus.AWAITING_HOST &&
            round.awaitingHostExpiresAtMs != null &&
            nowMs >= round.awaitingHostExpiresAtMs
        ) {
            val snap = liveState.value
            val latestRoom = snap.rooms[roomId] ?: return
            val latestRound = latestRoom.rounds[activeId] ?: return
            if (latestRound.status != RoundStatus.AWAITING_HOST) return

            val keptRound = latestRound.copy(status = RoundStatus.KEPT)
            val releasedSlot = if (latestRoom.activeRoundId == activeId) null else latestRoom.activeRoundId
            val updatedRoom = latestRoom.copy(
                activeRoundId = releasedSlot,
                lastRoundId = activeId,
                rounds = latestRoom.rounds + (activeId to keptRound),
            )
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
        }
    }

    private fun finalizeOpenRoundLocked(
        roomId: String,
        roundId: String,
        closedBy: ClosedBy,
        hostOrigin: LatLng?,
    ): StoredRound? {
        val snap = liveState.value
        val roomState = snap.rooms[roomId] ?: return null
        val round = roomState.rounds[roundId] ?: return null
        if (round.status != RoundStatus.OPEN) return round

        val nowMs = clock.now()
        val tally = Tally.evaluate(round.eligibleVoters, round.votes)

        return when (tally.outcome) {
            RoundStatus.APPROVED -> {
                val approved = round.copy(
                    status = RoundStatus.APPROVED,
                    closedAtMs = nowMs,
                    closedBy = closedBy,
                )
                val updatedRoom = roomState.copy(
                    lastRoundId = roundId,
                    rounds = roomState.rounds + (roundId to approved),
                )
                commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
                applyApprovedRouteLocked(roomId, roundId, hostOrigin)
                liveState.value.rooms[roomId]?.rounds?.get(roundId) ?: approved
            }

            RoundStatus.REJECTED -> {
                val rejected = round.copy(
                    status = RoundStatus.REJECTED,
                    closedAtMs = nowMs,
                    closedBy = closedBy,
                )
                val releasedSlot = if (roomState.activeRoundId == roundId) null else roomState.activeRoundId
                val updatedRoom = roomState.copy(
                    activeRoundId = releasedSlot,
                    lastRoundId = roundId,
                    rounds = roomState.rounds + (roundId to rejected),
                )
                commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
                rejected
            }

            else -> {
                val awaiting = round.copy(
                    status = RoundStatus.AWAITING_HOST,
                    closedAtMs = nowMs,
                    closedBy = closedBy,
                    awaitingHostExpiresAtMs = nowMs + VoteRepository.AWAITING_HOST_TIMEOUT_MS,
                )
                val updatedRoom = roomState.copy(
                    lastRoundId = roundId,
                    rounds = roomState.rounds + (roundId to awaiting),
                )
                commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
                awaiting
            }
        }
    }

    private fun retryApplyInternalLocked(
        roomId: String,
        roundId: String,
        hostOrigin: LatLng?,
    ): CommandResult<SharedRoute> {
        val snap = liveState.value
        val roomState = snap.rooms[roomId] ?: return roundNotFound()
        val round = roomState.rounds[roundId] ?: return roundNotFound()
        val currentRoute = roomState.route ?: return CommandResult.Rejected(
            reason = "ROUTE_NOT_SET",
            message = "No active route exists for this room.",
        )

        if (round.status != RoundStatus.APPROVED) {
            return CommandResult.Rejected(
                reason = "INVALID_CHANGE",
                message = "Only approved rounds can be applied (status: ${round.status}).",
            )
        }
        if (round.applyStatus == ApplyStatus.APPLIED) {
            return CommandResult.Ok(currentRoute) // Idempotent no-op (VOTE-09)
        }
        if (currentRoute.version != round.baseRouteVersion) {
            return CommandResult.Rejected(
                reason = "ROUTE_OBSOLETE",
                message = "Route has changed since this round was approved (v${round.baseRouteVersion} vs v${currentRoute.version}).",
            )
        }
        return applyApprovedRouteLocked(roomId, roundId, hostOrigin)
    }

    private fun applyApprovedRouteLocked(
        roomId: String,
        roundId: String,
        hostOrigin: LatLng?,
    ): CommandResult<SharedRoute> {
        val snap = liveState.value
        val roomState = snap.rooms[roomId] ?: return roundNotFound()
        val round = roomState.rounds[roundId] ?: return roundNotFound()
        val currentRoute = roomState.route ?: return CommandResult.Rejected(
            reason = "ROUTE_NOT_SET",
            message = "No active route exists for this room.",
        )

        if (round.applyStatus == ApplyStatus.APPLIED) {
            return CommandResult.Ok(currentRoute)
        }
        if (currentRoute.version != round.baseRouteVersion) {
            val releasedSlot = if (roomState.activeRoundId == roundId) null else roomState.activeRoundId
            val obsoleteRound = round.copy(
                applyStatus = ApplyStatus.APPLY_FAILED,
                applyFailureReason = "ROUTE_OBSOLETE",
            )
            commitLocked(
                snap.copy(
                    rooms = snap.rooms + (
                        roomId to roomState.copy(
                            activeRoundId = releasedSlot,
                            rounds = roomState.rounds + (roundId to obsoleteRound),
                        )
                        ),
                ),
            )
            return CommandResult.Rejected(
                reason = "ROUTE_OBSOLETE",
                message = "Route version changed since approval.",
            )
        }

        // Transition to APPLYING (VOTE-13).
        val applyingRound = round.copy(
            applyStatus = ApplyStatus.APPLYING,
            applyAttempts = round.applyAttempts + 1,
            applyFailureReason = null,
        )
        commitLocked(
            snap.copy(
                rooms = snap.rooms + (
                    roomId to roomState.copy(
                        rounds = roomState.rounds + (roundId to applyingRound),
                    )
                    ),
            ),
        )

        // Derive new destination & stops (VOTE-09, Proposed U-12).
        val derived = deriveWaypoints(currentRoute, round.change)
        if (derived == null) {
            val latestSnap = liveState.value
            val latestRoom = latestSnap.rooms[roomId] ?: return roundNotFound()
            val releasedSlot = if (latestRoom.activeRoundId == roundId) null else latestRoom.activeRoundId
            val failedRound = applyingRound.copy(
                applyStatus = ApplyStatus.APPLY_FAILED,
                applyFailureReason = "INVALID_CHANGE",
            )
            commitLocked(
                latestSnap.copy(
                    rooms = latestSnap.rooms + (
                        roomId to latestRoom.copy(
                            activeRoundId = releasedSlot,
                            rounds = latestRoom.rounds + (roundId to failedRound),
                        )
                        ),
                ),
            )
            return CommandResult.Rejected(
                reason = "INVALID_CHANGE",
                message = "Target stop is no longer on the route.",
            )
        }

        // Simulate Routes API calculation (VOTE-13, S1).
        if (consumeRouteCalcFailure()) {
            val latestSnap = liveState.value
            val latestRoom = latestSnap.rooms[roomId] ?: return roundNotFound()
            val releasedSlot = if (latestRoom.activeRoundId == roundId) null else latestRoom.activeRoundId
            val failedRound = applyingRound.copy(
                applyStatus = ApplyStatus.APPLY_FAILED,
                applyFailureReason = "PROVIDER_UNAVAILABLE",
            )
            commitLocked(
                latestSnap.copy(
                    rooms = latestSnap.rooms + (
                        roomId to latestRoom.copy(
                            activeRoundId = releasedSlot,
                            rounds = latestRoom.rounds + (roundId to failedRound),
                        )
                        ),
                ),
            )
            return CommandResult.Rejected(
                reason = "PROVIDER_UNAVAILABLE",
                message = "Route calculation failed. Previous route kept; retry to apply.",
            )
        }

        val latestSnap = liveState.value
        val latestRoom = latestSnap.rooms[roomId] ?: return roundNotFound()
        val newVersion = currentRoute.version + 1
        val newRoute = computeSimulatedRoute(
            routeId = currentRoute.routeId,
            version = newVersion,
            origin = hostOrigin ?: currentRoute.origin,
            destination = derived.first,
            stops = derived.second,
            travelMode = currentRoute.travelMode,
        )
        val appliedRound = applyingRound.copy(
            applyStatus = ApplyStatus.APPLIED,
            appliedRouteVersion = newVersion,
            applyFailureReason = null,
        )
        val releasedSlot = if (latestRoom.activeRoundId == roundId) null else latestRoom.activeRoundId
        commitLocked(
            latestSnap.copy(
                rooms = latestSnap.rooms + (
                    roomId to latestRoom.copy(
                        route = newRoute,
                        activeRoundId = releasedSlot,
                        lastRoundId = roundId,
                        rounds = latestRoom.rounds + (roundId to appliedRound),
                    )
                    ),
            ),
        )
        onRoutePublished(roomId, newRoute)
        return CommandResult.Ok(newRoute)
    }

    private fun deriveWaypoints(
        current: SharedRoute,
        change: ProposedChange,
    ): Pair<Place, List<Place>>? {
        return when (change.type) {
            ChangeType.SET_DESTINATION -> change.place to current.stops
            ChangeType.ADD_STOP -> {
                val mutable = current.stops.toMutableList()
                val idx = change.stopIndex?.coerceIn(0, mutable.size) ?: mutable.size
                mutable.add(idx, change.place)
                current.destination to mutable.toList()
            }
            ChangeType.REMOVE_STOP -> {
                val idx = current.stops.indexOfFirst { it.placeId == change.place.placeId }
                if (idx < 0) return null
                val mutable = current.stops.toMutableList()
                mutable.removeAt(idx)
                current.destination to mutable.toList()
            }
        }
    }

    private fun computeSimulatedRoute(
        routeId: String,
        version: Int,
        origin: LatLng?,
        destination: Place,
        stops: List<Place>,
        travelMode: TravelMode,
    ): SharedRoute {
        val baseEta = if (travelMode == TravelMode.TWO_WHEELER) 2_100 else 2_700
        val etaSec = baseEta + stops.size * 420
        return SharedRoute(
            routeId = routeId,
            version = version,
            destination = destination,
            stops = stops,
            origin = origin,
            polyline = "sim-polyline-v$version-${destination.placeId}-${stops.size}stops",
            etaSec = etaSec,
            travelMode = travelMode,
        )
    }

    private fun findHostOrigin(
        members: List<RoomMember>,
        locations: Map<Uid, com.example.jalanterus.core.model.LocationFix>,
    ): LatLng? {
        val hostUid = members.firstOrNull { it.role == RoomRole.HOST }?.uid ?: return null
        val fix = locations[hostUid] ?: return null
        return if (RoomRules.isHostFixValid(fix, clock.now())) fix.position else null
    }

    private fun toSummary(round: StoredRound, viewerUid: Uid?): RoundSummary {
        val tally = Tally.evaluate(round.eligibleVoters, round.votes)
        return RoundSummary(
            roundId = round.roundId,
            source = round.source,
            changeType = round.change.type,
            place = round.change.place,
            status = round.status,
            expiresAtMs = round.expiresAtMs,
            acceptCount = tally.acceptCount,
            rejectCount = tally.rejectCount,
            iAmEligible = viewerUid != null && viewerUid in round.eligibleVoters,
            myVote = viewerUid?.let { round.votes[it] },
            applyStatus = round.applyStatus,
        )
    }

    private fun toDetail(round: StoredRound, viewerUid: Uid?): RoundDetail {
        val tally = Tally.evaluate(round.eligibleVoters, round.votes)
        return RoundDetail(
            summary = toSummary(round, viewerUid),
            mode = round.mode,
            durationSec = round.durationSec,
            openedAtMs = round.openedAtMs,
            closedAtMs = round.closedAtMs,
            closedBy = round.closedBy,
            eligibleVoters = round.eligibleVoters,
            absentCount = tally.absentCount,
            baseRouteVersion = round.baseRouteVersion,
            awaitingHostExpiresAtMs = round.awaitingHostExpiresAtMs,
            hostDecision = round.hostDecision,
            applyAttempts = round.applyAttempts,
            appliedRouteVersion = round.appliedRouteVersion,
            applyFailureReason = round.applyFailureReason,
        )
    }

    private fun commitLocked(next: BackendSnapshot) {
        liveState.value = next
        if (!_offline.value) {
            observedState.value = next
        }
    }

    private suspend fun simulateLatency() {
        val ms = latencyMs
        if (ms > 0L) delay(ms)
    }

    private fun checkForcedFailure(): CommandResult.Rejected? {
        val reason = failNextReason ?: return null
        failNextReason = null
        return CommandResult.Rejected(reason = reason, message = "Simulated failure: $reason")
    }

    private fun consumeRouteCalcFailure(): Boolean {
        if (alwaysFailRouteCalc) return true
        if (failNextRouteCalc) {
            failNextRouteCalc = false
            return true
        }
        return false
    }

    private fun offlineRejected() = CommandResult.Rejected(
        reason = "PROVIDER_UNAVAILABLE",
        message = "Device is offline. Reconnect and retry.",
    )

    private fun authRequired() = CommandResult.Rejected(
        reason = "AUTH_REQUIRED",
        message = "Sign in before using room voting.",
    )

    private fun notActiveMember() = CommandResult.Rejected(
        reason = "NOT_ACTIVE_MEMBER",
        message = "Only active room members can perform this action.",
    )

    private fun notHost(message: String) = CommandResult.Rejected(
        reason = "NOT_HOST",
        message = message,
    )

    private fun roundNotFound() = CommandResult.Rejected(
        reason = "ROUND_NOT_FOUND",
        message = "Voting round not found.",
    )
}