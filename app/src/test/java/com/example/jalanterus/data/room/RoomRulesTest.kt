package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomRulesTest {

    private val nowMs = 1_700_000_000_000L

    // Fixed coordinates along longitude 101.7116 (KLCC area).
    // Moving purely north makes Haversine distance exact to R * dLat(rad):
    //   +0.0008903 deg -> ~99.00 m
    //   +0.0008993 deg -> ~100.00 m (just <= 100.0 m)
    //   +0.0009084 deg -> ~101.01 m
    private val hostPos = LatLng(3.1579, 101.7116)
    private val pos99m = LatLng(3.1579 + 0.0008903, 101.7116)
    private val pos100m = LatLng(3.1579 + 0.0008993, 101.7116)
    private val pos101m = LatLng(3.1579 + 0.0009084, 101.7116)

    private fun freshHostFix(
        position: LatLng = hostPos,
        accuracyM: Float = 10f,
        ageMs: Long = 5_000L,
        isMock: Boolean = false,
    ) = LocationFix(
        position = position,
        headingDeg = 0f,
        accuracyM = accuracyM,
        tsMs = nowMs - ageMs,
        isMock = isMock,
    )

    private fun freshEntrantFix(
        position: LatLng = pos99m,
        accuracyM: Float = 10f,
        ageMs: Long = 5_000L,
        isMock: Boolean = false,
    ) = EntrantFix(
        position = position,
        accuracyM = accuracyM,
        ageMs = ageMs,
        isMock = isMock,
    )

    // --- ROOM-02 / AT-02: distance boundaries ---

    @Test
    fun distance_99m_isAllowed() {
        val result = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(position = pos99m),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertTrue(result is CommandResult.Ok)
        val distance = (result as CommandResult.Ok).value
        assertEquals(99.0, distance, 0.1)
    }

    @Test
    fun distance_100m_isAllowedInclusive() {
        val exactDistance = RoomRules.haversineMeters(pos100m, hostPos)
        assertEquals(100.0, exactDistance, 0.05)

        val result = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(position = pos100m),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertTrue(result is CommandResult.Ok)

        // Verify exact equality (distance == maxJoinDistanceM) is inclusive
        val exactBoundaryResult = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(position = pos100m),
            hostFix = freshHostFix(),
            nowMs = nowMs,
            maxJoinDistanceM = exactDistance,
        )
        assertTrue(exactBoundaryResult is CommandResult.Ok)
    }

    @Test
    fun distance_101m_returnsTooFarWithMoveCloserAndNoExactDistance() {
        val result = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(position = pos101m),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertTrue(result is CommandResult.Rejected)
        val rejected = result as CommandResult.Rejected
        assertEquals("TOO_FAR", rejected.reason)
        assertTrue(rejected.message.orEmpty().contains("closer", ignoreCase = true))
        assertFalse(rejected.message.orEmpty().contains("101"))
    }

    // --- ROOM-10 / AT-31: entrant fix thresholds ---

    @Test
    fun entrantFix_age30sAllowed_age30001msRejectedAsStale() {
        val okAt30s = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(ageMs = 30_000L),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertTrue(okAt30s is CommandResult.Ok)

        val staleAt30001ms = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(ageMs = 30_001L),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertEquals("LOCATION_STALE", (staleAt30001ms as CommandResult.Rejected).reason)
    }

    @Test
    fun entrantFix_accuracy50mAllowed_accuracy50_1mRejectedAsInaccurate() {
        val okAt50m = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(accuracyM = 50f),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertTrue(okAt50m is CommandResult.Ok)

        val inaccurateAt50_1m = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(accuracyM = 50.1f),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertEquals("LOCATION_INACCURATE", (inaccurateAt50_1m as CommandResult.Rejected).reason)
    }

    @Test
    fun entrantFix_mockRejectedAsLocationMock() {
        val result = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(isMock = true),
            hostFix = freshHostFix(),
            nowMs = nowMs,
        )
        assertEquals("LOCATION_MOCK", (result as CommandResult.Rejected).reason)
    }

    @Test
    fun entrantFix_invalidCoordinatesOrNegativeValuesRejectedAsInvalidFix() {
        val badLat = RoomRules.validateEntrantFix(freshEntrantFix(position = LatLng(95.0, 101.0)))
        assertEquals("INVALID_FIX", (badLat as CommandResult.Rejected).reason)

        val negativeAge = RoomRules.validateEntrantFix(freshEntrantFix(ageMs = -1L))
        assertEquals("INVALID_FIX", (negativeAge as CommandResult.Rejected).reason)

        val negativeAccuracy = RoomRules.validateEntrantFix(freshEntrantFix(accuracyM = -0.5f))
        assertEquals("INVALID_FIX", (negativeAccuracy as CommandResult.Rejected).reason)
    }

    // --- ROOM-10 / AT-31: host fix thresholds ---

    @Test
    fun hostFix_missingStaleInaccurateOrMockReturnsHostLocationUnavailable() {
        val missing = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(),
            hostFix = null,
            nowMs = nowMs,
        )
        assertEquals("HOST_LOCATION_UNAVAILABLE", (missing as CommandResult.Rejected).reason)

        val okHostAt30sAnd50m = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(),
            hostFix = freshHostFix(ageMs = 30_000L, accuracyM = 50f),
            nowMs = nowMs,
        )
        assertTrue(okHostAt30sAnd50m is CommandResult.Ok)

        val staleHost = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(),
            hostFix = freshHostFix(ageMs = 30_001L),
            nowMs = nowMs,
        )
        assertEquals("HOST_LOCATION_UNAVAILABLE", (staleHost as CommandResult.Rejected).reason)

        val inaccurateHost = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(),
            hostFix = freshHostFix(accuracyM = 50.1f),
            nowMs = nowMs,
        )
        assertEquals("HOST_LOCATION_UNAVAILABLE", (inaccurateHost as CommandResult.Rejected).reason)

        val mockHost = RoomRules.validateFirstJoinProximity(
            entrantFix = freshEntrantFix(),
            hostFix = freshHostFix(isMock = true),
            nowMs = nowMs,
        )
        assertEquals("HOST_LOCATION_UNAVAILABLE", (mockHost as CommandResult.Rejected).reason)
    }
}