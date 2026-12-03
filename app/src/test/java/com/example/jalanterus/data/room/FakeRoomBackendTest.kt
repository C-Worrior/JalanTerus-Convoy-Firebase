package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.data.fake.FakeClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FakeRoomBackendTest {

    private lateinit var clock: FakeClock
    private lateinit var backend: FakeRoomBackend

    @Before
    fun setUp() {
        clock = FakeClock(startMs = 1_700_000_000_000L)
        backend = FakeRoomBackend(clock = clock)
    }

    private suspend fun createDefaultRoom(
        entryMode: EntryMode = EntryMode.APPROVAL_REQUIRED,
        name: String = "KL to Ipoh",
    ): CreatedRoom {
        backend.actAs(RoomFixtures.HOST_UID)
        val result = backend.createRoom(
            name = name,
            entryMode = entryMode,
            fix = RoomFixtures.freshEntrantFix(position = RoomFixtures.HOST_POS),
        )
        assertTrue(result is CommandResult.Ok)
        return (result as CommandResult.Ok).value
    }

    // --- ROOM-11 / AT-32 (local simulation) ---

    @Test
    fun signedOut_rejectsAllRoomCommandsWithAuthRequired() = runBlocking {
        backend.actAs(null)
        val createRes = backend.createRoom(
            name = "Test",
            entryMode = EntryMode.APPROVAL_REQUIRED,
            fix = RoomFixtures.freshEntrantFix(),
        )
        assertEquals("AUTH_REQUIRED", (createRes as CommandResult.Rejected).reason)

        val joinRes = backend.requestJoin(
            roomRef = RoomRef.ByCode("ABC123"),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(),
        )
        assertEquals("AUTH_REQUIRED", (joinRes as CommandResult.Rejected).reason)
    }

    // --- ROOM-01 / AT-02: creation, code collision, requestId idempotency ---

    @Test
    fun createRoom_regeneratesOnCodeCollision_andDeduplicatesByRequestId() = runBlocking {
        val codes = ArrayDeque(listOf("DUP001", "DUP001", "UNIQ02"))
        val customBackend = FakeRoomBackend(clock = clock, codeGenerator = { codes.removeFirst() })
        customBackend.actAs(RoomFixtures.HOST_UID)

        val first = customBackend.createRoom(
            name = "Room A",
            entryMode = EntryMode.APPROVAL_REQUIRED,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
            requestId = "req-1",
        ) as CommandResult.Ok
        val retry = customBackend.createRoom(
            name = "Room A",
            entryMode = EntryMode.APPROVAL_REQUIRED,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
            requestId = "req-1",
        ) as CommandResult.Ok
        assertEquals(first.value, retry.value)

        val second = customBackend.createRoom(
            name = "Room B",
            entryMode = EntryMode.APPROVAL_REQUIRED,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
            requestId = "req-2",
        ) as CommandResult.Ok
        assertEquals("DUP001", first.value.code)
        assertEquals("UNIQ02", second.value.code)
    }

    // --- ROOM-02 & ROOM-03 / AT-02, AT-03, AT-27 ---

    @Test
    fun approvalFlow_acceptAllApprovesThreePending_andRejectsNonHost() = runBlocking {
        val room = createDefaultRoom(EntryMode.APPROVAL_REQUIRED)

        // Distant entrant at 101 m is rejected on link channel too (AT-02)
        backend.actAs(RoomFixtures.NEWCOMER_UID)
        val tooFar = backend.requestJoin(
            roomRef = RoomRef.ByInviteToken(room.inviteToken!!),
            via = JoinVia.LINK,
            fix = RoomFixtures.freshEntrantFix(position = RoomFixtures.POS_101M),
        )
        assertEquals("TOO_FAR", (tooFar as CommandResult.Rejected).reason)

        // Three nearby entrants submit requests across all three channels
        val entrants = listOf(
            Triple(RoomFixtures.MEMBER_1_UID, RoomRef.ByRoomId(room.roomId), JoinVia.DISCOVERY),
            Triple(RoomFixtures.MEMBER_2_UID, RoomRef.ByCode(room.code), JoinVia.CODE),
            Triple(RoomFixtures.NEWCOMER_UID, RoomRef.ByInviteToken(room.inviteToken), JoinVia.LINK),
        )
        for ((uid, ref, via) in entrants) {
            backend.actAs(uid)
            val res = backend.requestJoin(ref, via, RoomFixtures.freshEntrantFix(RoomFixtures.POS_99M))
            assertEquals(JoinResultStatus.PENDING, (res as CommandResult.Ok).value.status)
        }

        // Non-host cannot approve or acceptAll (AT-27)
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertEquals(
            "NOT_HOST",
            (backend.approveJoin(room.roomId, RoomFixtures.MEMBER_2_UID) as CommandResult.Rejected).reason,
        )
        assertEquals(
            "NOT_HOST",
            (backend.acceptAll(room.roomId) as CommandResult.Rejected).reason,
        )

        // Host approves all three pending requests at once (ROOM-03)
        backend.actAs(RoomFixtures.HOST_UID)
        assertEquals(3, backend.observePendingRequests(room.roomId).first().size)
        val approved = (backend.acceptAll(room.roomId) as CommandResult.Ok).value
        assertEquals(3, approved.size)
        assertEquals(0, backend.observePendingRequests(room.roomId).first().size)
        assertEquals(4, backend.observeMembers(room.roomId).first().size)
    }

    // --- ROOM-04 / AT-03: entry settings & invite token lifecycle (TODO U-01) ---

    @Test
    fun entrySettings_disablingLinksRevokesOldToken_anyoneWithLinkSkipsApprovalButEnforcesProximity() = runBlocking {
        val room = createDefaultRoom(EntryMode.APPROVAL_REQUIRED)
        val oldToken = room.inviteToken!!

        // Host disables links
        backend.actAs(RoomFixtures.HOST_UID)
        val disabledMeta = (backend.updateRoomSettings(room.roomId, EntryMode.LINK_DISABLED) as CommandResult.Ok).value
        assertNull(disabledMeta.inviteToken)

        // Old link rejected with LINKS_DISABLED
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        val oldLinkAttempt = backend.requestJoin(
            roomRef = RoomRef.ByInviteToken(oldToken),
            via = JoinVia.LINK,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertEquals("LINKS_DISABLED", (oldLinkAttempt as CommandResult.Rejected).reason)

        // Code entry still works with approval required under Proposed U-01 semantics
        val codeAttempt = backend.requestJoin(
            roomRef = RoomRef.ByCode(room.code),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertEquals(JoinResultStatus.PENDING, (codeAttempt as CommandResult.Ok).value.status)

        // Host switches to ANYONE_WITH_LINK -> new token issued, old token remains rejected
        backend.actAs(RoomFixtures.HOST_UID)
        val openMeta = (backend.updateRoomSettings(room.roomId, EntryMode.ANYONE_WITH_LINK) as CommandResult.Ok).value
        assertNotNull(openMeta.inviteToken)
        assertNotEquals(oldToken, openMeta.inviteToken)

        backend.actAs(RoomFixtures.MEMBER_2_UID)
        val staleTokenAttempt = backend.requestJoin(
            roomRef = RoomRef.ByInviteToken(oldToken),
            via = JoinVia.LINK,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertEquals("LINKS_DISABLED", (staleTokenAttempt as CommandResult.Rejected).reason)

        // Distant entrant still rejected under ANYONE_WITH_LINK
        val farAttempt = backend.requestJoin(
            roomRef = RoomRef.ByInviteToken(openMeta.inviteToken!!),
            via = JoinVia.LINK,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_101M),
        )
        assertEquals("TOO_FAR", (farAttempt as CommandResult.Rejected).reason)

        // Nearby entrant is verified immediately without approval
        val nearAttempt = backend.requestJoin(
            roomRef = RoomRef.ByInviteToken(openMeta.inviteToken!!),
            via = JoinVia.LINK,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_100M),
        )
        assertEquals(JoinResultStatus.VERIFIED, (nearAttempt as CommandResult.Ok).value.status)
    }

    // --- ROOM-05, ROOM-06, ROOM-12 / AT-04, AT-33 ---

    @Test
    fun leaveDeniesReadsAndDeletesLocation_verifiedRejoinFrom5kmWorksEvenWithLinksDisabled() = runBlocking {
        val room = createDefaultRoom(EntryMode.ANYONE_WITH_LINK)

        // m1 joins nearby and publishes a live fix
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        val join = backend.requestJoin(
            roomRef = RoomRef.ByCode(room.code),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertEquals(JoinResultStatus.VERIFIED, (join as CommandResult.Ok).value.status)
        backend.setMemberLocationForDemo(
            room.roomId,
            RoomFixtures.MEMBER_1_UID,
            RoomFixtures.freshLocationFix(clock.now(), RoomFixtures.POS_50M),
        )

        // Host disables links
        backend.actAs(RoomFixtures.HOST_UID)
        assertTrue(backend.updateRoomSettings(room.roomId, EntryMode.LINK_DISABLED) is CommandResult.Ok)

        // m1 leaves: participation is LEFT, live reads denied, location removed (ROOM-12 / ADR-07)
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(backend.leaveRoom(room.roomId) is CommandResult.Ok)
        assertEquals(RoomReadState.DeniedLeft, backend.observeRoomReadState(room.roomId).first())
        assertTrue(backend.observeMembers(room.roomId).first().isEmpty())
        assertTrue(backend.observeLocations(room.roomId).first().isEmpty())
        assertEquals(Participation.LEFT, backend.observeUserRooms().first().single().participation)

        // Host verifies m1's location was deleted on leave
        backend.actAs(RoomFixtures.HOST_UID)
        assertNull(backend.observeLocations(room.roomId).first()[RoomFixtures.MEMBER_1_UID])

        // Unverified newcomer cannot call rejoinRoom
        backend.actAs(RoomFixtures.NEWCOMER_UID)
        assertEquals("NOT_VERIFIED", (backend.rejoinRoom(room.roomId) as CommandResult.Rejected).reason)

        // Verified m1 rejoins from 5 km away with no proximity check or approval (ROOM-05 / AT-04)
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(backend.rejoinRoom(room.roomId) is CommandResult.Ok)
        assertTrue(backend.observeRoomReadState(room.roomId).first() is RoomReadState.Active)
        assertEquals(2, backend.observeMembers(room.roomId).first().size)

        // Verification in Room A does NOT authorize Room B (ROOM-06 / AT-04)
        val roomB = createDefaultRoom(EntryMode.APPROVAL_REQUIRED, name = "Room B")
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        val roomBAttempt = backend.requestJoin(
            roomRef = RoomRef.ByCode(roomB.code),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_5KM),
        )
        assertEquals("TOO_FAR", (roomBAttempt as CommandResult.Rejected).reason)
    }

    @Test
    fun reconnectRestoresCurrentRouteVersion() = runBlocking {
        val room = createDefaultRoom(EntryMode.ANYONE_WITH_LINK)
        val routeV1 = SharedRoute(
            routeId = "r1",
            version = 1,
            destination = Place("p1", "Ipoh", RoomFixtures.POS_5KM),
            stops = emptyList(),
            origin = RoomFixtures.HOST_POS,
            polyline = null,
            etaSec = 3600,
            travelMode = TravelMode.DRIVE,
        )
        val routeV2 = routeV1.copy(version = 2, etaSec = 4200)
        backend.publishRouteForDemo(room.roomId, routeV1)

        backend.actAs(RoomFixtures.MEMBER_1_UID)
        backend.requestJoin(
            roomRef = RoomRef.ByCode(room.code),
            via = JoinVia.CODE,
            fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
        )
        assertEquals(1, backend.observeRoute(room.roomId).first()?.version)

        // m1 goes offline; route advances to v2 while disconnected
        backend.setOffline(true)
        backend.publishRouteForDemo(room.roomId, routeV2)
        assertEquals(1, backend.observeRoute(room.roomId).first()?.version)

        // Reconnect restores latest route v2 immediately (ROOM-06)
        backend.setOffline(false)
        assertEquals(2, backend.observeRoute(room.roomId).first()?.version)
    }
}