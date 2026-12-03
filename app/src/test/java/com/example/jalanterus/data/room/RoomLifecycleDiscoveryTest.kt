package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.data.fake.FakeClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RoomLifecycleDiscoveryTest {

    private lateinit var clock: FakeClock
    private lateinit var backend: FakeRoomBackend

    @Before
    fun setUp() {
        clock = FakeClock(startMs = 1_700_000_000_000L)
        backend = FakeRoomBackend(clock = clock)
    }

    // --- ROOM-07 / AT-28: Nearby discovery ---

    @Test
    fun findNearbyRooms_returnsOnlyActiveRoomsWithin200mWithFreshHostFix() = runBlocking {
        // Room 1: host at POS_150M (150 m from HOST_POS)
        backend.actAs(RoomFixtures.HOST_UID)
        val roomNear = (
                backend.createRoom(
                    name = "Near Convoy",
                    entryMode = EntryMode.APPROVAL_REQUIRED,
                    fix = RoomFixtures.freshEntrantFix(position = RoomFixtures.POS_150M),
                ) as CommandResult.Ok
                ).value

        // Room 2: host at POS_250M (250 m from HOST_POS -> outside 200 m radius)
        backend.actAs(RoomFixtures.MEMBER_2_UID)
        backend.createRoom(
            name = "Far Convoy",
            entryMode = EntryMode.APPROVAL_REQUIRED,
            fix = RoomFixtures.freshEntrantFix(position = RoomFixtures.POS_250M),
        )

        // Requester at HOST_POS discovers only the 150 m room
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        val found = (
                backend.findNearbyRooms(RoomFixtures.freshEntrantFix(position = RoomFixtures.HOST_POS))
                        as CommandResult.Ok
                ).value
        assertEquals(1, found.size)
        assertEquals(roomNear.roomId, found.single().roomId)
        assertEquals("Near Convoy", found.single().name)
        assertEquals(roomNear.code, found.single().code)
        assertEquals(RoomFixtures.DISPLAY_NAMES[RoomFixtures.HOST_UID], found.single().hostDisplayName)

        // Advance 31 s so host's live fix becomes stale -> excluded per U-13
        clock.advanceBy(31_000L)
        val afterStale = (
                backend.findNearbyRooms(RoomFixtures.freshEntrantFix(position = RoomFixtures.HOST_POS))
                        as CommandResult.Ok
                ).value
        assertTrue(afterStale.isEmpty())

        // Refresh host fix -> visible again; end room -> excluded
        backend.setMemberLocationForDemo(
            roomNear.roomId,
            RoomFixtures.HOST_UID,
            RoomFixtures.freshLocationFix(clock.now(), position = RoomFixtures.POS_150M, ageMs = 0L),
        )
        assertEquals(
            1,
            (backend.findNearbyRooms(RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS)) as CommandResult.Ok).value.size,
        )

        backend.actAs(RoomFixtures.HOST_UID)
        assertTrue(backend.endRoom(roomNear.roomId) is CommandResult.Ok)

        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(
            (backend.findNearbyRooms(RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS)) as CommandResult.Ok).value.isEmpty()
        )
    }

    // --- ROOM-08 / AT-29: End room and 24-hour inactivity sweep ---

    @Test
    fun endRoom_requiresHostAndDeletesAllRoomData() = runBlocking {
        backend.actAs(RoomFixtures.HOST_UID)
        val created = (
                backend.createRoom(
                    name = "Genting Trip",
                    entryMode = EntryMode.ANYONE_WITH_LINK,
                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
                ) as CommandResult.Ok
                ).value
        backend.publishRouteForDemo(
            created.roomId,
            SharedRoute(
                routeId = "r1",
                version = 1,
                destination = Place("p1", "Genting", RoomFixtures.POS_5KM),
                stops = emptyList(),
                origin = RoomFixtures.HOST_POS,
                polyline = null,
                etaSec = 3600,
                travelMode = TravelMode.DRIVE,
            ),
        )

        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(
            backend.requestJoin(
                RoomRef.ByCode(created.code),
                JoinVia.CODE,
                RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
            ) is CommandResult.Ok
        )

        // Non-host cannot end room
        assertEquals("NOT_HOST", (backend.endRoom(created.roomId) as CommandResult.Rejected).reason)

        // Host ends room -> all shared data, indexes, and verified memberships deleted
        backend.actAs(RoomFixtures.HOST_UID)
        assertTrue(backend.endRoom(created.roomId) is CommandResult.Ok)

        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertEquals(RoomReadState.EndedOrNotFound, backend.observeRoomReadState(created.roomId).first())
        assertTrue(backend.observeMembers(created.roomId).first().isEmpty())
        assertTrue(backend.observeLocations(created.roomId).first().isEmpty())
        assertNull(backend.observeRoute(created.roomId).first())
        assertTrue(backend.observeUserRooms().first().isEmpty())
        assertEquals("ROOM_NOT_FOUND", (backend.rejoinRoom(created.roomId) as CommandResult.Rejected).reason)
        assertEquals(
            "ROOM_NOT_FOUND",
            (
                    backend.requestJoin(
                        RoomRef.ByCode(created.code),
                        JoinVia.CODE,
                        RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
                    ) as CommandResult.Rejected
                    ).reason,
        )
    }

    @Test
    fun sweepExpiredRooms_keepsAt23h59m_endsAt24h_andLocationOnlyActivityKeepsAlive() = runBlocking {
        backend.actAs(RoomFixtures.HOST_UID)
        val created = (
                backend.createRoom(
                    name = "Long Convoy",
                    entryMode = EntryMode.ANYONE_WITH_LINK,
                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
                ) as CommandResult.Ok
                ).value

        // 23 h 59 m -> still alive
        clock.advanceBy(23L * 60L * 60L * 1_000L + 59L * 60L * 1_000L)
        assertTrue(backend.sweepExpiredRooms().isEmpty())
        assertTrue(backend.observeRoomReadState(created.roomId).first() is RoomReadState.Active)

        // Location-only activity at 23 h 59 m resets inactivity window (U-03)
        backend.setMemberLocationForDemo(
            created.roomId,
            RoomFixtures.HOST_UID,
            RoomFixtures.freshLocationFix(clock.now(), position = RoomFixtures.HOST_POS, ageMs = 0L),
        )

        // 2 minutes later (24 h 01 m since creation, but only 2 m since location update) -> still alive
        clock.advanceBy(2L * 60L * 1_000L)
        assertTrue(backend.sweepExpiredRooms().isEmpty())
        assertTrue(backend.observeRoomReadState(created.roomId).first() is RoomReadState.Active)

        // Advance another 23 h 58 m (now 24 h 00 m since last location update) -> ended and deleted
        clock.advanceBy(23L * 60L * 60L * 1_000L + 58L * 60L * 1_000L)
        val expired = backend.sweepExpiredRooms()
        assertEquals(listOf(created.roomId), expired)
        assertEquals(RoomReadState.EndedOrNotFound, backend.observeRoomReadState(created.roomId).first())
    }

    // --- ROOM-09 / AT-30: No host transfer; room continues while host is offline ---

    @Test
    fun hostOffline_roomContinues_indicatorShowsOffline_andHostActionsStayRestricted() = runBlocking {
        backend.actAs(RoomFixtures.HOST_UID)
        val created = (
                backend.createRoom(
                    name = "North-South Convoy",
                    entryMode = EntryMode.ANYONE_WITH_LINK,
                    fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
                ) as CommandResult.Ok
                ).value

        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(
            backend.requestJoin(
                RoomRef.ByCode(created.code),
                JoinVia.CODE,
                RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
            ) is CommandResult.Ok
        )
        assertTrue(backend.observeHostOnline(created.roomId).first())

        // Host disconnects -> room stays Active, host indicator turns false, m1 still cannot run host commands
        backend.setMemberPresenceForDemo(created.roomId, RoomFixtures.HOST_UID, PresenceState.DISCONNECTED)
        assertTrue(backend.observeRoomReadState(created.roomId).first() is RoomReadState.Active)
        assertFalse(backend.observeHostOnline(created.roomId).first())
        assertEquals(
            "NOT_HOST",
            (backend.updateRoomSettings(created.roomId, EntryMode.LINK_DISABLED) as CommandResult.Rejected).reason,
        )

        // Host reconnects -> indicator turns true again
        backend.setMemberPresenceForDemo(created.roomId, RoomFixtures.HOST_UID, PresenceState.CONNECTED)
        assertTrue(backend.observeHostOnline(created.roomId).first())

        // Host leaves -> room still continues (only endRoom ends it), indicator shows offline
        backend.actAs(RoomFixtures.HOST_UID)
        assertTrue(backend.leaveRoom(created.roomId) is CommandResult.Ok)
        backend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(backend.observeRoomReadState(created.roomId).first() is RoomReadState.Active)
        assertFalse(backend.observeHostOnline(created.roomId).first())
    }
}