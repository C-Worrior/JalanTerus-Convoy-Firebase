package com.example.jalanterus.feature.voting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.ChangeType
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.FakeRoomBackend
import com.example.jalanterus.data.room.JoinVia
import com.example.jalanterus.data.room.RoomFixtures
import com.example.jalanterus.data.room.RoomRef
import com.example.jalanterus.data.vote.FakeVoteBackend
import com.example.jalanterus.data.vote.HostFallbackDecision
import com.example.jalanterus.data.vote.ProposedChange
import com.example.jalanterus.data.vote.VoteMode
import com.example.jalanterus.ui.components.LargeActionButton
import kotlinx.coroutines.launch

private val DEMO_PLACES = listOf(
    Place("place-ipoh", "Ipoh Old Town", LatLng(4.5960, 101.0780)),
    Place("place-tapah", "Tapah R&R", LatLng(4.1980, 101.2310)),
    Place("place-rawang", "Rawang R&R", LatLng(3.3210, 101.5760)),
    Place("place-cameron", "Cameron Highlands", LatLng(4.4700, 101.3780)),
)

private val DEMO_USERS: List<Pair<Uid?, String>> = listOf(
    RoomFixtures.HOST_UID to "host",
    "m1" to "m1",
    "m2" to "m2",
    "m3" to "m3",
    "m4" to "m4",
    "m5" to "m5",
    RoomFixtures.NEWCOMER_UID to "newcomer",
    null to "Signed out",
)

/**
 * DRAFT DEMO SCREEN ONLY (replaceable by ANIQ; guide §2.3).
 * Exercises VOTE-01..VOTE-13, AI-05, AI-07 against FakeRoomBackend, FakeVoteBackend, and FakeClock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VotingDemoScreen(
    viewModel: VotingViewModel,
    roomBackend: FakeRoomBackend,
    voteBackend: FakeVoteBackend,
    clock: FakeClock,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val offline by voteBackend.offline.collectAsState()
    val scope = rememberCoroutineScope()

    var roomCode by remember { mutableStateOf<String?>(null) }
    var selectedPlace by remember { mutableStateOf(DEMO_PLACES[1]) } // Tapah R&R
    var selectedChangeType by remember { mutableStateOf(ChangeType.ADD_STOP) }
    var selectedMode by remember { mutableStateOf(VoteMode.TIMED) }
    var selectedDurationSec by remember { mutableIntStateOf(30) }
    var failNextCalc by remember { mutableStateOf(false) }
    var aiCounter by remember { mutableIntStateOf(1) }
    var simNote by remember { mutableStateOf<String?>(null) }

    suspend fun seedEightVoterRoom() {
        roomBackend.reset()
        voteBackend.reset()
        failNextCalc = false

        roomBackend.actAs(RoomFixtures.HOST_UID)
        val created = (
            roomBackend.createRoom(
                name = "KL -> Ipoh Convoy",
                entryMode = EntryMode.ANYONE_WITH_LINK,
                fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
            ) as CommandResult.Ok
            ).value
        roomCode = created.code

        // Join 7 members (m1..m7) -> 8 eligible voters total for AT-07 (3 Accept, 2 Reject, 3 absent).
        for (i in 1..7) {
            roomBackend.actAs("m$i")
            roomBackend.requestJoin(
                roomRef = RoomRef.ByCode(created.code),
                via = JoinVia.CODE,
                fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
            )
        }
        roomBackend.actAs(RoomFixtures.HOST_UID)
        viewModel.setRoomId(created.roomId)
        simNote = "Seeded 8 active voters (host + m1..m7). Newcomer is outside the room."
    }

    LaunchedEffect(Unit) {
        if (state.roomId == null) {
            seedEightVoterRoom()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Voting Demo (VOTE-01 to VOTE-13, draft)", style = MaterialTheme.typography.headlineSmall)
        Text(
            "LOCAL SIMULATION: not real Firebase, Cloud Tasks, or Routes API",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )

        // --- Simulation controls ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Acting As (Current UID: ${state.currentUid ?: "Signed out"})", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((uid, label) in DEMO_USERS) {
                        FilterChip(
                            selected = state.currentUid == uid,
                            onClick = { roomBackend.actAs(uid) },
                            label = { Text(label) },
                        )
                    }
                }

                Text("Clock & Fault Controls", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            clock.advanceBy(10_000L)
                            simNote = "Advanced clock +10 s"
                        },
                        label = { Text("+10 s") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            clock.advanceBy(30_000L)
                            simNote = "Advanced clock +30 s (tap Run Timers or cast late vote)"
                        },
                        label = { Text("+30 s") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            clock.advanceBy(120_000L)
                            simNote = "Advanced clock +2 min (Awaiting Host expiry)"
                        },
                        label = { Text("+2 min") },
                    )
                    FilterChip(
                        selected = failNextCalc,
                        onClick = {
                            failNextCalc = !failNextCalc
                            voteBackend.failNextRouteCalc = failNextCalc
                        },
                        label = { Text("Fail Next Route Calc: ${if (failNextCalc) "ON" else "OFF"}") },
                    )
                    FilterChip(
                        selected = offline,
                        onClick = {
                            val next = !offline
                            roomBackend.setOffline(next)
                            voteBackend.setOffline(next)
                        },
                        label = { Text(if (offline) "Offline: ON" else "Offline: OFF") },
                    )
                }

                LargeActionButton(
                    text = "Run Due Timers (Simulate Cloud Tasks)",
                    secondary = true,
                    onClick = {
                        val roomId = state.roomId ?: return@LargeActionButton
                        scope.launch {
                            voteBackend.runDueTimers(roomId)
                            failNextCalc = voteBackend.failNextRouteCalc
                            simNote = "Ran due timers at ${clock.now()}"
                        }
                    },
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val code = roomCode ?: return@FilterChip
                            scope.launch {
                                val prev = state.currentUid
                                roomBackend.actAs(RoomFixtures.NEWCOMER_UID)
                                roomBackend.requestJoin(
                                    roomRef = RoomRef.ByCode(code),
                                    via = JoinVia.CODE,
                                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
                                )
                                roomBackend.actAs(prev)
                                simNote = "Newcomer joined room (ineligible for any already-open round)"
                            }
                        },
                        label = { Text("Join Newcomer") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            val roomId = state.roomId ?: return@FilterChip
                            scope.launch {
                                roomBackend.leaveRoom(roomId)
                                simNote = "${state.currentUid} left room (frozen vote eligibility preserved)"
                            }
                        },
                        label = { Text("Leave Room (Current)") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            val roomId = state.roomId ?: return@FilterChip
                            scope.launch {
                                roomBackend.rejoinRoom(roomId)
                                simNote = "${state.currentUid} rejoined room"
                            }
                        },
                        label = { Text("Rejoin (Current)") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = { scope.launch { seedEightVoterRoom() } },
                        label = { Text("Reset 8-Voter Fixture") },
                    )
                }

                if (simNote != null) {
                    Text(simNote!!, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // --- Command feedback (pending vs confirmed) ---
        if (state.isPendingCommand || state.lastOutcomeMessage != null || state.lastRejectionReason != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.isPendingCommand) {
                        Text(state.pendingCommandLabel ?: "Sending…", style = MaterialTheme.typography.titleSmall)
                    }
                    if (state.lastRejectionReason != null) {
                        Text(
                            "Rejected [${state.lastRejectionReason}]",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (state.lastOutcomeMessage != null) {
                        Text(state.lastOutcomeMessage!!, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // --- Canonical Route (VOTE-10, VOTE-09) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Canonical Shared Route (VOTE-10 / VOTE-09)", style = MaterialTheme.typography.titleMedium)
                val route = state.route
                if (route == null) {
                    Text("No initial route set yet. Only host can set v1 without a vote.")
                } else {
                    val stopsText = if (route.stops.isEmpty()) "None" else route.stops.joinToString { it.name }
                    Text("Version: v${route.version} | Mode: ${route.travelMode} | ETA: ${(route.etaSec ?: 0) / 60} min")
                    Text("Destination: ${route.destination.name}")
                    Text("Stops: $stopsText")
                }
                LargeActionButton(
                    text = "Host: Set Initial Route (Ipoh Old Town, DRIVE)",
                    onClick = { viewModel.setInitialRoute(DEMO_PLACES[0], emptyList(), TravelMode.DRIVE) },
                )
            }
        }

        // --- Propose Change (VOTE-01, VOTE-05, VOTE-11, AI-05, AI-07) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Propose Route Change (VOTE-01 / VOTE-05 / VOTE-11)", style = MaterialTheme.typography.titleMedium)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (type in ChangeType.entries) {
                        FilterChip(
                            selected = selectedChangeType == type,
                            onClick = { selectedChangeType = type },
                            label = { Text(type.name) },
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (place in DEMO_PLACES) {
                        FilterChip(
                            selected = selectedPlace.placeId == place.placeId,
                            onClick = { selectedPlace = place },
                            label = { Text(place.name) },
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mode in VoteMode.entries) {
                        FilterChip(
                            selected = selectedMode == mode,
                            onClick = { selectedMode = mode },
                            label = { Text(mode.name) },
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (sec in listOf(14, 15, 30, 60, 120, 121)) {
                        FilterChip(
                            selected = selectedDurationSec == sec,
                            onClick = { selectedDurationSec = sec },
                            label = { Text("${sec}s") },
                        )
                    }
                }

                LargeActionButton(
                    text = "Propose ${selectedChangeType.name}: ${selectedPlace.name} (${selectedMode.name}, ${selectedDurationSec}s)",
                    onClick = {
                        viewModel.proposeChange(
                            change = ProposedChange(selectedChangeType, selectedPlace),
                            mode = selectedMode,
                            durationSec = selectedDurationSec,
                        )
                    },
                )

                LargeActionButton(
                    text = "Submit AI Recommendation (0 automatic votes, AI-07)",
                    secondary = true,
                    onClick = {
                        val recId = "rec-$aiCounter"
                        aiCounter++
                        viewModel.submitAiRecommendation(
                            aiSessionId = "ai-demo",
                            recommendationId = recId,
                            place = selectedPlace,
                        )
                    },
                )
            }
        }

        // --- Active / Last Round Card (VOTE-02..09, 12, 13) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Active / Latest Round", style = MaterialTheme.typography.titleMedium)
                val round = state.activeRound ?: state.lastRound
                if (round == null) {
                    Text("No voting rounds yet.")
                } else {
                    Text("Round: ${round.roundId} | Source: ${round.source} | Mode: ${round.mode}")
                    Text("Change: ${round.changeType} -> ${round.place.name}")
                    Text("Outcome: ${state.latestOutcomeText.orEmpty()}", style = MaterialTheme.typography.titleSmall)

                    if (round.status == RoundStatus.OPEN) {
                        val countdownText = if (state.isClosing) "Closing…" else "${state.remainingVoteSec ?: 0} s remaining"
                        Text("Countdown (display-only): $countdownText")
                    }
                    if (round.status == RoundStatus.AWAITING_HOST) {
                        Text("Host fallback expires in: ${state.remainingAwaitingHostSec ?: 0} s")
                    }

                    Text(
                        "Frozen voters (${round.eligibleVoters.size}): ${round.eligibleVoters.sorted().joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        if (round.iAmEligible) {
                            "My eligibility: Eligible | My vote: ${round.myVote ?: "Not voted yet"}"
                        } else {
                            "My eligibility: Not on frozen list — You can vote in the next round"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )

                    HorizontalDivider()

                    LargeActionButton(
                        text = "Vote ACCEPT",
                        onClick = { viewModel.castVote(VoteChoice.ACCEPT) },
                    )
                    LargeActionButton(
                        text = "Vote REJECT",
                        secondary = true,
                        onClick = { viewModel.castVote(VoteChoice.REJECT) },
                    )
                    LargeActionButton(
                        text = "Host: End Voting (Free Control / DONE VOTE)",
                        secondary = true,
                        onClick = { viewModel.endVote() },
                    )
                    LargeActionButton(
                        text = "Host Fallback: Approve Change",
                        onClick = { viewModel.resolveInconclusiveVote(HostFallbackDecision.APPROVE) },
                    )
                    LargeActionButton(
                        text = "Host Fallback: Keep Current Route",
                        secondary = true,
                        onClick = { viewModel.resolveInconclusiveVote(HostFallbackDecision.KEEP) },
                    )

                    if (round.applyStatus == ApplyStatus.APPLY_FAILED) {
                        LargeActionButton(
                            text = "Host: Retry Route Apply (VOTE-13)",
                            onClick = { viewModel.retryRouteApply(round.roundId) },
                        )
                    }
                }
            }
        }
    }
}