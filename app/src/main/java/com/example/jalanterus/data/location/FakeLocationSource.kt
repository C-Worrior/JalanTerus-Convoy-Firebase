package com.example.jalanterus.data.location

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.room.FakeRoomBackend
import com.example.jalanterus.data.room.PresenceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/**
 * DEMO/TEST ONLY — LOCAL SIMULATION: not real Fused Location Provider or RTDB.
 *
 * Implements [LocationRepository] against [FakeRoomBackend] and [FakeClock] to exercise
 * LOC-01 (owner-only latest-location writes), LOC-02 (4 s target ticker, offline pause,
 * immediate fresh fix on reconnect), and LOC-03 (server-time age and stale labels).
 */
class FakeLocationSource(
    private val roomBackend: FakeRoomBackend,
    private val clock: FakeClock,
    private val staleThresholdMs: Long = LocationFreshness.DEFAULT_STALE_THRESHOLD_MS,
) : LocationRepository {

    /** Proposed target interval (~4 s, LOC-02). Not a device guarantee (DR-09). */
    @Volatile
    var updateIntervalMs: Long = LocationFreshness.DEFAULT_UPDATE_INTERVAL_MS

    private val _sharingState = MutableStateFlow(LocationSharingState.SHARING)
    val sharingState: StateFlow<LocationSharingState> = _sharingState.asStateFlow()

    private val lastPublishedAtMs = mutableMapOf<String, Long>()
    private val demoStepByUid = mutableMapOf<Uid, Int>()

    override suspend fun publishOwnFix(
        roomId: String,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float,
        isMock: Boolean,
    ): CommandResult<LocationFix> {
        val uid = roomBackend.currentUid.value
            ?: return CommandResult.Rejected("AUTH_REQUIRED", "Sign in before sharing location.")
        val result = roomBackend.publishLocationFix(
            roomId = roomId,
            targetUid = uid,
            position = position,
            headingDeg = headingDeg,
            accuracyM = accuracyM,
            isMock = isMock,
        )
        if (result is CommandResult.Ok) {
            lastPublishedAtMs["$roomId:$uid"] = result.value.tsMs
            _sharingState.value = LocationSharingState.SHARING
        } else if (roomBackend.offline.value) {
            _sharingState.value = LocationSharingState.PAUSED_OFFLINE
        }
        return result
    }

    /** Test helper for AT-27: attempts to write a fix under another member's UID. */
    fun attemptWriteForUid(
        roomId: String,
        targetUid: Uid,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float,
        isMock: Boolean = false,
    ): CommandResult<LocationFix> {
        return roomBackend.publishLocationFix(
            roomId = roomId,
            targetUid = targetUid,
            position = position,
            headingDeg = headingDeg,
            accuracyM = accuracyM,
            isMock = isMock,
        )
    }

    /**
     * LOC-02 fake ticker: publishes only when connected and at least [updateIntervalMs] has elapsed
     * on [FakeClock] since the previous write. Returns `Ok(true)` if written, `Ok(false)` if throttled.
     */
    suspend fun tickOwnLocation(
        roomId: String,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float = 8f,
    ): CommandResult<Boolean> {
        if (roomBackend.offline.value) {
            _sharingState.value = LocationSharingState.PAUSED_OFFLINE
            return CommandResult.Rejected("PROVIDER_UNAVAILABLE", "Offline: location ticker paused.")
        }
        val uid = roomBackend.currentUid.value
            ?: return CommandResult.Rejected("AUTH_REQUIRED", "Sign in before sharing location.")

        val key = "$roomId:$uid"
        val lastTs = lastPublishedAtMs[key]
        if (lastTs != null && (clock.now() - lastTs) < updateIntervalMs) {
            return CommandResult.Ok(false)
        }

        return when (val written = publishOwnFix(roomId, position, headingDeg, accuracyM)) {
            is CommandResult.Ok -> CommandResult.Ok(true)
            is CommandResult.Rejected -> written
        }
    }

    /**
     * LOC-01 / LOC-02: Reconnects and immediately publishes a fresh fix (never a queued stale fix).
     */
    suspend fun reconnectAndPublishFreshFix(
        roomId: String,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float = 8f,
    ): CommandResult<LocationFix> {
        roomBackend.setOffline(false)
        return publishOwnFix(roomId, position, headingDeg, accuracyM)
    }

    /**
     * Demo helper: moves active members (except any paused UIDs) along a short northward path
     * and stamps each fix with current [FakeClock] time.
     */
    suspend fun autoMoveDemoMembers(roomId: String, pausedUids: Set<Uid> = emptySet()) {
        val members = roomBackend.observeMembers(roomId).first()
        val locations = roomBackend.observeLocations(roomId).first()
        val nowMs = clock.now()

        for (member in members) {
            if (member.participation != Participation.ACTIVE) continue
            if (member.uid in pausedUids) continue
            val currentPos = locations[member.uid]?.position ?: continue
            val step = (demoStepByUid[member.uid] ?: 0) + 1
            demoStepByUid[member.uid] = step
            val nextPos = LatLng(
                lat = currentPos.lat + 0.00020, // ~22 m north per tick
                lng = currentPos.lng + if (step % 2 == 0) 0.00004 else -0.00004,
            )
            val heading = if (step % 2 == 0) 12f else 348f
            roomBackend.setMemberLocationForDemo(
                roomId = roomId,
                uid = member.uid,
                fix = LocationFix(
                    position = nextPos,
                    headingDeg = heading,
                    accuracyM = 8f,
                    tsMs = nowMs,
                    isMock = false,
                ),
            )
        }
    }

    override fun observeMemberMarkers(roomId: String): Flow<List<MemberMarkerState>> {
        return combine(
            roomBackend.observeMembers(roomId),
            roomBackend.observeLocations(roomId),
            roomBackend.observePresence(roomId),
            clock.nowMs,
        ) { members, locations, presence, nowMs ->
            members
                .filter { it.participation == Participation.ACTIVE }
                .mapNotNull { member ->
                    val fix = locations[member.uid] ?: return@mapNotNull null
                    val age = LocationFreshness.ageMs(fix.tsMs, nowMs)
                    val stale = LocationFreshness.isStale(fix.tsMs, nowMs, staleThresholdMs)
                    val connected = presence[member.uid] == PresenceState.CONNECTED
                    MemberMarkerState(
                        uid = member.uid,
                        displayName = member.displayName,
                        position = fix.position,
                        headingDeg = fix.headingDeg,
                        accuracyM = fix.accuracyM,
                        ageMs = age,
                        isConnected = connected,
                        isStale = stale,
                        statusLabel = LocationFreshness.formatStatusLabel(age, stale, connected),
                    )
                }
        }
    }

    fun reset() {
        lastPublishedAtMs.clear()
        demoStepByUid.clear()
        updateIntervalMs = LocationFreshness.DEFAULT_UPDATE_INTERVAL_MS
        _sharingState.value = LocationSharingState.SHARING
    }
}