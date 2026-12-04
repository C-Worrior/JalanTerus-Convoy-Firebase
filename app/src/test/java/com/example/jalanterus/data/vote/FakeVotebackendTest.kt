package com.example.jalanterus.data.vote

import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.ChangeType
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.ProposalSource
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.VoteChoice
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.FakeRoomBackend
import com.example.jalanterus.data.room.JoinVia
import com.example.jalanterus.data.room.RoomFixtures
import com.example.jalanterus.data.room.RoomRef
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeVoteBackendTest {

    private lateinit var clock: FakeClock
    private lateinit var roomBackend: FakeRoomBackend
    private lateinit var voteBackend: FakeVoteBackend
    private lateinit var roomId: String
    private lateinit var roomCode: String

    private val ipoh = Place("place-ipoh", "Ipoh Old Town", LatLng(4.5960, 101.0780))
    private val tapah = Place("place-tapah", "Tapah R&R", LatLng(4.1980, 101.2310))
    private val rawang = Place("place-rawang", "Rawang R&R", LatLng(3.3210, 101.5760))
    private val cameron = Place("place-cameron", "Cameron Highlands", LatLng(4.4700, 101.3780))

    @Before
    fun setUp() {
        runBlocking {
            clock = FakeClock(startMs = 1_700_000_000_000L)
            roomBackend = FakeRoomBackend(clock = clock)
            voteBackend = FakeVoteBackend(roomContext = roomBackend, clock = clock)

            roomBackend.actAs(RoomFixtures.HOST_UID)
            val created = (
                roomBackend.createRoom(
                    name = "Vote Test Convoy",
                    entryMode = EntryMode.ANYONE_WITH_LINK,
                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
                ) as CommandResult.Ok
                ).value
            roomId = created.roomId
            roomCode = created.code

            for (uid in listOf(RoomFixtures.MEMBER_1_UID, RoomFixtures.MEMBER_2_UID)) {
                roomBackend.actAs(uid)
                roomBackend.requestJoin(
                    roomRef = RoomRef.ByCode(roomCode),
                    via = JoinVia.CODE,
                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
                )
            }
            roomBackend.actAs(RoomFixtures.HOST_UID)
        }
    }

    private suspend fun setInitialRouteV1() {
        roomBackend.actAs(RoomFixtures.HOST_UID)
        val res = voteBackend.setInitialRoute(roomId, destination = ipoh, stops = emptyList(), travelMode = TravelMode.DRIVE)
        assertTrue("Expected Ok setting initial route, got $res", res is CommandResult.Ok)
    }

    // --- VOTE-10 / AT-34: Initial route ---

    @Test
    fun setInitialRoute_hostOnly_once_andProposalRefusedBeforeRouteExists() = runBlocking {
        // Proposal before any route exists is refused (U-28).
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val earlyProp = voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah))
        assertEquals("ROUTE_NOT_SET", (earlyProp as CommandResult.Rejected).reason)

        // Member cannot set initial route.
        val memberInit = voteBackend.setInitialRoute(roomId, destination = ipoh)
        assertEquals("NOT_HOST", (memberInit as CommandResult.Rejected).reason)

        // Host sets initial route v1 without a vote.
        roomBackend.actAs(RoomFixtures.HOST_UID)
        val first = voteBackend.setInitialRoute(roomId, destination = ipoh, travelMode = TravelMode.TWO_WHEELER)
        assertTrue(first is CommandResult.Ok)
        assertEquals(1, (first as CommandResult.Ok).value.version)
        assertEquals(TravelMode.TWO_WHEELER, first.value.travelMode)

        // Second call is refused.
        val second = voteBackend.setInitialRoute(roomId, destination = cameron)
        assertEquals("ROUTE_ALREADY_SET", (second as CommandResult.Rejected).reason)
    }

    // --- VOTE-01 / AT-06 / VOTE-11 / AT-34: Proposer auto-accept, route unchanged, busy slot ---

    @Test
    fun memberProposal_countsProposerAcceptOnce_routeUnchangedWhileOpen_andBlocksSecondProposal() = runBlocking {
        setInitialRouteV1()

        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val started = voteBackend.startVote(
            roomId = roomId,
            change = ProposedChange(ChangeType.ADD_STOP, tapah),
            requestId = "req-1",
        ) as CommandResult.Ok

        // Idempotent retry with same requestId returns the same round.
        val retry = voteBackend.startVote(
            roomId = roomId,
            change = ProposedChange(ChangeType.ADD_STOP, tapah),
            requestId = "req-1",
        ) as CommandResult.Ok
        assertEquals(started.value.roundId, retry.value.roundId)

        val active = voteBackend.observeActiveRound(roomId).first()!!
        assertEquals(RoundStatus.OPEN, active.status)
        assertEquals(1, active.acceptCount)
        assertEquals(0, active.rejectCount)
        assertEquals(VoteChoice.ACCEPT, active.myVote)
        assertEquals(1, voteBackend.observeRoute(roomId).first()!!.version)

        // Second proposal while round is OPEN gets ROUND_BUSY naming current roundId (VOTE-11).
        roomBackend.actAs(RoomFixtures.MEMBER_2_UID)
        val busy = voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, rawang))
        assertTrue(busy is CommandResult.Rejected)
        assertEquals("ROUND_BUSY", (busy as CommandResult.Rejected).reason)
        assertEquals(started.value.roundId, busy.message)
    }

    // --- VOTE-02, VOTE-03, VOTE-04 / AT-08, AT-09, AT-34: Frozen electorate, immutability, newcomer ---

    @Test
    fun frozenElectorate_survivesLeave_blocksNewcomer_andVotesAreFinal() = runBlocking {
        setInitialRouteV1()

        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val roundId = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah)) as CommandResult.Ok)
            .value.roundId

        // Newcomer joins mid-round -> NOT_ELIGIBLE (VOTE-04, AT-09).
        roomBackend.actAs(RoomFixtures.NEWCOMER_UID)
        roomBackend.requestJoin(
            roomRef = RoomRef.ByCode(roomCode),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertFalse(voteBackend.observeActiveRound(roomId).first()!!.iAmEligible)
        val newcomerVote = voteBackend.castVote(roomId, roundId, VoteChoice.ACCEPT)
        assertEquals("NOT_ELIGIBLE", (newcomerVote as CommandResult.Rejected).reason)

        // m2 leaves after open, still eligible on frozen list (VOTE-03, U-06).
        roomBackend.actAs(RoomFixtures.MEMBER_2_UID)
        roomBackend.leaveRoom(roomId)
        assertTrue(voteBackend.castVote(roomId, roundId, VoteChoice.REJECT) is CommandResult.Ok)

        // Retrying same choice is a no-op; changing choice returns VOTE_FINAL (AT-08, AT-34).
        assertTrue(voteBackend.castVote(roomId, roundId, VoteChoice.REJECT) is CommandResult.Ok)
        val changed = voteBackend.castVote(roomId, roundId, VoteChoice.ACCEPT)
        assertEquals("VOTE_FINAL", (changed as CommandResult.Rejected).reason)

        // Close round 1 so newcomer is included in round 2 (VOTE-04).
        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)
        val closed = voteBackend.observeLastRoundDetail(roomId).first()!!
        assertEquals(RoundStatus.AWAITING_HOST, closed.status) // 1 accept (m1), 1 reject (m2)

        roomBackend.actAs(RoomFixtures.HOST_UID)
        voteBackend.resolveInconclusiveVote(roomId, roundId, HostFallbackDecision.KEEP)

        // Round 2 includes newcomer.
        roomBackend.actAs(RoomFixtures.NEWCOMER_UID)
        val round2 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, rawang)) as CommandResult.Ok)
            .value.roundId
        val detail2 = voteBackend.observeActiveRoundDetail(roomId).first()!!
        assertTrue(RoomFixtures.NEWCOMER_UID in detail2.eligibleVoters)
        assertEquals(round2, detail2.roundId)
    }

    // --- VOTE-05, VOTE-06 / AT-10, AT-11: Duration bounds, Timed vs Free Control ---

    @Test
    fun durationBounds_andFreeControlHostOnlyEarlyClose() = runBlocking {
        setInitialRouteV1()

        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        assertEquals(
            "INVALID_DURATION",
            (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah), durationSec = 14) as CommandResult.Rejected).reason,
        )
        assertEquals(
            "INVALID_DURATION",
            (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah), durationSec = 121) as CommandResult.Rejected).reason,
        )

        // Timed round refuses host endVote (INVALID_MODE).
        val timedId = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah), mode = VoteMode.TIMED, durationSec = 15) as CommandResult.Ok)
            .value.roundId
        roomBackend.actAs(RoomFixtures.HOST_UID)
        assertEquals("INVALID_MODE", (voteBackend.endVote(roomId, timedId) as CommandResult.Rejected).reason)

        // Vote after deadline lazily closes the round (AT-10).
        clock.advanceBy(15_000L)
        val lateVote = voteBackend.castVote(roomId, timedId, VoteChoice.REJECT)
        assertEquals("ROUND_CLOSED", (lateVote as CommandResult.Rejected).reason)
        assertEquals(2, voteBackend.observeRoute(roomId).first()!!.version) // Approved 1-0 and applied v2

        // Free Control round: member endVote -> NOT_HOST; host endVote closes immediately (AT-11).
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val freeId = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, rawang), mode = VoteMode.FREE, durationSec = 120) as CommandResult.Ok)
            .value.roundId
        assertEquals("NOT_HOST", (voteBackend.endVote(roomId, freeId) as CommandResult.Rejected).reason)

        roomBackend.actAs(RoomFixtures.HOST_UID)
        val ended = voteBackend.endVote(roomId, freeId) as CommandResult.Ok
        assertEquals(RoundStatus.APPROVED, ended.value.status)
        assertEquals(ApplyStatus.APPLIED, ended.value.applyStatus)
        assertEquals(3, voteBackend.observeRoute(roomId).first()!!.version)
    }

    // --- VOTE-07, VOTE-08, VOTE-09, VOTE-12 / AT-07, AT-12, AT-34 ---

    @Test
    fun clearRejectionCannotBeOverridden_andAwaitingHostExpiresToKeptAfter2Minutes() = runBlocking {
        setInitialRouteV1()

        // m1 proposes (1 accept), m2 and host reject (2 reject) -> REJECTED.
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val r1 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah)) as CommandResult.Ok).value.roundId
        roomBackend.actAs(RoomFixtures.MEMBER_2_UID)
        voteBackend.castVote(roomId, r1, VoteChoice.REJECT)
        roomBackend.actAs(RoomFixtures.HOST_UID)
        voteBackend.castVote(roomId, r1, VoteChoice.REJECT)

        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)

        val rejectedDetail = voteBackend.observeLastRoundDetail(roomId).first()!!
        assertEquals(RoundStatus.REJECTED, rejectedDetail.status)
        assertEquals(1, voteBackend.observeRoute(roomId).first()!!.version) // Route unchanged
        assertNull(voteBackend.observeActiveRound(roomId).first()) // Slot released

        // Host cannot override a clear rejection (VOTE-08, VOTE-09, AT-12).
        val overrideAttempt = voteBackend.resolveInconclusiveVote(roomId, r1, HostFallbackDecision.APPROVE)
        assertEquals("NOT_AWAITING_HOST", (overrideAttempt as CommandResult.Rejected).reason)

        // Tie 1-1 -> AWAITING_HOST; after 2 minutes expires to KEPT (VOTE-12, AT-34).
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val r2 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah)) as CommandResult.Ok).value.roundId
        roomBackend.actAs(RoomFixtures.MEMBER_2_UID)
        voteBackend.castVote(roomId, r2, VoteChoice.REJECT)

        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)
        assertEquals(RoundStatus.AWAITING_HOST, voteBackend.observeActiveRound(roomId).first()!!.status)

        // Non-host cannot resolve tie.
        assertEquals(
            "NOT_HOST",
            (voteBackend.resolveInconclusiveVote(roomId, r2, HostFallbackDecision.APPROVE) as CommandResult.Rejected).reason,
        )

        // Advance 2 minutes -> KEPT, slot released, late host decision refused.
        clock.advanceBy(120_000L)
        roomBackend.actAs(RoomFixtures.HOST_UID)
        val lateHostDecision = voteBackend.resolveInconclusiveVote(roomId, r2, HostFallbackDecision.APPROVE)
        assertEquals("NOT_AWAITING_HOST", (lateHostDecision as CommandResult.Rejected).reason)
        assertEquals(RoundStatus.KEPT, voteBackend.observeLastRoundDetail(roomId).first()!!.status)
        assertNull(voteBackend.observeActiveRound(roomId).first())
        assertEquals(1, voteBackend.observeRoute(roomId).first()!!.version)
    }

    // --- VOTE-13 / AT-35: Apply Failed, retry applies once, ROUTE_OBSOLETE ---

    @Test
    fun applyFailed_keepsPreviousRoute_releasesSlot_retryAppliesOnce_andDetectsObsolete() = runBlocking {
        setInitialRouteV1()

        // Force route calc failure on approval.
        voteBackend.failNextRouteCalc = true
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val r1 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, tapah)) as CommandResult.Ok).value.roundId
        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)

        val failedDetail = voteBackend.observeLastRoundDetail(roomId).first()!!
        assertEquals(RoundStatus.APPROVED, failedDetail.status)
        assertEquals(ApplyStatus.APPLY_FAILED, failedDetail.applyStatus)
        assertEquals(1, voteBackend.observeRoute(roomId).first()!!.version) // Previous route kept
        assertNull(voteBackend.observeActiveRound(roomId).first()) // Slot released on APPLY_FAILED

        // Non-host retry refused; host retry succeeds and publishes v2 without opening a new vote.
        assertEquals("NOT_HOST", (voteBackend.retryRouteApply(roomId, r1) as CommandResult.Rejected).reason)
        roomBackend.actAs(RoomFixtures.HOST_UID)
        val retried = voteBackend.retryRouteApply(roomId, r1) as CommandResult.Ok
        assertEquals(2, retried.value.version)
        assertEquals(listOf(tapah), retried.value.stops)
        assertEquals(ApplyStatus.APPLIED, voteBackend.observeLastRoundDetail(roomId).first()!!.applyStatus)

        // Repeated retry is a no-op (still v2).
        val repeatRetry = voteBackend.retryRouteApply(roomId, r1) as CommandResult.Ok
        assertEquals(2, repeatRetry.value.version)

        // Obsolete retry: r2 fails on v2, r3 succeeds to v3, then retrying r2 returns ROUTE_OBSOLETE.
        voteBackend.failNextRouteCalc = true
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val r2 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.ADD_STOP, rawang)) as CommandResult.Ok).value.roundId
        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)
        assertEquals(ApplyStatus.APPLY_FAILED, voteBackend.observeLastRoundDetail(roomId).first()!!.applyStatus)

        // Slot is free, so r3 opens and succeeds -> route becomes v3.
        val r3 = (voteBackend.startVote(roomId, ProposedChange(ChangeType.SET_DESTINATION, cameron)) as CommandResult.Ok).value.roundId
        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)
        assertEquals(3, voteBackend.observeRoute(roomId).first()!!.version)
        assertNotNull(r3)

        // Retrying r2 now returns ROUTE_OBSOLETE.
        roomBackend.actAs(RoomFixtures.HOST_UID)
        val obsolete = voteBackend.retryRouteApply(roomId, r2)
        assertEquals("ROUTE_OBSOLETE", (obsolete as CommandResult.Rejected).reason)
        assertEquals(3, voteBackend.observeRoute(roomId).first()!!.version)
    }

    // --- AI-05, AI-07: AI recommendation opens 0-0 and is exactly-once ---

    @Test
    fun aiRecommendation_opensWithZeroVotes_isExactlyOnce_andTiesZeroToZeroToHostFallback() = runBlocking {
        setInitialRouteV1()

        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        val first = voteBackend.submitAiRecommendation(
            roomId = roomId,
            aiSessionId = "ai-1",
            recommendationId = "rec-1",
            place = cameron,
        ) as CommandResult.Ok

        // Repeat submission returns the exact same roundId (AI-05).
        val repeat = voteBackend.submitAiRecommendation(
            roomId = roomId,
            aiSessionId = "ai-1",
            recommendationId = "rec-1",
            place = cameron,
        ) as CommandResult.Ok
        assertEquals(first.value, repeat.value)

        // Zero automatic votes recorded (AI-07).
        val active = voteBackend.observeActiveRound(roomId).first()!!
        assertEquals(ProposalSource.AI, active.source)
        assertEquals(0, active.acceptCount)
        assertEquals(0, active.rejectCount)
        assertNull(active.myVote)

        // Nobody votes -> 0-0 tie -> AWAITING_HOST.
        clock.advanceBy(30_000L)
        voteBackend.runDueTimers(roomId)
        assertEquals(RoundStatus.AWAITING_HOST, voteBackend.observeActiveRound(roomId).first()!!.status)
    }
}