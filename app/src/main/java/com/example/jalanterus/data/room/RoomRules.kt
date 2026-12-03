package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Entrant fix payload carried by createRoom, findNearbyRooms, and requestJoin (system design/04 §2-3).
 *
 * `ageMs` is computed on the device from a monotonic elapsed-realtime clock, never wall-clock time (ROOM-10).
 */
data class EntrantFix(
    val position: LatLng,
    val accuracyM: Float,
    val ageMs: Long,
    val isMock: Boolean = false,
)

/**
 * Pure reference validation rules for ROOM-02 and ROOM-10 (LOCAL SIMULATION ONLY).
 *
 * Production authority boundary: the trusted copy of these checks must live in
 * `functions/src/lib/geo.ts` and never rely on client enforcement.
 *
 * TODO(C-02): PRD §13 still calls fix thresholds undecided; using ROOM-10 / Stack §8 adopted
 * defaults (30 s / 50 m / 100 m) pending owner confirmation.
 * TODO(DR-10): Both entrant and host fixes are client-reported; proximity is enforced against
 * honest clients only until the spoofing policy is finalized.
 * TODO(U-19): Backend aggregate telemetry for mock-location detections is still proposed.
 */
object RoomRules {
    const val MAX_FIX_AGE_SEC: Int = 30
    const val MAX_FIX_AGE_MS: Long = MAX_FIX_AGE_SEC * 1_000L
    const val MAX_ACCURACY_M: Float = 50f
    const val MAX_JOIN_DISTANCE_M: Double = 100.0
    const val DISCOVERY_RADIUS_M: Double = 200.0

    private const val EARTH_RADIUS_M: Double = 6_371_000.0

    /** Great-circle distance in metres between two WGS-84 coordinates using the Haversine formula. */
    fun haversineMeters(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)

        val sinHalfLat = sin(dLat / 2.0)
        val sinHalfLng = sin(dLng / 2.0)
        val h = sinHalfLat * sinHalfLat + cos(lat1) * cos(lat2) * sinHalfLng * sinHalfLng
        val clamped = h.coerceIn(0.0, 1.0)
        return 2.0 * EARTH_RADIUS_M * asin(sqrt(clamped))
    }

    /**
     * Validates a caller's own fix (reused by createRoom, findNearbyRooms, and requestJoin).
     * Evaluation order follows ROOM-10: structural validity -> mock -> age -> accuracy.
     */
    fun validateEntrantFix(
        fix: EntrantFix,
        maxFixAgeMs: Long = MAX_FIX_AGE_MS,
        maxAccuracyM: Float = MAX_ACCURACY_M,
    ): CommandResult<Unit> {
        if (!isStructurallyValid(fix.position, fix.accuracyM) || fix.ageMs < 0L) {
            return CommandResult.Rejected(
                reason = "INVALID_FIX",
                message = "Location fix is invalid. Wait for a valid GPS fix and retry.",
            )
        }
        if (fix.isMock) {
            return CommandResult.Rejected(
                reason = "LOCATION_MOCK",
                message = "Disable mock location apps and try again.",
            )
        }
        if (fix.ageMs > maxFixAgeMs) {
            return CommandResult.Rejected(
                reason = "LOCATION_STALE",
                message = "Your location is outdated. Wait for a fresh fix and retry.",
            )
        }
        if (fix.accuracyM > maxAccuracyM) {
            return CommandResult.Rejected(
                reason = "LOCATION_INACCURATE",
                message = "Location accuracy is too low. Move to open sky and retry.",
            )
        }
        return CommandResult.Ok(Unit)
    }

    /**
     * Validates a stored host fix from RTDB `locations/{hostUid}` against server time (`nowMs`).
     * Used by first-join proximity (ROOM-10) and nearby discovery live-fix re-checks (ROOM-07).
     */
    fun isHostFixValid(
        hostFix: LocationFix?,
        nowMs: Long,
        maxFixAgeMs: Long = MAX_FIX_AGE_MS,
        maxAccuracyM: Float = MAX_ACCURACY_M,
    ): Boolean {
        if (hostFix == null) return false
        if (!isStructurallyValid(hostFix.position, hostFix.accuracyM)) return false
        if (hostFix.isMock) return false
        val ageMs = nowMs - hostFix.tsMs
        if (ageMs < 0L || ageMs > maxFixAgeMs) return false
        if (hostFix.accuracyM > maxAccuracyM) return false
        return true
    }

    /**
     * Enforces ROOM-10 and ROOM-02 for a first-time room entrant.
     *
     * Returns `CommandResult.Ok(distanceM)` for backend join-request recording (system design/03 §3.2).
     * On `TOO_FAR`, the rejection message intentionally omits the exact distance (ROOM-02).
     */
    fun validateFirstJoinProximity(
        entrantFix: EntrantFix,
        hostFix: LocationFix?,
        nowMs: Long,
        maxFixAgeMs: Long = MAX_FIX_AGE_MS,
        maxAccuracyM: Float = MAX_ACCURACY_M,
        maxJoinDistanceM: Double = MAX_JOIN_DISTANCE_M,
    ): CommandResult<Double> {
        val entrantCheck = validateEntrantFix(entrantFix, maxFixAgeMs, maxAccuracyM)
        if (entrantCheck is CommandResult.Rejected) return entrantCheck

        if (!isHostFixValid(hostFix, nowMs, maxFixAgeMs, maxAccuracyM)) {
            return CommandResult.Rejected(
                reason = "HOST_LOCATION_UNAVAILABLE",
                message = "Host location is unavailable. Ask the host to keep the app open, then retry.",
            )
        }

        val distanceM = haversineMeters(entrantFix.position, hostFix!!.position)
        if (distanceM > maxJoinDistanceM) {
            return CommandResult.Rejected(
                reason = "TOO_FAR",
                message = "Move closer to the host and try again.",
            )
        }
        return CommandResult.Ok(distanceM)
    }

    private fun isStructurallyValid(position: LatLng, accuracyM: Float): Boolean {
        return position.lat.isFinite() &&
                position.lng.isFinite() &&
                position.lat in -90.0..90.0 &&
                position.lng in -180.0..180.0 &&
                accuracyM.isFinite() &&
                accuracyM >= 0f
    }
}