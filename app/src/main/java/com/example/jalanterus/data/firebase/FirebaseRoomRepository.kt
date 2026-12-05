package com.example.jalanterus.data.firebase

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.room.CreatedRoom
import com.example.jalanterus.data.room.EntrantFix
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.JoinOutcome
import com.example.jalanterus.data.room.JoinRequestRecord
import com.example.jalanterus.data.room.JoinRequestStatus
import com.example.jalanterus.data.room.JoinResultStatus
import com.example.jalanterus.data.room.JoinVia
import com.example.jalanterus.data.room.NearbyRoom
import com.example.jalanterus.data.room.RoomMeta
import com.example.jalanterus.data.room.RoomReadState
import com.example.jalanterus.data.room.RoomRef
import com.example.jalanterus.data.room.RoomRepository
import com.example.jalanterus.data.room.RoomStatus
import com.example.jalanterus.data.room.UserRoomEntry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

private typealias RoomLocationMap = Map<Uid, LocationFix>

/**
 * Live Firebase Auth + RTDB + Cloud Functions implementation of [RoomRepository] and [RoomContext].
 * Works identically against the local Firebase Emulator Suite and cloud `jalanterus-dev`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseRoomRepository(
    private val auth: FirebaseAuth = FirebaseEmulators.auth(),
    private val database: FirebaseDatabase = FirebaseEmulators.database(),
    private val functions: FirebaseFunctions = FirebaseEmulators.functions(),
) : RoomRepository, RoomContext {

    private sealed interface SnapshotEvent {
        data class Value(val snapshot: DataSnapshot) : SnapshotEvent
        data object PermissionDenied : SnapshotEvent
    }

    private val _currentUid = MutableStateFlow(auth.currentUser?.uid)
    override val currentUid: StateFlow<Uid?> = _currentUid.asStateFlow()

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _currentUid.value = firebaseAuth.currentUser?.uid
    }

    init {
        auth.addAuthStateListener(authListener)
    }

    // --- Cloud Function Commands ---

    override suspend fun createRoom(
        name: String,
        entryMode: EntryMode,
        fix: EntrantFix,
        requestId: String?,
    ): CommandResult<CreatedRoom> = callFunction(
        name = "createRoom",
        payload = buildMap {
            put("name", name)
            put("entryMode", entryMode.name)
            put("fix", fix.toPayload())
            if (requestId != null) put("requestId", requestId)
        },
    ) { raw ->
        val map = raw.asStringMap()
        CreatedRoom(
            roomId = map.reqString("roomId"),
            code = map.reqString("code"),
            inviteToken = map["inviteToken"] as? String,
            inviteLink = map["inviteLink"] as? String,
        )
    }

    override suspend fun findNearbyRooms(fix: EntrantFix): CommandResult<List<NearbyRoom>> =
        callFunction(
            name = "findNearbyRooms",
            payload = mapOf("fix" to fix.toPayload()),
        ) { raw ->
            val list = (raw.asStringMap()["rooms"] as? List<*>) ?: emptyList<Any>()
            list.mapNotNull { item ->
                val map = (item as? Map<*, *>) ?: return@mapNotNull null
                NearbyRoom(
                    roomId = map["roomId"] as? String ?: return@mapNotNull null,
                    name = map["name"] as? String ?: return@mapNotNull null,
                    code = map["code"] as? String ?: return@mapNotNull null,
                    hostDisplayName = map["hostDisplayName"] as? String ?: "",
                )
            }
        }

    override suspend fun requestJoin(
        roomRef: RoomRef,
        via: JoinVia,
        fix: EntrantFix,
    ): CommandResult<JoinOutcome> {
        val (refType, refValue) = when (roomRef) {
            is RoomRef.ByRoomId -> "ROOM_ID" to roomRef.roomId
            is RoomRef.ByCode -> "CODE" to roomRef.code
            is RoomRef.ByInviteToken -> "INVITE_TOKEN" to roomRef.inviteToken
        }
        return callFunction(
            name = "requestJoin",
            payload = mapOf(
                "refType" to refType,
                "refValue" to refValue,
                "via" to via.name,
                "fix" to fix.toPayload(),
            ),
        ) { raw ->
            val map = raw.asStringMap()
            JoinOutcome(
                roomId = map.reqString("roomId"),
                status = JoinResultStatus.valueOf(map.reqString("status")),
            )
        }
    }

    override suspend fun approveJoin(roomId: String, targetUid: Uid): CommandResult<Unit> =
        callFunction(
            name = "approveJoin",
            payload = mapOf("roomId" to roomId, "targetUid" to targetUid),
        ) { Unit }

    override suspend fun acceptAll(roomId: String): CommandResult<List<Uid>> =
        callFunction(
            name = "acceptAll",
            payload = mapOf("roomId" to roomId),
        ) { raw ->
            val list = (raw.asStringMap()["approvedUids"] as? List<*>) ?: emptyList<Any>()
            list.mapNotNull { it as? String }
        }

    override suspend fun updateRoomSettings(
        roomId: String,
        entryMode: EntryMode?,
        fix: EntrantFix?,
    ): CommandResult<RoomMeta> = callFunction(
        name = "updateRoomSettings",
        payload = buildMap {
            put("roomId", roomId)
            if (entryMode != null) put("entryMode", entryMode.name)
            if (fix != null) put("fix", fix.toPayload())
        },
    ) { raw -> raw.asStringMap().toRoomMeta() }

    override suspend fun leaveRoom(roomId: String): CommandResult<Unit> =
        callFunction(name = "leaveRoom", payload = mapOf("roomId" to roomId)) { Unit }

    override suspend fun rejoinRoom(roomId: String): CommandResult<RoomMeta> =
        callFunction(name = "rejoinRoom", payload = mapOf("roomId" to roomId)) { raw ->
            raw.asStringMap().toRoomMeta()
        }

    override suspend fun endRoom(roomId: String): CommandResult<Unit> =
        callFunction(name = "endRoom", payload = mapOf("roomId" to roomId)) { Unit }

    // --- RTDB Realtime Observations ---

    override fun observeRoomReadState(roomId: String): Flow<RoomReadState> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(RoomReadState.DeniedNotMember)
            } else {
                combine(
                    observeEvents(database.reference.child("rooms").child(roomId).child("meta")),
                    observeUserRooms(),
                ) { metaEvent, userRooms ->
                    when (metaEvent) {
                        is SnapshotEvent.Value -> {
                            val meta = metaEvent.snapshot.toRoomMeta()
                            if (meta != null && meta.status == RoomStatus.ACTIVE) {
                                RoomReadState.Active(meta)
                            } else {
                                RoomReadState.EndedOrNotFound
                            }
                        }

                        SnapshotEvent.PermissionDenied -> {
                            val saved = userRooms.firstOrNull { it.roomId == roomId }
                            when {
                                saved?.participation == Participation.LEFT -> RoomReadState.DeniedLeft
                                else -> RoomReadState.DeniedNotMember
                            }
                        }
                    }
                }
            }
        }

    override fun observePendingRequests(roomId: String): Flow<List<JoinRequestRecord>> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                observeEvents(database.reference.child("rooms").child(roomId).child("joinRequests"))
                    .flatMapLatest { event ->
                        val list = when (event) {
                            is SnapshotEvent.Value -> event.snapshot.children.mapNotNull { child ->
                                val reqUid = child.child("uid").getValue(String::class.java)
                                    ?: child.key ?: return@mapNotNull null
                                val via = child.child("via").getValue(String::class.java)
                                    ?.let { runCatching { JoinVia.valueOf(it) }.getOrNull() }
                                    ?: JoinVia.CODE
                                val status = child.child("status").getValue(String::class.java)
                                    ?.let { runCatching { JoinRequestStatus.valueOf(it) }.getOrNull() }
                                    ?: JoinRequestStatus.PENDING
                                if (status != JoinRequestStatus.PENDING) return@mapNotNull null
                                JoinRequestRecord(
                                    uid = reqUid,
                                    displayName = child.child("displayName").getValue(String::class.java)
                                        ?: reqUid,
                                    via = via,
                                    status = status,
                                    requestedAtMs = child.child("requestedAtMs").getValue(Long::class.java)
                                        ?: 0L,
                                    distanceM = child.child("distanceM").getValue(Double::class.java)
                                        ?: 0.0,
                                )
                            }

                            SnapshotEvent.PermissionDenied -> emptyList()
                        }
                        flowOf(list)
                    }
            }
        }

    override fun observeUserRooms(): Flow<List<UserRoomEntry>> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                observeEvents(database.reference.child("userRooms").child(uid)).flatMapLatest { event ->
                    val list = when (event) {
                        is SnapshotEvent.Value -> event.snapshot.children.mapNotNull { child ->
                            val rId = child.child("roomId").getValue(String::class.java)
                                ?: child.key ?: return@mapNotNull null
                            val participation = child.child("participation").getValue(String::class.java)
                                ?.let { runCatching { Participation.valueOf(it) }.getOrNull() }
                                ?: Participation.ACTIVE
                            UserRoomEntry(
                                roomId = rId,
                                name = child.child("name").getValue(String::class.java) ?: rId,
                                verifiedAtMs = child.child("verifiedAtMs").getValue(Long::class.java) ?: 0L,
                                participation = participation,
                            )
                        }

                        SnapshotEvent.PermissionDenied -> emptyList()
                    }
                    flowOf(list)
                }
            }
        }

    override fun observeHostOnline(roomId: String): Flow<Boolean> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(false)
            } else {
                val roomRef = database.reference.child("rooms").child(roomId)
                combine(
                    observeEvents(roomRef.child("meta")),
                    observeEvents(roomRef.child("participants")),
                    observeEvents(roomRef.child("presence")),
                ) { metaEv, partEv, presEv ->
                    val metaSnap = (metaEv as? SnapshotEvent.Value)?.snapshot ?: return@combine false
                    val partSnap = (partEv as? SnapshotEvent.Value)?.snapshot ?: return@combine false
                    val presSnap = (presEv as? SnapshotEvent.Value)?.snapshot ?: return@combine false
                    val hostUid = metaSnap.child("hostUid").getValue(String::class.java)
                        ?: return@combine false
                    val isActive = partSnap.child(hostUid).child("participation")
                        .getValue(String::class.java) == "ACTIVE"
                    val isConnected = presSnap.child(hostUid).child("state")
                        .getValue(String::class.java) == "CONNECTED"
                    isActive && isConnected
                }
            }
        }

    override fun observeMembers(roomId: String): Flow<List<RoomMember>> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyList())
            } else {
                observeEvents(database.reference.child("rooms").child(roomId).child("participants"))
                    .flatMapLatest { event ->
                        val members = when (event) {
                            is SnapshotEvent.Value -> event.snapshot.children.mapNotNull { child ->
                                val memberUid = child.child("uid").getValue(String::class.java)
                                    ?: child.key ?: return@mapNotNull null
                                val role = child.child("role").getValue(String::class.java)
                                    ?.let { runCatching { RoomRole.valueOf(it) }.getOrNull() }
                                    ?: RoomRole.MEMBER
                                val participation = child.child("participation").getValue(String::class.java)
                                    ?.let { runCatching { Participation.valueOf(it) }.getOrNull() }
                                    ?: Participation.ACTIVE
                                RoomMember(
                                    uid = memberUid,
                                    displayName = child.child("displayName").getValue(String::class.java)
                                        ?: memberUid,
                                    role = role,
                                    participation = participation,
                                )
                            }

                            SnapshotEvent.PermissionDenied -> emptyList()
                        }
                        flowOf(members)
                    }
            }
        }

    override fun observeLocations(roomId: String): Flow<RoomLocationMap> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(emptyMap())
            } else {
                observeEvents(database.reference.child("rooms").child(roomId).child("locations"))
                    .flatMapLatest { event ->
                        val map = when (event) {
                            is SnapshotEvent.Value -> buildMap {
                                for (child in event.snapshot.children) {
                                    val memberUid = child.key ?: continue
                                    val lat = child.child("lat").getValue(Double::class.java) ?: continue
                                    val lng = child.child("lng").getValue(Double::class.java) ?: continue
                                    val acc = child.child("accuracyM").getValue(Double::class.java)?.toFloat()
                                        ?: continue
                                    val ts = child.child("tsMs").getValue(Long::class.java) ?: continue
                                    val heading = child.child("headingDeg").getValue(Double::class.java)?.toFloat()
                                    val isMock = child.child("isMock").getValue(Boolean::class.java) ?: false
                                    put(
                                        memberUid,
                                        LocationFix(
                                            position = LatLng(lat, lng),
                                            headingDeg = heading,
                                            accuracyM = acc,
                                            tsMs = ts,
                                            isMock = isMock,
                                        ),
                                    )
                                }
                            }

                            SnapshotEvent.PermissionDenied -> emptyMap()
                        }
                        flowOf(map)
                    }
            }
        }

    override fun observeRoute(roomId: String): Flow<SharedRoute?> =
        currentUid.flatMapLatest { uid ->
            if (uid == null) {
                flowOf(null)
            } else {
                observeEvents(database.reference.child("rooms").child(roomId).child("route"))
                    .flatMapLatest { event ->
                        val route = (event as? SnapshotEvent.Value)?.snapshot?.toSharedRoute()
                        flowOf(route)
                    }
            }
        }

    // --- Helpers ---

    private fun observeEvents(ref: DatabaseReference): Flow<SnapshotEvent> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(SnapshotEvent.Value(snapshot))
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(SnapshotEvent.PermissionDenied)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private suspend fun <T> callFunction(
        name: String,
        payload: Map<String, Any>,
        parse: (Any?) -> T,
    ): CommandResult<T> = try {
        val result = functions.getHttpsCallable(name).call(payload).awaitResult()
        CommandResult.Ok(parse(result.getData()))
    } catch (e: FirebaseFunctionsException) {
        val details = e.details as? Map<*, *>
        val reason = (details?.get("reason") as? String) ?: when (e.code) {
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> "AUTH_REQUIRED"
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> "PERMISSION_DENIED"
            FirebaseFunctionsException.Code.NOT_FOUND -> "ROOM_NOT_FOUND"
            else -> "PROVIDER_UNAVAILABLE"
        }
        CommandResult.Rejected(reason = reason, message = e.message ?: reason)
    } catch (e: Exception) {
        CommandResult.Rejected(
            reason = "PROVIDER_UNAVAILABLE",
            message = e.message ?: "Unable to reach Firebase backend.",
        )
    }

    private fun EntrantFix.toPayload(): Map<String, Any> = mapOf(
        "lat" to position.lat,
        "lng" to position.lng,
        "accuracyM" to accuracyM.toDouble(),
        "ageMs" to ageMs,
        "isMock" to isMock,
    )

    private fun Any?.asStringMap(): Map<String, Any?> {
        val map = (this as? Map<*, *>) ?: emptyMap<Any?, Any?>()
        return map.entries.mapNotNull { (k, v) -> (k as? String)?.let { it to v } }.toMap()
    }

    private fun Map<String, Any?>.reqString(key: String): String =
        (this[key] as? String) ?: error("Missing string field '$key'")

    private fun Map<String, Any?>.toRoomMeta(): RoomMeta = RoomMeta(
        roomId = reqString("roomId"),
        name = reqString("name"),
        code = reqString("code"),
        hostUid = reqString("hostUid"),
        hostDisplayName = (this["hostDisplayName"] as? String) ?: "",
        entryMode = EntryMode.valueOf(reqString("entryMode")),
        inviteToken = this["inviteToken"] as? String,
        inviteLink = this["inviteLink"] as? String,
        status = RoomStatus.valueOf(reqString("status")),
        createdAtMs = (this["createdAtMs"] as? Number)?.toLong() ?: 0L,
        lastActivityAtMs = (this["lastActivityAtMs"] as? Number)?.toLong() ?: 0L,
    )

    private fun DataSnapshot.toRoomMeta(): RoomMeta? {
        if (!exists()) return null
        val roomId = child("roomId").getValue(String::class.java) ?: return null
        val name = child("name").getValue(String::class.java) ?: return null
        val code = child("code").getValue(String::class.java) ?: return null
        val hostUid = child("hostUid").getValue(String::class.java) ?: return null
        val entryMode = child("entryMode").getValue(String::class.java)
            ?.let { runCatching { EntryMode.valueOf(it) }.getOrNull() } ?: return null
        val status = child("status").getValue(String::class.java)
            ?.let { runCatching { RoomStatus.valueOf(it) }.getOrNull() } ?: return null
        return RoomMeta(
            roomId = roomId,
            name = name,
            code = code,
            hostUid = hostUid,
            hostDisplayName = child("hostDisplayName").getValue(String::class.java) ?: hostUid,
            entryMode = entryMode,
            inviteToken = child("inviteToken").getValue(String::class.java),
            inviteLink = child("inviteLink").getValue(String::class.java),
            status = status,
            createdAtMs = child("createdAtMs").getValue(Long::class.java) ?: 0L,
            lastActivityAtMs = child("lastActivityAtMs").getValue(Long::class.java) ?: 0L,
        )
    }

    private fun DataSnapshot.toSharedRoute(): SharedRoute? {
        if (!exists()) return null
        val routeId = child("routeId").getValue(String::class.java) ?: return null
        val version = child("version").getValue(Int::class.java) ?: return null
        val destination = child("destination").toPlace() ?: return null
        val originLat = child("origin").child("lat").getValue(Double::class.java) ?: return null
        val originLng = child("origin").child("lng").getValue(Double::class.java) ?: return null
        val etaSec = child("etaSec").getValue(Int::class.java) ?: 0
        val mode = child("travelMode").getValue(String::class.java)
            ?.let { runCatching { TravelMode.valueOf(it) }.getOrNull() } ?: TravelMode.DRIVE
        val stops = child("stops").children.mapNotNull { it.toPlace() }
        return SharedRoute(
            routeId = routeId,
            version = version,
            destination = destination,
            stops = stops,
            origin = LatLng(originLat, originLng),
            polyline = child("polyline").getValue(String::class.java),
            etaSec = etaSec,
            travelMode = mode,
        )
    }

    private fun DataSnapshot.toPlace(): Place? {
        val id = child("placeId").getValue(String::class.java)
            ?: child("id").getValue(String::class.java) ?: return null
        val name = child("name").getValue(String::class.java) ?: return null
        val lat = child("lat").getValue(Double::class.java)
            ?: child("position").child("lat").getValue(Double::class.java) ?: return null
        val lng = child("lng").getValue(Double::class.java)
            ?: child("position").child("lng").getValue(Double::class.java) ?: return null
        return Place(id, name, LatLng(lat, lng))
    }
}
