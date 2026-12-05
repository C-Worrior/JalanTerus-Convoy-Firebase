package com.example.jalanterus.feature.room

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.data.firebase.FirebaseEmulators
import com.example.jalanterus.data.firebase.FirebaseLocationRepository
import com.example.jalanterus.data.firebase.awaitResult
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.ui.components.LargeActionButton
import com.google.firebase.auth.UserProfileChangeRequest
import java.util.Locale
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * End-to-end integration test screen backed by the real Firebase Auth, RTDB, and Functions Emulators.
 * Reuses [RoomViewModel] unchanged with [com.example.jalanterus.data.firebase.FirebaseRoomRepository].
 */
@Composable
fun FirebaseRoomDemoScreen(
    viewModel: RoomViewModel,
    locationRepository: FirebaseLocationRepository,
    modifier: Modifier = Modifier,
) {
    val ui by viewModel.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var roomName by remember { mutableStateOf("KL to Ipoh Convoy") }
    var joinCode by remember { mutableStateOf("") }
    var joinToken by remember { mutableStateOf("") }
    var authStatus by remember { mutableStateOf<String?>(null) }
    var locationStatus by remember { mutableStateOf<String?>(null) }

    val markers by remember(ui.selectedRoomId, locationRepository) {
        ui.selectedRoomId?.let { locationRepository.observeMemberMarkers(it) }
            ?: flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    fun signInAs(email: String, displayName: String) {
        scope.launch {
            authStatus = "Signing in as $displayName..."
            try {
                val auth = FirebaseEmulators.auth()
                val password = "password123"
                val result = try {
                    auth.signInWithEmailAndPassword(email, password).awaitResult()
                } catch (_: Exception) {
                    auth.createUserWithEmailAndPassword(email, password).awaitResult()
                }
                val user = result.user ?: error("Auth returned null user")
                if (user.displayName != displayName) {
                    val profile = UserProfileChangeRequest.Builder()
                        .setDisplayName(displayName)
                        .build()
                    user.updateProfile(profile).awaitResult()
                    user.getIdToken(true).awaitResult()
                }
                authStatus = "Signed in: $displayName (${user.uid.take(8)}...)"
            } catch (e: Exception) {
                authStatus = "Auth error: ${e.message}"
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Live Firebase Emulator Test", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Host: ${FirebaseEmulators.defaultHost()} | Auth :9099, RTDB :9000, Functions :5001",
            style = MaterialTheme.typography.bodySmall,
        )

        // --- 1. Auth Switcher (real Firebase Auth Emulator accounts) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("1. Firebase Auth Account", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Current UID: ${ui.currentUid ?: "Signed out"}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LargeActionButton(
                        text = "Host",
                        onClick = { signInAs("host@jalanterus.test", "Host (Aiman)") },
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = "Member 1",
                        onClick = { signInAs("m1@jalanterus.test", "Member 1 (Siti)") },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LargeActionButton(
                        text = "Member 2",
                        onClick = { signInAs("m2@jalanterus.test", "Member 2 (Mei Ling)") },
                        secondary = true,
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = "Sign Out",
                        onClick = {
                            FirebaseEmulators.auth().signOut()
                            authStatus = "Signed out"
                        },
                        secondary = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (authStatus != null) {
                    Text(authStatus!!, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // --- 2. GPS Fix Presets (tests ROOM-02 & ROOM-10 on Cloud Functions) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("2. Test GPS Fix", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Preset: ${ui.positionPreset.label} | Age: ${ui.fixAgeSec}s | Acc: ${ui.fixAccuracyM}m | Mock: ${ui.fixIsMock}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LargeActionButton(
                        text = "0 m",
                        onClick = { viewModel.setPositionPreset(PositionPreset.HOST_POINT) },
                        secondary = ui.positionPreset != PositionPreset.HOST_POINT,
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = "50 m",
                        onClick = { viewModel.setPositionPreset(PositionPreset.M_50) },
                        secondary = ui.positionPreset != PositionPreset.M_50,
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = "101 m",
                        onClick = { viewModel.setPositionPreset(PositionPreset.M_101) },
                        secondary = ui.positionPreset != PositionPreset.M_101,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LargeActionButton(
                        text = "150 m",
                        onClick = { viewModel.setPositionPreset(PositionPreset.M_150) },
                        secondary = ui.positionPreset != PositionPreset.M_150,
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = "5 km",
                        onClick = { viewModel.setPositionPreset(PositionPreset.KM_5) },
                        secondary = ui.positionPreset != PositionPreset.KM_5,
                        modifier = Modifier.weight(1f),
                    )
                    LargeActionButton(
                        text = if (ui.fixIsMock) "Mock: ON" else "Mock: OFF",
                        onClick = { viewModel.setFixIsMock(!ui.fixIsMock) },
                        secondary = !ui.fixIsMock,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // --- 3. Command Status ---
        if (ui.isPendingCommand || ui.lastOutcomeMessage != null || ui.lastRejectionReason != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (ui.isPendingCommand) {
                        Text("Pending: ${ui.pendingCommandLabel.orEmpty()}")
                    }
                    if (ui.lastRejectionReason != null) {
                        Text(
                            "Rejected [${ui.lastRejectionReason}]: ${ui.lastOutcomeMessage.orEmpty()}",
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (ui.lastOutcomeMessage != null) {
                        Text("Outcome: ${ui.lastOutcomeMessage}")
                    }
                }
            }
        }

        // --- 4. Create / Discover / Join ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("3. Create, Discover & Join", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = roomName,
                    onValueChange = { roomName = it },
                    label = { Text("Room Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                LargeActionButton(
                    text = "Create Room (Approval Required)",
                    onClick = { viewModel.createRoom(roomName, EntryMode.APPROVAL_REQUIRED) },
                    enabled = !ui.isPendingCommand,
                )
                LargeActionButton(
                    text = "Find Nearby Rooms (<= 200 m)",
                    onClick = { viewModel.discoverNearbyRooms() },
                    secondary = true,
                    enabled = !ui.isPendingCommand,
                )
                for (nearby in ui.nearbyRooms) {
                    LargeActionButton(
                        text = "Join Nearby: ${nearby.name} (${nearby.code})",
                        onClick = { viewModel.joinByDiscovery(nearby.roomId) },
                        secondary = true,
                    )
                }

                HorizontalDivider()
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it },
                    label = { Text("Room Code") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                LargeActionButton(
                    text = "Join by Code",
                    onClick = { viewModel.joinByCode(joinCode) },
                    enabled = joinCode.isNotBlank() && !ui.isPendingCommand,
                )

                OutlinedTextField(
                    value = joinToken,
                    onValueChange = { joinToken = it },
                    label = { Text("Invite Token") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                LargeActionButton(
                    text = "Join by Invite Token",
                    onClick = { viewModel.joinByInviteToken(joinToken) },
                    secondary = true,
                    enabled = joinToken.isNotBlank() && !ui.isPendingCommand,
                )
            }
        }

        // --- 5. Active Room State & Host/Member Actions ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("4. Selected Room & Membership", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Room ID: ${ui.selectedRoomId ?: "none"} | Read state: ${ui.roomReadState?.javaClass?.simpleName ?: "none"}",
                    style = MaterialTheme.typography.bodySmall,
                )

                val meta = ui.room
                if (meta != null) {
                    Text(
                        "${meta.name} | Code: ${meta.code} | Mode: ${meta.entryMode} | Host online: ${ui.hostOnline}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LargeActionButton(
                            text = "Copy Code",
                            onClick = { joinCode = meta.code },
                            secondary = true,
                            modifier = Modifier.weight(1f),
                        )
                        LargeActionButton(
                            text = "Copy Token",
                            onClick = { joinToken = meta.inviteToken.orEmpty() },
                            secondary = true,
                            enabled = meta.inviteToken != null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                if (ui.members.isNotEmpty()) {
                    Text("Members (${ui.members.size}):", style = MaterialTheme.typography.titleSmall)
                    for (m in ui.members) {
                        Text(
                            "- ${m.displayName} [${m.role} / ${m.participation}]",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (ui.pendingRequests.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Pending Requests (${ui.pendingRequests.size}):", style = MaterialTheme.typography.titleSmall)
                    for (req in ui.pendingRequests) {
                        val dist = String.format(Locale.US, "%.1f m", req.distanceM)
                        LargeActionButton(
                            text = "Approve ${req.displayName} ($dist via ${req.via})",
                            onClick = { viewModel.approveJoin(req.uid) },
                        )
                    }
                    LargeActionButton(
                        text = "Accept All Pending",
                        onClick = { viewModel.acceptAll() },
                        secondary = true,
                    )
                }

                if (ui.selectedRoomId != null) {
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LargeActionButton(
                            text = "Leave Room",
                            onClick = { viewModel.leaveRoom() },
                            secondary = true,
                            modifier = Modifier.weight(1f),
                        )
                        LargeActionButton(
                            text = "Rejoin Room",
                            onClick = { viewModel.rejoinRoom() },
                            secondary = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (ui.isHost) {
                        LargeActionButton(
                            text = "Disable Invite Links",
                            onClick = { viewModel.updateEntryMode(EntryMode.LINK_DISABLED) },
                            secondary = true,
                        )
                        LargeActionButton(
                            text = "End Room & Delete Data",
                            onClick = { viewModel.endRoom() },
                        )
                    }
                }

                if (ui.userRooms.isNotEmpty()) {
                    HorizontalDivider()
                    Text("My Verified Rooms (${ui.userRooms.size}):", style = MaterialTheme.typography.titleSmall)
                    for (entry in ui.userRooms) {
                        LargeActionButton(
                            text = "Select ${entry.name} [${entry.participation}]",
                            onClick = { viewModel.selectRoom(entry.roomId) },
                            secondary = true,
                        )
                    }
                }
            }
        }

        // --- 6. Live RTDB Locations ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("5. Live RTDB Locations (LOC-01..03)", style = MaterialTheme.typography.titleMedium)
                val activeRoomId = ui.selectedRoomId
                if (activeRoomId == null) {
                    Text("Create or select a room first.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LargeActionButton(
                        text = "Publish Own Live Fix (${ui.positionPreset.label})",
                        onClick = {
                            scope.launch {
                                val res = locationRepository.publishOwnFix(
                                    roomId = activeRoomId,
                                    position = ui.positionPreset.latLng,
                                    headingDeg = 90f,
                                    accuracyM = ui.fixAccuracyM,
                                    isMock = ui.fixIsMock,
                                )
                                locationStatus = when (res) {
                                    is CommandResult.Ok -> "Published to RTDB at ts=${res.value.tsMs}"
                                    is CommandResult.Rejected -> "Rejected [${res.reason}]: ${res.message}"
                                }
                            }
                        },
                    )
                    if (locationStatus != null) {
                        Text(locationStatus!!, style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Live Markers (${markers.size}):", style = MaterialTheme.typography.titleSmall)
                    for (marker in markers) {
                        val lat = String.format(Locale.US, "%.5f", marker.position.lat)
                        val lng = String.format(Locale.US, "%.5f", marker.position.lng)
                        Text(
                            "${marker.displayName}: $lat, $lng | ${marker.statusLabel}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}