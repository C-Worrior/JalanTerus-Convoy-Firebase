package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Uid
import kotlinx.coroutines.flow.Flow

enum class EntryMode {
    APPROVAL_REQUIRED,
    ANYONE_WITH_LINK,
    LINK_DISABLED,
}

enum class JoinVia {
    DISCOVERY,
    CODE,
    LINK,
}

sealed interface RoomRef {
    data class ByRoomId(val roomId: String) : RoomRef
    data class ByCode(val code: String) : RoomRef
    data class ByInviteToken(val inviteToken: String) : RoomRef
}

enum class RoomStatus {
    ACTIVE,
    ENDED,
}

enum class PresenceState {
    CONNECTED,
    DISCONNECTED,
}

enum class JoinRequestStatus {
    PENDING,
    APPROVED,
}

enum class JoinResultStatus {
    VERIFIED,
    PENDING,
    ALREADY_VERIFIED,
}

data class CreatedRoom(
    val roomId: String,
    val code: String,
    val inviteToken: String?,
    val inviteLink: String?,
)

/** ROOM-07: Discovery result intentionally omits host coordinates and distance. */
data class NearbyRoom(
    val roomId: String,
    val name: String,
    val code: String,
    val hostDisplayName: String,
)

data class JoinOutcome(
    val roomId: String,
    val status: JoinResultStatus,
)

data class JoinRequestRecord(
    val uid: Uid,
    val displayName: String,
    val via: JoinVia,
    val status: JoinRequestStatus,
    val requestedAtMs: Long,
    val distanceM: Double,
)

data class RoomMeta(
    val roomId: String,
    val name: String,
    val code: String,
    val hostUid: Uid,
    val hostDisplayName: String,
    val entryMode: EntryMode,
    val inviteToken: String?,
    val inviteLink: String?,
    val status: RoomStatus,
    val createdAtMs: Long,
    val lastActivityAtMs: Long,
)

data class UserRoomEntry(
    val roomId: String,
    val name: String,
    val verifiedAtMs: Long,
    val participation: Participation,
)

sealed interface RoomReadState {
    data class Active(val meta: RoomMeta) : RoomReadState
    data object DeniedLeft : RoomReadState
    data object DeniedNotMember : RoomReadState
    data object EndedOrNotFound : RoomReadState
}

/** Room command and observation contract for ROOM-01..ROOM-12. */
interface RoomRepository {
    suspend fun createRoom(
        name: String,
        entryMode: EntryMode,
        fix: EntrantFix,
        requestId: String? = null,
    ): CommandResult<CreatedRoom>

    suspend fun findNearbyRooms(fix: EntrantFix): CommandResult<List<NearbyRoom>>

    suspend fun requestJoin(
        roomRef: RoomRef,
        via: JoinVia,
        fix: EntrantFix,
    ): CommandResult<JoinOutcome>

    suspend fun approveJoin(roomId: String, targetUid: Uid): CommandResult<Unit>

    suspend fun acceptAll(roomId: String): CommandResult<List<Uid>>

    suspend fun updateRoomSettings(
        roomId: String,
        entryMode: EntryMode? = null,
        fix: EntrantFix? = null,
    ): CommandResult<RoomMeta>

    suspend fun leaveRoom(roomId: String): CommandResult<Unit>

    suspend fun rejoinRoom(roomId: String): CommandResult<RoomMeta>

    suspend fun endRoom(roomId: String): CommandResult<Unit>

    fun observeRoomReadState(roomId: String): Flow<RoomReadState>

    fun observePendingRequests(roomId: String): Flow<List<JoinRequestRecord>>

    fun observeUserRooms(): Flow<List<UserRoomEntry>>

    fun observeHostOnline(roomId: String): Flow<Boolean>
}