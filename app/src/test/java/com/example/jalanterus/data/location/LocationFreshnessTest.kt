package com.example.jalanterus.data.location

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocationFreshnessTest {

    private lateinit var clock: FakeClock
    private lateinit var roomBackend: FakeRoomBackend
    private lateinit var locationSource: FakeLocationSource
    private lateinit var roomId: String

    @Before
    fun setUp() {
        runBlocking {
            clock = FakeClock(startMs = 1_700_000_000_000L)
            roomBackend = FakeRoomBackend(clock = clock)
            locationSource = FakeLocationSource(roomBackend = roomBackend, clock = clock)

            roomBackend.actAs(RoomFixtures.HOST_UID)
            val created = (
                    roomBackend.createRoom(
                        name = "Live Track Convoy",
                        entryMode = EntryMode.ANYONE_WITH_LINK,
                        fix = RoomFixtures.freshEntrantFix(RoomFixtures.HOST_POS),
                    ) as CommandResult.Ok
                    ).value
            roomId = created.roomId

            roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
            roomBackend.requestJoin(
                roomRef = RoomRef.ByCode(created.code),
                via = JoinVia.CODE,
                fix = RoomFixtures.freshEntrantFix(RoomFixtures.POS_50M),
            )
        }
    }

    // --- LOC-01 & AT-27: Owner-only, Active-only, non-mock, latest-only, removed on leave ---

    @Test
    fun publishOwnFix_enforcesOwnerOnlyActiveOnlyNonMockAndLatestOnly() = runBlocking {
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)

        // Cannot overwrite another member's location (AT-27)
        val wrongUid = locationSource.attemptWriteForUid(
            roomId = roomId,
            targetUid = RoomFixtures.HOST_UID,
            position = RoomFixtures.POS_99M,
            headingDeg = 90f,
            accuracyM = 8f,
        )
        assertEquals("PERMISSION_DENIED", (wrongUid as CommandResult.Rejected).reason)

        // Mock fix is never written (LOC-01)
        val mockWrite = locationSource.publishOwnFix(
            roomId = roomId,
            position = RoomFixtures.POS_50M,
            headingDeg = 45f,
            accuracyM = 8f,
            isMock = true,
        )
        assertEquals("LOCATION_MOCK", (mockWrite as CommandResult.Rejected).reason)
        assertNull(roomBackend.observeLocations(roomId).first()[RoomFixtures.MEMBER_1_UID])

        // Valid write succeeds and overwrites latest record only
        val firstPos = RoomFixtures.POS_50M
        val secondPos = RoomFixtures.POS_99M
        assertTrue(locationSource.publishOwnFix(roomId, firstPos, 45f, 8f) is CommandResult.Ok)
        clock.advanceBy(4_000L)
        assertTrue(locationSource.publishOwnFix(roomId, secondPos, 180f, 6f) is CommandResult.Ok)

        val stored = roomBackend.observeLocations(roomId).first()[RoomFixtures.MEMBER_1_UID]!!
        assertEquals(secondPos, stored.position)
        assertEquals(180f, stored.headingDeg)
        assertEquals(clock.now(), stored.tsMs)

        // Leaving removes location and blocks further writes (ROOM-12 / LOC-01 / ADR-07)
        assertTrue(roomBackend.leaveRoom(roomId) is CommandResult.Ok)
        val whileLeft = locationSource.publishOwnFix(roomId, RoomFixtures.POS_100M, 0f, 8f)
        assertEquals("NOT_ACTIVE_MEMBER", (whileLeft as CommandResult.Rejected).reason)

        roomBackend.actAs(RoomFixtures.HOST_UID)
        assertNull(roomBackend.observeLocations(roomId).first()[RoomFixtures.MEMBER_1_UID])
    }

    // --- LOC-02: 4 s fake ticker, offline pause, immediate fresh fix on reconnect ---

    @Test
    fun ticker_publishesEvery4Seconds_pausesOffline_andPublishesImmediatelyOnReconnect() = runBlocking {
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)

        // First tick publishes immediately
        assertEquals(true, (locationSource.tickOwnLocation(roomId, RoomFixtures.POS_50M, 10f) as CommandResult.Ok).value)

        // After 3 s -> throttled (no write yet)
        clock.advanceBy(3_000L)
        assertEquals(false, (locationSource.tickOwnLocation(roomId, RoomFixtures.POS_99M, 20f) as CommandResult.Ok).value)

        // After 1 more s (4 s total) -> publishes
        clock.advanceBy(1_000L)
        assertEquals(true, (locationSource.tickOwnLocation(roomId, RoomFixtures.POS_99M, 20f) as CommandResult.Ok).value)

        // Go offline -> ticker pauses and rejects write
        roomBackend.setOffline(true)
        clock.advanceBy(5_000L)
        val offlineRes = locationSource.tickOwnLocation(roomId, RoomFixtures.POS_100M, 30f)
        assertEquals("PROVIDER_UNAVAILABLE", (offlineRes as CommandResult.Rejected).reason)
        assertEquals(LocationSharingState.PAUSED_OFFLINE, locationSource.sharingState.value)

        // Reconnect -> fresh fix published immediately with current server time
        val reconnectPos = LatLng(3.1600, 101.7120)
        val reconnected = locationSource.reconnectAndPublishFreshFix(roomId, reconnectPos, 90f)
        assertTrue(reconnected is CommandResult.Ok)
        assertEquals(clock.now(), (reconnected as CommandResult.Ok).value.tsMs)
        assertEquals(LocationSharingState.SHARING, locationSource.sharingState.value)
    }

    // --- LOC-03: Server-time age and accessible stale text labels ---

    @Test
    fun observeMemberMarkers_computesAgeFromFakeServerTimeAndShowsStaleTextPastThreshold() = runBlocking {
        roomBackend.actAs(RoomFixtures.MEMBER_1_UID)
        assertTrue(locationSource.publishOwnFix(roomId, RoomFixtures.POS_50M, 120f, 8f) is CommandResult.Ok)

        // Fresh right after publish
        val initial = locationSource.observeMemberMarkers(roomId).first().first { it.uid == RoomFixtures.MEMBER_1_UID }
        assertEquals(0L, initial.ageMs)
        assertFalse(initial.isStale)
        assertTrue(initial.statusLabel.contains("Live", ignoreCase = true))

        // At exact threshold (15 s) -> still fresh
        clock.advanceBy(LocationFreshness.DEFAULT_STALE_THRESHOLD_MS)
        val atThreshold = locationSource.observeMemberMarkers(roomId).first().first { it.uid == RoomFixtures.MEMBER_1_UID }
        assertEquals(15_000L, atThreshold.ageMs)
        assertFalse(atThreshold.isStale)

        // 1 s past threshold (16 s) -> stale with readable text label
        clock.advanceBy(1_000L)
        val pastThreshold = locationSource.observeMemberMarkers(roomId).first().first { it.uid == RoomFixtures.MEMBER_1_UID }
        assertEquals(16_000L, pastThreshold.ageMs)
        assertTrue(pastThreshold.isStale)
        assertTrue(pastThreshold.statusLabel.contains("Stale", ignoreCase = true))
        assertTrue(pastThreshold.statusLabel.contains("16 s ago"))
    }
}