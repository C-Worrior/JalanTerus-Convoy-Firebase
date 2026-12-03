package com.example.jalanterus.feature.room

import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.JoinRequestRecord
import com.example.jalanterus.data.room.JoinResultStatus
import com.example.jalanterus.data.room.NearbyRoom
import com.example.jalanterus.data.room.RoomFixtures
import com.example.jalanterus.data.room.RoomMeta
import com.example.jalanterus.data.room.RoomReadState
import com.example.jalanterus.data.room.RoomStatus
import com.example.jalanterus.data.room.UserRoomEntry

/** Fixed coordinates for exercising ROOM-02 and ROOM-07 boundaries in the local demo. */
enum class PositionPreset(val label: String, val latLng: LatLng) {
    HOST_POINT("Host (0 m)", RoomFixtures.HOST_POS),
    M_50("50 m", RoomFixtures.POS_50M),
    M_99("99 m", RoomFixtures.POS_99M),
    M_100("100 m", RoomFixtures.POS_100M),
    M_101("101 m", RoomFixtures.POS_101M),
    M_150("150 m", RoomFixtures.POS_150M),
    M_250("250 m", RoomFixtures.POS_250M),
    KM_5("5 km", RoomFixtures.POS_5KM),
}

/**
 * UI state contract for ROOM-01..ROOM-12.
 * Consumed by AH SENG's draft RoomDemoScreen and later by ANIQ's final room screens.
 * Pending command status is kept strictly separate from confirmed backend state.
 */
data class RoomUiState(
    val currentUid: Uid? = null,
    val selectedRoomId: String? = null,
    val roomReadState: RoomReadState? = null,
    val members: List<RoomMember> = emptyList(),
    val pendingRequests: List<JoinRequestRecord> = emptyList(),
    val userRooms: List<UserRoomEntry> = emptyList(),
    val nearbyRooms: List<NearbyRoom> = emptyList(),
    val hostOnline: Boolean = false,
    val joinStatus: JoinResultStatus? = null,
    val isPendingCommand: Boolean = false,
    val pendingCommandLabel: String? = null,
    val lastOutcomeMessage: String? = null,
    val lastRejectionReason: String? = null,
    val positionPreset: PositionPreset = PositionPreset.M_50,
    val fixAgeSec: Int = 2,
    val fixAccuracyM: Float = 10f,
    val fixIsMock: Boolean = false,
) {
    val isSignedIn: Boolean get() = currentUid != null

    val room: RoomMeta?
        get() = (roomReadState as? RoomReadState.Active)?.meta

    val code: String? get() = room?.code
    val inviteToken: String? get() = room?.inviteToken
    val entryMode: EntryMode? get() = room?.entryMode
    val roomStatus: RoomStatus? get() = room?.status

    val isHost: Boolean
        get() = currentUid != null && currentUid == room?.hostUid

    val participation: Participation?
        get() = when (roomReadState) {
            is RoomReadState.Active -> Participation.ACTIVE
            RoomReadState.DeniedLeft -> Participation.LEFT
            RoomReadState.DeniedNotMember,
            RoomReadState.EndedOrNotFound,
            null,
                -> userRooms.firstOrNull { it.roomId == selectedRoomId }?.participation
        }
}