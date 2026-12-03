package com.example.jalanterus.feature.room

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.room.EntrantFix
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.JoinRequestRecord
import com.example.jalanterus.data.room.JoinResultStatus
import com.example.jalanterus.data.room.JoinVia
import com.example.jalanterus.data.room.NearbyRoom
import com.example.jalanterus.data.room.RoomReadState
import com.example.jalanterus.data.room.RoomRef
import com.example.jalanterus.data.room.RoomRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Room state holder for ROOM-01..ROOM-12.
 * Depends only on [RoomRepository] and [RoomContext] so ANIQ can keep this ViewModel unchanged
 * when replacing the draft screen with final UI and when swapping fakes for Firebase.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomViewModel(
    private val repository: RoomRepository,
    private val roomContext: RoomContext,
) : ViewModel() {

    private data class RoomObservation(
        val readState: RoomReadState? = null,
        val members: List<RoomMember> = emptyList(),
        val pendingRequests: List<JoinRequestRecord> = emptyList(),
        val hostOnline: Boolean = false,
    )

    private data class LocalState(
        val nearbyRooms: List<NearbyRoom> = emptyList(),
        val joinStatus: JoinResultStatus? = null,
        val isPendingCommand: Boolean = false,
        val pendingCommandLabel: String? = null,
        val lastOutcomeMessage: String? = null,
        val lastRejectionReason: String? = null,
        val positionPreset: PositionPreset = PositionPreset.M_50,
        val fixAgeSec: Int = 2,
        val fixAccuracyM: Float = 10f,
        val fixIsMock: Boolean = false,
    )

    private val selectedRoomId = MutableStateFlow<String?>(null)
    private val localState = MutableStateFlow(LocalState())

    private val roomObservation: Flow<RoomObservation> = selectedRoomId.flatMapLatest { roomId ->
        if (roomId == null) {
            flowOf(RoomObservation())
        } else {
            combine(
                repository.observeRoomReadState(roomId),
                roomContext.observeMembers(roomId),
                repository.observePendingRequests(roomId),
                repository.observeHostOnline(roomId),
            ) { readState, members, pendingRequests, hostOnline ->
                RoomObservation(
                    readState = readState,
                    members = members,
                    pendingRequests = pendingRequests,
                    hostOnline = hostOnline,
                )
            }
        }
    }

    val uiState: StateFlow<RoomUiState> = combine(
        roomContext.currentUid,
        repository.observeUserRooms(),
        selectedRoomId,
        roomObservation,
        localState,
    ) { uid, userRooms, roomId, obs, local ->
        RoomUiState(
            currentUid = uid,
            selectedRoomId = roomId,
            roomReadState = obs.readState,
            members = obs.members,
            pendingRequests = obs.pendingRequests,
            userRooms = userRooms,
            nearbyRooms = local.nearbyRooms,
            hostOnline = obs.hostOnline,
            joinStatus = local.joinStatus,
            isPendingCommand = local.isPendingCommand,
            pendingCommandLabel = local.pendingCommandLabel,
            lastOutcomeMessage = local.lastOutcomeMessage,
            lastRejectionReason = local.lastRejectionReason,
            positionPreset = local.positionPreset,
            fixAgeSec = local.fixAgeSec,
            fixAccuracyM = local.fixAccuracyM,
            fixIsMock = local.fixIsMock,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RoomUiState(),
    )

    // --- Fix controls (for demo testing of ROOM-02 and ROOM-10 boundaries) ---

    fun setPositionPreset(preset: PositionPreset) {
        localState.update { it.copy(positionPreset = preset) }
    }

    fun setFixAgeSec(ageSec: Int) {
        localState.update { it.copy(fixAgeSec = ageSec.coerceAtLeast(0)) }
    }

    fun setFixAccuracyM(accuracyM: Float) {
        localState.update { it.copy(fixAccuracyM = accuracyM.coerceAtLeast(0f)) }
    }

    fun setFixIsMock(isMock: Boolean) {
        localState.update { it.copy(fixIsMock = isMock) }
    }

    // --- Room commands (ROOM-01..ROOM-12) ---

    fun selectRoom(roomId: String?) {
        selectedRoomId.value = roomId
        localState.update { it.copy(joinStatus = null, lastRejectionReason = null) }
    }

    fun createRoom(name: String, entryMode: EntryMode) {
        runCommand(
            label = "Creating room…",
            action = { repository.createRoom(name = name, entryMode = entryMode, fix = currentFix()) },
            onSuccess = { created ->
                selectedRoomId.value = created.roomId
                localState.update {
                    it.copy(
                        joinStatus = null,
                        lastOutcomeMessage = "Created room ${created.code}",
                    )
                }
            },
        )
    }

    fun discoverNearbyRooms() {
        runCommand(
            label = "Searching nearby rooms…",
            action = { repository.findNearbyRooms(currentFix()) },
            onSuccess = { rooms ->
                localState.update {
                    it.copy(
                        nearbyRooms = rooms,
                        lastOutcomeMessage = "Found ${rooms.size} nearby room(s)",
                    )
                }
            },
        )
    }

    fun joinByDiscovery(roomId: String) {
        requestJoin(RoomRef.ByRoomId(roomId), JoinVia.DISCOVERY)
    }

    fun joinByCode(code: String) {
        requestJoin(RoomRef.ByCode(code), JoinVia.CODE)
    }

    fun joinByInviteToken(inviteToken: String) {
        requestJoin(RoomRef.ByInviteToken(inviteToken), JoinVia.LINK)
    }

    fun approveJoin(targetUid: Uid) {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Approving request…",
            action = { repository.approveJoin(roomId, targetUid) },
            onSuccess = {
                localState.update { it.copy(lastOutcomeMessage = "Approved $targetUid") }
            },
        )
    }

    fun acceptAll() {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Accepting all requests…",
            action = { repository.acceptAll(roomId) },
            onSuccess = { approved ->
                localState.update { it.copy(lastOutcomeMessage = "Approved ${approved.size} request(s)") }
            },
        )
    }

    fun updateEntryMode(entryMode: EntryMode) {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Updating settings…",
            action = { repository.updateRoomSettings(roomId = roomId, entryMode = entryMode) },
            onSuccess = { meta ->
                localState.update { it.copy(lastOutcomeMessage = "Entry mode set to ${meta.entryMode}") }
            },
        )
    }

    fun leaveRoom() {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Leaving room…",
            action = { repository.leaveRoom(roomId) },
            onSuccess = {
                localState.update {
                    it.copy(
                        joinStatus = null,
                        lastOutcomeMessage = "Left room. Rejoin anytime without proximity checks.",
                    )
                }
            },
        )
    }

    fun rejoinRoom(roomId: String? = selectedRoomId.value) {
        val targetId = roomId ?: return
        runCommand(
            label = "Rejoining room…",
            action = { repository.rejoinRoom(targetId) },
            onSuccess = { meta ->
                selectedRoomId.value = meta.roomId
                localState.update {
                    it.copy(
                        joinStatus = JoinResultStatus.ALREADY_VERIFIED,
                        lastOutcomeMessage = "Rejoined ${meta.name}",
                    )
                }
            },
        )
    }

    fun endRoom() {
        val roomId = selectedRoomId.value ?: return
        runCommand(
            label = "Ending room…",
            action = { repository.endRoom(roomId) },
            onSuccess = {
                localState.update {
                    it.copy(
                        joinStatus = null,
                        lastOutcomeMessage = "Room ended and shared data deleted.",
                    )
                }
            },
        )
    }

    // --- Internal helpers ---

    private fun requestJoin(roomRef: RoomRef, via: JoinVia) {
        runCommand(
            label = "Requesting to join…",
            action = { repository.requestJoin(roomRef = roomRef, via = via, fix = currentFix()) },
            onSuccess = { outcome ->
                selectedRoomId.value = outcome.roomId
                val summary = when (outcome.status) {
                    JoinResultStatus.VERIFIED -> "Joined room (verified)"
                    JoinResultStatus.PENDING -> "Join request pending host approval"
                    JoinResultStatus.ALREADY_VERIFIED -> "Restored verified membership"
                }
                localState.update {
                    it.copy(
                        joinStatus = outcome.status,
                        lastOutcomeMessage = summary,
                    )
                }
            },
        )
    }

    private fun currentFix(): EntrantFix {
        val local = localState.value
        return EntrantFix(
            position = local.positionPreset.latLng,
            accuracyM = local.fixAccuracyM,
            ageMs = local.fixAgeSec * 1_000L,
            isMock = local.fixIsMock,
        )
    }

    private fun <T> runCommand(
        label: String,
        action: suspend () -> CommandResult<T>,
        onSuccess: (T) -> Unit,
    ) {
        viewModelScope.launch {
            localState.update {
                it.copy(
                    isPendingCommand = true,
                    pendingCommandLabel = label,
                    lastRejectionReason = null,
                )
            }
            try {
                when (val result = action()) {
                    is CommandResult.Ok -> onSuccess(result.value)
                    is CommandResult.Rejected -> {
                        localState.update {
                            it.copy(
                                lastRejectionReason = result.reason,
                                lastOutcomeMessage = result.message ?: result.reason,
                            )
                        }
                    }
                }
            } finally {
                localState.update {
                    it.copy(
                        isPendingCommand = false,
                        pendingCommandLabel = null,
                    )
                }
            }
        }
    }
}