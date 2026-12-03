package com.example.jalanterus.data.location

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Uid
import kotlinx.coroutines.flow.Flow

enum class LocationSharingState {
    SHARING,
    PAUSED_OFFLINE,
    PAUSED_PERMISSION_OR_OEM,
    STOPPED,
}

/**
 * UI-ready member marker state for LOC-03.
 * Consumed by AH SENG's draft LocationDemoPanel and later by ANIQ's Navigation SDK map (S1).
 */
data class MemberMarkerState(
    val uid: Uid,
    val displayName: String,
    val position: LatLng,
    val headingDeg: Float?,
    val accuracyM: Float,
    val ageMs: Long,
    val isConnected: Boolean,
    val isStale: Boolean,
    val statusLabel: String,
)

/**
 * Pure freshness calculation and accessible label formatting for LOC-03.
 *
 * TODO(U-10): Stale-location threshold is TBD; measure real update gaps in M1 before finalizing.
 * TODO(DR-09): Default 4 s interval is a working target (LOC-02), not a measured device guarantee.
 */
object LocationFreshness {
    const val DEFAULT_UPDATE_INTERVAL_MS: Long = 4_000L
    const val DEFAULT_STALE_THRESHOLD_MS: Long = 15_000L

    fun ageMs(fixTsMs: Long, nowMs: Long): Long = (nowMs - fixTsMs).coerceAtLeast(0L)

    fun isStale(
        fixTsMs: Long,
        nowMs: Long,
        staleThresholdMs: Long = DEFAULT_STALE_THRESHOLD_MS,
    ): Boolean = ageMs(fixTsMs, nowMs) > staleThresholdMs

    /** LOC-03 / PRD §11: never convey stale or offline state by colour alone. */
    fun formatStatusLabel(ageMs: Long, isStale: Boolean, isConnected: Boolean): String {
        val ageText = when {
            ageMs < 1_000L -> "just now"
            ageMs < 60_000L -> "${ageMs / 1_000L} s ago"
            else -> "${ageMs / 60_000L} min ago"
        }
        return when {
            !isConnected -> "Offline — last updated $ageText"
            isStale -> "Stale — last updated $ageText"
            else -> "Live — updated $ageText"
        }
    }
}

/**
 * Live location command and observation contract for LOC-01..LOC-03.
 * TODO(U-16): Sharing lifecycle and optional user pause control are Decision required.
 */
interface LocationRepository {
    suspend fun publishOwnFix(
        roomId: String,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float,
        isMock: Boolean = false,
    ): CommandResult<LocationFix>

    fun observeMemberMarkers(roomId: String): Flow<List<MemberMarkerState>>
}