package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.fake.FakeClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

typealias LocationMap = Map<Uid, LocationFix>
typealias PresenceMap = Map<Uid, PresenceState>

/**
 * DEMO/TEST ONLY — LOCAL SIMULATION: not real Firebase.
 *
 * In-memory trusted backend simulation for ROOM-01..ROOM-12.
 * Implements both [RoomRepository] (commands) and [RoomContext] (read-only view for other features).
 *
 * Production authority boundary: in production, identity comes from Firebase Auth, commands run
 * in TypeScript Cloud Functions (`functions/src/rooms.ts`, `sweepExpiredRooms`), and read isolation
 * plus deny-all on `discoveryIndex` are enforced by RTDB Security Rules.
 */
class FakeRoomBackend(
    private val clock: FakeClock = FakeClock(),
    private val codeGenerator: () -> String = defaultCodeGenerator(),
) : RoomRepository, RoomContext {

    // TODO(ROOM-01): App Links domain and room code format are TBD in system design/07.
    private val appLinksBaseUrl = "https://jalanterus.example/r/"

    /** Backend-only discovery record (ROOM-07). Never exposed to clients. */
    private data class DiscoveryEntry(
        val position: LatLng,
        val updatedAtMs: Long,
    )

    private data class StoredRoom(
        val meta: RoomMeta,
        val verifiedMembers: Map<Uid, Long>, // uid -> verifiedAtMs (separate from participation/presence)
        val participants: Map<Uid, RoomMember>,
        val presence: PresenceMap,
        val presenceLastChanged: Map<Uid, Long>,
        val locations: LocationMap,
        val joinRequests: Map<Uid, JoinRequestRecord>,
        val route: SharedRoute?,
    )

    private data class BackendSnapshot(
        val rooms: Map<String, StoredRoom> = emptyMap(),
        val roomCodes: Map<String, String> = emptyMap(),             // code -> roomId
        val roomInvites: Map<String, String> = emptyMap(),           // active inviteToken -> roomId
        val revokedInvites: Map<String, String> = emptyMap(),        // disabled/replaced token -> roomId
        val discoveryIndex: Map<String, DiscoveryEntry> = emptyMap(), // roomId -> DiscoveryEntry (backend-only)
        val createRequestIds: Map<String, CreatedRoom> = emptyMap(), // "$uid:$requestId" -> CreatedRoom
    )

    private val lock = Any()
    private var nextRoomSeq = 1
    private var nextTokenSeq = 1

    private val _currentUid = MutableStateFlow<Uid?>(RoomFixtures.HOST_UID)
    override val currentUid: StateFlow<Uid?> = _currentUid.asStateFlow()

    private val displayNames = RoomFixtures.DISPLAY_NAMES.toMutableMap()

    private val liveState = MutableStateFlow(BackendSnapshot())
    // While simulated offline, observers see the frozen pre-disconnect snapshot until reconnect (ROOM-06).
    private val observedState = MutableStateFlow(BackendSnapshot())

    private val _offline = MutableStateFlow(false)
    val offline: StateFlow<Boolean> = _offline.asStateFlow()

    /** Optional simulation delay in milliseconds to exercise "Sending…" UI states. */
    @Volatile
    var latencyMs: Long = 0L

    /** One-shot forced failure reason (e.g. "RATE_LIMITED", "PROVIDER_UNAVAILABLE"). */
    @Volatile
    var failNext: CommandResult.Rejected? = null

    fun actAs(uid: Uid?, displayName: String? = null) {
        synchronized(lock) {
            if (uid != null && !displayName.isNullOrBlank()) {
                displayNames[uid] = displayName
            }
            _currentUid.value = uid
        }
    }

    fun setOffline(isOffline: Boolean) {
        synchronized(lock) {
            if (_offline.value == isOffline) return
            val uid = _currentUid.value
            _offline.value = isOffline
            if (uid != null) {
                val targetPresence = if (isOffline) PresenceState.DISCONNECTED else PresenceState.CONNECTED
                updatePresenceLocked(uid, targetPresence)
            }
            if (!isOffline) {
                // Reconnect restores authoritative backend state (ROOM-06).
                observedState.value = liveState.value
            }
        }
    }

    /** Test/demo helper: simulates another device (such as the host) going offline/online (ROOM-09). */
    fun setMemberPresenceForDemo(roomId: String, uid: Uid, state: PresenceState) {
        synchronized(lock) {
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return
            if (room.meta.status != RoomStatus.ACTIVE) return
            if (!room.participants.containsKey(uid)) return
            val nowMs = clock.now()
            val updatedRoom = room.copy(
                presence = room.presence + (uid to state),
                presenceLastChanged = room.presenceLastChanged + (uid to nowMs),
            )
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
        }
    }

    fun reset() {
        synchronized(lock) {
            nextRoomSeq = 1
            nextTokenSeq = 1
            failNext = null
            latencyMs = 0L
            _offline.value = false
            _currentUid.value = RoomFixtures.HOST_UID
            displayNames.clear()
            displayNames.putAll(RoomFixtures.DISPLAY_NAMES)
            val empty = BackendSnapshot()
            liveState.value = empty
            observedState.value = empty
        }
    }

    /** Test/demo helper: simulates TripLocationService updating a member's live fix in RTDB. */
    fun setMemberLocationForDemo(roomId: String, uid: Uid, fix: LocationFix) {
        synchronized(lock) {
            val room = liveState.value.rooms[roomId] ?: return
            if (room.meta.status != RoomStatus.ACTIVE) return
            if (room.participants[uid]?.participation != Participation.ACTIVE) return
            val updatedRoom = room.copy(locations = room.locations + (uid to fix))
            commitLocked(liveState.value.copy(rooms = liveState.value.rooms + (roomId to updatedRoom)))
        }
    }

    /** Test/demo helper: simulates the backend publishing a new canonical route version (for ROOM-06 / voting). */
    fun publishRouteForDemo(roomId: String, route: SharedRoute) {
        synchronized(lock) {
            val room = liveState.value.rooms[roomId] ?: return
            if (room.meta.status != RoomStatus.ACTIVE) return
            val updatedRoom = room.copy(route = route)
            commitLocked(liveState.value.copy(rooms = liveState.value.rooms + (roomId to updatedRoom)))
        }
    }

    override suspend fun createRoom(
        name: String,
        entryMode: EntryMode,
        fix: EntrantFix,
        requestId: String?,
    ): CommandResult<CreatedRoom> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val trimmedName = name.trim()
            if (trimmedName.isEmpty()) {
                return@synchronized CommandResult.Rejected("INVALID_INPUT", "Room name cannot be blank.")
            }

            if (requestId != null) {
                val idempotencyKey = "$uid:$requestId"
                liveState.value.createRequestIds[idempotencyKey]?.let { existing ->
                    return@synchronized CommandResult.Ok(existing)
                }
            }

            val fixCheck = RoomRules.validateEntrantFix(fix)
            if (fixCheck is CommandResult.Rejected) return@synchronized fixCheck

            val nowMs = clock.now()
            val roomId = "room-${nextRoomSeq++}"
            val code = generateUniqueCodeLocked()
            val inviteToken = if (entryMode == EntryMode.LINK_DISABLED) null else nextInviteTokenLocked()
            val inviteLink = inviteToken?.let { "$appLinksBaseUrl$it" }
            val hostName = displayNames[uid] ?: uid

            val meta = RoomMeta(
                roomId = roomId,
                name = trimmedName,
                code = code,
                hostUid = uid,
                hostDisplayName = hostName,
                entryMode = entryMode,
                inviteToken = inviteToken,
                inviteLink = inviteLink,
                status = RoomStatus.ACTIVE,
                createdAtMs = nowMs,
                lastActivityAtMs = nowMs,
            )

            // ADR-03: RTDB server timestamp of the host's initial location write.
            val hostLocation = LocationFix(
                position = fix.position,
                headingDeg = null,
                accuracyM = fix.accuracyM,
                tsMs = nowMs,
                isMock = false,
            )

            val storedRoom = StoredRoom(
                meta = meta,
                verifiedMembers = mapOf(uid to nowMs),
                participants = mapOf(uid to RoomMember(uid, hostName, RoomRole.HOST, Participation.ACTIVE)),
                presence = mapOf(uid to PresenceState.CONNECTED),
                presenceLastChanged = mapOf(uid to nowMs),
                locations = mapOf(uid to hostLocation),
                joinRequests = emptyMap(),
                route = null,
            )

            val created = CreatedRoom(roomId, code, inviteToken, inviteLink)
            val snap = liveState.value
            val updatedInvites = if (inviteToken != null) snap.roomInvites + (inviteToken to roomId) else snap.roomInvites
            val updatedReqIds = if (requestId != null) {
                snap.createRequestIds + ("$uid:$requestId" to created)
            } else {
                snap.createRequestIds
            }

            commitLocked(
                snap.copy(
                    rooms = snap.rooms + (roomId to storedRoom),
                    roomCodes = snap.roomCodes + (code to roomId),
                    roomInvites = updatedInvites,
                    discoveryIndex = snap.discoveryIndex + (roomId to DiscoveryEntry(fix.position, nowMs)),
                    createRequestIds = updatedReqIds,
                )
            )
            CommandResult.Ok(created)
        }
    }

    override suspend fun findNearbyRooms(fix: EntrantFix): CommandResult<List<NearbyRoom>> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            if (_currentUid.value == null) return@synchronized authRequired()

            // TODO(DR-05): Rate limits for nearby discovery are Decision required.
            val fixCheck = RoomRules.validateEntrantFix(fix)
            if (fixCheck is CommandResult.Rejected) return@synchronized fixCheck

            val nowMs = clock.now()
            val snap = liveState.value
            val results = mutableListOf<NearbyRoom>()

            for ((roomId, indexEntry) in snap.discoveryIndex) {
                val indexDist = RoomRules.haversineMeters(fix.position, indexEntry.position)
                if (indexDist > RoomRules.DISCOVERY_RADIUS_M) continue

                val room = snap.rooms[roomId] ?: continue
                if (room.meta.status != RoomStatus.ACTIVE) continue

                // ROOM-07 & TODO(U-13): Re-check candidate host's live fix; exclude stale/inaccurate/far hosts.
                val hostFix = room.locations[room.meta.hostUid]
                if (!RoomRules.isHostFixValid(hostFix, nowMs)) continue
                val liveDist = RoomRules.haversineMeters(fix.position, hostFix!!.position)
                if (liveDist > RoomRules.DISCOVERY_RADIUS_M) continue

                results += NearbyRoom(
                    roomId = room.meta.roomId,
                    name = room.meta.name,
                    code = room.meta.code,
                    hostDisplayName = room.meta.hostDisplayName,
                )
            }

            CommandResult.Ok(results)
        }
    }

    override suspend fun requestJoin(
        roomRef: RoomRef,
        via: JoinVia,
        fix: EntrantFix,
    ): CommandResult<JoinOutcome> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value

            // TODO(DR-05): Rate limits for code lookup and discovery are Decision required.
            val resolvedRoomId = when (roomRef) {
                is RoomRef.ByRoomId -> roomRef.roomId
                is RoomRef.ByCode -> snap.roomCodes[roomRef.code.trim().uppercase()]
                    ?: return@synchronized roomNotFound()
                is RoomRef.ByInviteToken -> {
                    val activeId = snap.roomInvites[roomRef.inviteToken]
                    if (activeId != null) {
                        activeId
                    } else if (snap.revokedInvites.containsKey(roomRef.inviteToken)) {
                        return@synchronized CommandResult.Rejected(
                            reason = "LINKS_DISABLED",
                            message = "This invitation link is disabled or no longer valid.",
                        )
                    } else {
                        return@synchronized roomNotFound()
                    }
                }
            }

            val room = snap.rooms[resolvedRoomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }

            val nowMs = clock.now()

            // ROOM-05: Verified membership persists for THIS room only; returning members skip all checks.
            if (room.verifiedMembers.containsKey(uid)) {
                val existingMember = room.participants[uid]
                val role = existingMember?.role ?: if (uid == room.meta.hostUid) RoomRole.HOST else RoomRole.MEMBER
                val name = existingMember?.displayName ?: displayNames[uid] ?: uid
                val reactivated = room.copy(
                    meta = room.meta.copy(lastActivityAtMs = nowMs),
                    participants = room.participants + (uid to RoomMember(uid, name, role, Participation.ACTIVE)),
                    presence = room.presence + (uid to PresenceState.CONNECTED),
                    presenceLastChanged = room.presenceLastChanged + (uid to nowMs),
                )
                commitLocked(snap.copy(rooms = snap.rooms + (resolvedRoomId to reactivated)))
                return@synchronized CommandResult.Ok(JoinOutcome(resolvedRoomId, JoinResultStatus.ALREADY_VERIFIED))
            }

            // ROOM-04: Link entry rejected when links are disabled.
            if (via == JoinVia.LINK && room.meta.entryMode == EntryMode.LINK_DISABLED) {
                return@synchronized CommandResult.Rejected(
                    reason = "LINKS_DISABLED",
                    message = "Invitation links are disabled for this room.",
                )
            }

            // Idempotency (system design/04 §3): repeated request while pending returns pending.
            if (room.joinRequests[uid]?.status == JoinRequestStatus.PENDING) {
                return@synchronized CommandResult.Ok(JoinOutcome(resolvedRoomId, JoinResultStatus.PENDING))
            }

            // ROOM-02 & ROOM-10: First-time entrant proximity and fix validation (all channels).
            val proximityCheck = RoomRules.validateFirstJoinProximity(
                entrantFix = fix,
                hostFix = room.locations[room.meta.hostUid],
                nowMs = nowMs,
            )
            if (proximityCheck is CommandResult.Rejected) return@synchronized proximityCheck
            val distanceM = (proximityCheck as CommandResult.Ok).value

            val entrantName = displayNames[uid] ?: uid
            // TODO(U-01): Entry-channel approval semantics are Decision required; using Proposed
            // interpretation (APPROVAL_REQUIRED: all channels need approval; ANYONE_WITH_LINK:
            // no approval for any channel; LINK_DISABLED: link rejected, code/discovery need approval).
            val requiresApproval = when (room.meta.entryMode) {
                EntryMode.APPROVAL_REQUIRED -> true
                EntryMode.ANYONE_WITH_LINK -> false
                EntryMode.LINK_DISABLED -> true
            }

            if (requiresApproval) {
                val record = JoinRequestRecord(
                    uid = uid,
                    displayName = entrantName,
                    via = via,
                    status = JoinRequestStatus.PENDING,
                    requestedAtMs = nowMs,
                    distanceM = distanceM,
                )
                val updated = room.copy(
                    meta = room.meta.copy(lastActivityAtMs = nowMs),
                    joinRequests = room.joinRequests + (uid to record),
                )
                commitLocked(snap.copy(rooms = snap.rooms + (resolvedRoomId to updated)))
                CommandResult.Ok(JoinOutcome(resolvedRoomId, JoinResultStatus.PENDING))
            } else {
                val record = JoinRequestRecord(
                    uid = uid,
                    displayName = entrantName,
                    via = via,
                    status = JoinRequestStatus.APPROVED,
                    requestedAtMs = nowMs,
                    distanceM = distanceM,
                )
                val updated = verifyMemberLocked(room, uid, entrantName, record, nowMs)
                commitLocked(snap.copy(rooms = snap.rooms + (resolvedRoomId to updated)))
                CommandResult.Ok(JoinOutcome(resolvedRoomId, JoinResultStatus.VERIFIED))
            }
        }
    }

    override suspend fun approveJoin(roomId: String, targetUid: Uid): CommandResult<Unit> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }
            if (room.meta.hostUid != uid) {
                return@synchronized notHost()
            }

            // TODO(U-20): Declining or expiring pending join requests is Decision required.
            // TODO(U-26): Approval does not repeat proximity; proximity was validated at request time.
            val req = room.joinRequests[targetUid]
                ?: return@synchronized CommandResult.Rejected("INVALID_INPUT", "Join request not found.")
            if (req.status == JoinRequestStatus.APPROVED) {
                return@synchronized CommandResult.Ok(Unit)
            }

            val updated = verifyMemberLocked(
                room = room,
                uid = targetUid,
                displayName = req.displayName,
                approvedRecord = req.copy(status = JoinRequestStatus.APPROVED),
                nowMs = clock.now(),
            )
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updated)))
            CommandResult.Ok(Unit)
        }
    }

    override suspend fun acceptAll(roomId: String): CommandResult<List<Uid>> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }
            if (room.meta.hostUid != uid) {
                return@synchronized notHost()
            }

            val pending = room.joinRequests.values.filter { it.status == JoinRequestStatus.PENDING }
            val nowMs = clock.now()
            var updatedRoom = room
            val approvedUids = mutableListOf<Uid>()

            for (req in pending) {
                updatedRoom = verifyMemberLocked(
                    room = updatedRoom,
                    uid = req.uid,
                    displayName = req.displayName,
                    approvedRecord = req.copy(status = JoinRequestStatus.APPROVED),
                    nowMs = nowMs,
                )
                approvedUids += req.uid
            }

            if (approvedUids.isNotEmpty()) {
                commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
            }
            CommandResult.Ok(approvedUids)
        }
    }

    override suspend fun updateRoomSettings(
        roomId: String,
        entryMode: EntryMode?,
        fix: EntrantFix?,
    ): CommandResult<RoomMeta> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }
            if (room.meta.hostUid != uid) {
                return@synchronized notHost()
            }

            if (fix != null) {
                val fixCheck = RoomRules.validateEntrantFix(fix)
                if (fixCheck is CommandResult.Rejected) return@synchronized fixCheck
            }

            val nowMs = clock.now()
            var newInvites = snap.roomInvites
            var newRevoked = snap.revokedInvites
            var newToken = room.meta.inviteToken
            var newLink = room.meta.inviteLink
            val targetMode = entryMode ?: room.meta.entryMode

            if (entryMode != null && entryMode != room.meta.entryMode) {
                if (entryMode == EntryMode.LINK_DISABLED) {
                    if (newToken != null) {
                        newInvites = newInvites - newToken
                        newRevoked = newRevoked + (newToken to roomId)
                    }
                    newToken = null
                    newLink = null
                } else if (room.meta.entryMode == EntryMode.LINK_DISABLED) {
                    val freshToken = nextInviteTokenLocked()
                    newToken = freshToken
                    newLink = "$appLinksBaseUrl$freshToken"
                    newInvites = newInvites + (freshToken to roomId)
                }
            }

            val updatedMeta = room.meta.copy(
                entryMode = targetMode,
                inviteToken = newToken,
                inviteLink = newLink,
                lastActivityAtMs = nowMs,
            )

            val updatedLocations = if (fix != null) {
                room.locations + (
                        uid to LocationFix(
                            position = fix.position,
                            headingDeg = room.locations[uid]?.headingDeg,
                            accuracyM = fix.accuracyM,
                            tsMs = nowMs,
                            isMock = false,
                        )
                        )
            } else {
                room.locations
            }

            // ROOM-07: Host can re-index discovery position via updateRoomSettings(fix).
            val updatedDiscovery = if (fix != null) {
                snap.discoveryIndex + (roomId to DiscoveryEntry(fix.position, nowMs))
            } else {
                snap.discoveryIndex
            }

            val updatedRoom = room.copy(meta = updatedMeta, locations = updatedLocations)
            commitLocked(
                snap.copy(
                    rooms = snap.rooms + (roomId to updatedRoom),
                    roomInvites = newInvites,
                    revokedInvites = newRevoked,
                    discoveryIndex = updatedDiscovery,
                )
            )
            CommandResult.Ok(updatedMeta)
        }
    }

    override suspend fun leaveRoom(roomId: String): CommandResult<Unit> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            val member = room.participants[uid]
                ?: return@synchronized CommandResult.Rejected("NOT_ACTIVE_MEMBER", "You are not a member of this room.")

            if (member.participation == Participation.LEFT) {
                return@synchronized CommandResult.Ok(Unit)
            }

            // ROOM-12 & ADR-07: set participation Left and delete own location & presence.
            // Host leaving does not end the room (ROOM-09). Verified membership, votes, and SOS untouched.
            val nowMs = clock.now()
            val updatedRoom = room.copy(
                meta = room.meta.copy(lastActivityAtMs = nowMs),
                participants = room.participants + (uid to member.copy(participation = Participation.LEFT)),
                locations = room.locations - uid,
                presence = room.presence - uid,
                presenceLastChanged = room.presenceLastChanged - uid,
            )
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
            CommandResult.Ok(Unit)
        }
    }

    override suspend fun rejoinRoom(roomId: String): CommandResult<RoomMeta> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }
            // TODO(DR-01): Host removal of a verified member is Decision required.
            if (!room.verifiedMembers.containsKey(uid)) {
                return@synchronized CommandResult.Rejected(
                    reason = "NOT_VERIFIED",
                    message = "You must join near the host for your first entry into this room.",
                )
            }

            val existing = room.participants[uid]
            val role = existing?.role ?: if (uid == room.meta.hostUid) RoomRole.HOST else RoomRole.MEMBER
            val name = existing?.displayName ?: displayNames[uid] ?: uid
            val nowMs = clock.now()

            val updatedRoom = room.copy(
                meta = room.meta.copy(lastActivityAtMs = nowMs),
                participants = room.participants + (uid to RoomMember(uid, name, role, Participation.ACTIVE)),
                presence = room.presence + (uid to PresenceState.CONNECTED),
                presenceLastChanged = room.presenceLastChanged + (uid to nowMs),
            )
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
            CommandResult.Ok(updatedRoom.meta)
        }
    }

    override suspend fun endRoom(roomId: String): CommandResult<Unit> {
        preflightCommand()?.let { return it }

        return synchronized(lock) {
            val uid = _currentUid.value ?: return@synchronized authRequired()
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.hostUid != uid) {
                return@synchronized notHost()
            }

            endAndDeleteRoomLocked(roomId)
            CommandResult.Ok(Unit)
        }
    }

    /**
     * ROOM-08: Simulates the hourly Cloud Scheduler `sweepExpiredRooms` job driven by [FakeClock].
     * Returns the room IDs that were inactive for at least 24 hours and deleted.
     */
    fun sweepExpiredRooms(): List<String> {
        return synchronized(lock) {
            val nowMs = clock.now()
            val activeRoomIds = liveState.value.discoveryIndex.keys.toList() // ADR-04: enumerate via discoveryIndex
            val expiredIds = mutableListOf<String>()

            for (roomId in activeRoomIds) {
                val room = liveState.value.rooms[roomId] ?: continue
                // TODO(U-03): Inactivity = latest of lastActivityAt, newest location ts, newest presence change.
                val latestLocationTs = room.locations.values.maxOfOrNull { it.tsMs } ?: Long.MIN_VALUE
                val latestPresenceTs = room.presenceLastChanged.values.maxOfOrNull { it } ?: Long.MIN_VALUE
                val latestActivityMs = maxOf(room.meta.lastActivityAtMs, latestLocationTs, latestPresenceTs)

                if (nowMs - latestActivityMs >= INACTIVITY_EXPIRY_MS) {
                    endAndDeleteRoomLocked(roomId)
                    expiredIds += roomId
                }
            }
            expiredIds
        }
    }

    // --- RoomContext (read-only view for other features; enforces ROOM-12 active-member reads) ---

    override fun observeMembers(roomId: String): Flow<List<RoomMember>> =
        combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine emptyList()
            if (!canReadLiveRoom(room, uid)) return@combine emptyList()
            room.participants.values.toList()
        }

    override fun observeLocations(roomId: String): Flow<LocationMap> {
        return combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine emptyMap()
            if (!canReadLiveRoom(room, uid)) return@combine emptyMap()
            room.locations
        }
    }

    override fun observeRoute(roomId: String): Flow<SharedRoute?> =
        combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine null
            if (!canReadLiveRoom(room, uid)) return@combine null
            room.route
        }

    override fun observeRoomReadState(roomId: String): Flow<RoomReadState> =
        combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine RoomReadState.EndedOrNotFound
            if (room.meta.status != RoomStatus.ACTIVE) return@combine RoomReadState.EndedOrNotFound
            if (uid == null) return@combine RoomReadState.DeniedNotMember
            val participation = room.participants[uid]?.participation
            when (participation) {
                Participation.ACTIVE -> RoomReadState.Active(room.meta)
                Participation.LEFT -> RoomReadState.DeniedLeft
                null -> RoomReadState.DeniedNotMember
            }
        }

    override fun observePendingRequests(roomId: String): Flow<List<JoinRequestRecord>> =
        combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine emptyList()
            if (uid == null || room.meta.status != RoomStatus.ACTIVE) return@combine emptyList()
            if (uid == room.meta.hostUid) {
                room.joinRequests.values.filter { it.status == JoinRequestStatus.PENDING }
            } else {
                // system design/04 §12: requester may read their own join request entry.
                listOfNotNull(room.joinRequests[uid]?.takeIf { it.status == JoinRequestStatus.PENDING })
            }
        }

    override fun observeUserRooms(): Flow<List<UserRoomEntry>> =
        combine(observedState, _currentUid) { snap, uid ->
            if (uid == null) return@combine emptyList()
            snap.rooms.values
                .filter { it.meta.status == RoomStatus.ACTIVE && it.verifiedMembers.containsKey(uid) }
                .map { room ->
                    UserRoomEntry(
                        roomId = room.meta.roomId,
                        name = room.meta.name,
                        verifiedAtMs = room.verifiedMembers.getValue(uid),
                        participation = room.participants[uid]?.participation ?: Participation.LEFT,
                    )
                }
        }

    /** ROOM-09: True when the host is both Active in the room and Connected. */
    override fun observeHostOnline(roomId: String): Flow<Boolean> =
        combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine false
            if (!canReadLiveRoom(room, uid)) return@combine false
            val hostUid = room.meta.hostUid
            room.participants[hostUid]?.participation == Participation.ACTIVE &&
                    room.presence[hostUid] == PresenceState.CONNECTED
        }

    fun observePresence(roomId: String): Flow<PresenceMap> {
        return combine(observedState, _currentUid) { snap, uid ->
            val room = snap.rooms[roomId] ?: return@combine emptyMap()
            if (!canReadLiveRoom(room, uid)) return@combine emptyMap()
            room.presence
        }
    }

    // --- Internal helpers ---

    private fun endAndDeleteRoomLocked(roomId: String) {
        val snap = liveState.value
        val room = snap.rooms[roomId] ?: return

        // Phase 1 (ADR-08): mark status ENDED so observers transition cleanly.
        val endedRoom = room.copy(meta = room.meta.copy(status = RoomStatus.ENDED))
        commitLocked(snap.copy(rooms = snap.rooms + (roomId to endedRoom)))

        // Phase 2 (ADR-08 & TODO(U-14)): delete all room data, indexes, and restore entries (no tombstone).
        val afterPhase1 = liveState.value
        commitLocked(
            afterPhase1.copy(
                rooms = afterPhase1.rooms - roomId,
                roomCodes = afterPhase1.roomCodes - room.meta.code,
                roomInvites = afterPhase1.roomInvites.filterValues { it != roomId },
                revokedInvites = afterPhase1.revokedInvites.filterValues { it != roomId },
                discoveryIndex = afterPhase1.discoveryIndex - roomId,
                createRequestIds = afterPhase1.createRequestIds.filterValues { it.roomId != roomId },
            )
        )
    }

    private suspend fun preflightCommand(): CommandResult.Rejected? {
        val wait = latencyMs
        if (wait > 0L) delay(wait)
        val forced = failNext
        if (forced != null) {
            failNext = null
            return forced
        }
        if (_offline.value) {
            return CommandResult.Rejected("PROVIDER_UNAVAILABLE", "You are offline. Reconnect and retry.")
        }
        return null
    }

    private fun canReadLiveRoom(room: StoredRoom, uid: Uid?): Boolean {
        if (uid == null || room.meta.status != RoomStatus.ACTIVE) return false
        return room.participants[uid]?.participation == Participation.ACTIVE
    }

    private fun verifyMemberLocked(
        room: StoredRoom,
        uid: Uid,
        displayName: String,
        approvedRecord: JoinRequestRecord,
        nowMs: Long,
    ): StoredRoom {
        val role = if (uid == room.meta.hostUid) RoomRole.HOST else RoomRole.MEMBER
        return room.copy(
            meta = room.meta.copy(lastActivityAtMs = nowMs),
            verifiedMembers = room.verifiedMembers + (uid to nowMs),
            participants = room.participants + (uid to RoomMember(uid, displayName, role, Participation.ACTIVE)),
            presence = room.presence + (uid to PresenceState.CONNECTED),
            presenceLastChanged = room.presenceLastChanged + (uid to nowMs),
            joinRequests = room.joinRequests + (uid to approvedRecord),
        )
    }

    private fun updatePresenceLocked(uid: Uid, state: PresenceState) {
        val snap = liveState.value
        val nowMs = clock.now()
        val updatedRooms = snap.rooms.mapValues { (_, room) ->
            if (room.participants[uid]?.participation == Participation.ACTIVE) {
                room.copy(
                    presence = room.presence + (uid to state),
                    presenceLastChanged = room.presenceLastChanged + (uid to nowMs),
                )
            } else {
                room
            }
        }
        val updated = snap.copy(rooms = updatedRooms)
        liveState.value = updated
        if (!_offline.value) {
            observedState.value = updated
        }
    }

    private fun commitLocked(updated: BackendSnapshot) {
        liveState.value = updated
        if (!_offline.value) {
            observedState.value = updated
        }
    }

    private fun generateUniqueCodeLocked(): String {
        repeat(100) {
            val candidate = codeGenerator().trim().uppercase()
            if (candidate.isNotEmpty() && !liveState.value.roomCodes.containsKey(candidate)) {
                return candidate
            }
        }
        error("Unable to generate unique room code")
    }

    private fun nextInviteTokenLocked(): String = "inv-token-${nextTokenSeq++}"

    private fun authRequired() =
        CommandResult.Rejected("AUTH_REQUIRED", "Sign in with Google before using convoy rooms.")

    private fun roomNotFound() =
        CommandResult.Rejected("ROOM_NOT_FOUND", "Room not found or no longer available.")

    private fun notHost() =
        CommandResult.Rejected("NOT_HOST", "Only the convoy host can perform this action.")

    companion object {
        const val INACTIVITY_EXPIRY_MS: Long = 24L * 60L * 60L * 1_000L
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun defaultCodeGenerator(): () -> String {
            var counter = 0
            return {
                val n = counter++
                val base = CODE_ALPHABET.length
                val chars = CharArray(6) { idx ->
                    val shift = (n * 31 + idx * 7 + 13) % base
                    CODE_ALPHABET[shift]
                }
                String(chars)
            }
        }
    }

    /**
     * LOC-01: Simulates direct RTDB write to `rooms/{roomId}/locations/{targetUid}` guarded by Security Rules.
     * Enforces: connected, signed in, owner-only (`targetUid == currentUid`), Active room & participation,
     * valid numeric ranges, `mock == false`, server timestamp `ts == now` (ADR-03), latest-only overwrite.
     */
    fun publishLocationFix(
        roomId: String,
        targetUid: Uid,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float,
        isMock: Boolean = false,
    ): CommandResult<LocationFix> {
        return synchronized(lock) {
            if (_offline.value) {
                return@synchronized CommandResult.Rejected(
                    reason = "PROVIDER_UNAVAILABLE",
                    message = "Offline: location sharing is paused until reconnected.",
                )
            }
            val uid = _currentUid.value ?: return@synchronized authRequired()
            if (targetUid != uid) {
                return@synchronized CommandResult.Rejected(
                    reason = "PERMISSION_DENIED",
                    message = "You can only publish your own location.",
                )
            }
            val snap = liveState.value
            val room = snap.rooms[roomId] ?: return@synchronized roomNotFound()
            if (room.meta.status != RoomStatus.ACTIVE) {
                return@synchronized CommandResult.Rejected("ROOM_ENDED", "This room has ended.")
            }
            if (room.participants[uid]?.participation != Participation.ACTIVE) {
                return@synchronized CommandResult.Rejected(
                    reason = "NOT_ACTIVE_MEMBER",
                    message = "Only active room members can share locations.",
                )
            }
            if (isMock) {
                return@synchronized CommandResult.Rejected(
                    reason = "LOCATION_MOCK",
                    message = "Mock locations are not shared.",
                )
            }
            val validHeading = headingDeg == null || (headingDeg.isFinite() && headingDeg in 0f..360f)
            val validPosition = position.lat.isFinite() &&
                    position.lng.isFinite() &&
                    position.lat in -90.0..90.0 &&
                    position.lng in -180.0..180.0
            val validAccuracy = accuracyM.isFinite() && accuracyM >= 0f
            if (!validPosition || !validAccuracy || !validHeading) {
                return@synchronized CommandResult.Rejected(
                    reason = "INVALID_FIX",
                    message = "Location coordinates, heading, or accuracy are out of range.",
                )
            }

            // ADR-03: stamp with authoritative server time (FakeClock locally), overwrite latest only.
            val storedFix = LocationFix(
                position = position,
                headingDeg = headingDeg,
                accuracyM = accuracyM,
                tsMs = clock.now(),
                isMock = false,
            )
            val updatedRoom = room.copy(locations = room.locations + (uid to storedFix))
            commitLocked(snap.copy(rooms = snap.rooms + (roomId to updatedRoom)))
            CommandResult.Ok(storedFix)
        }
    }
}