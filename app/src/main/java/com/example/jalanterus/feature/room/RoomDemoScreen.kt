package com.example.jalanterus.feature.room

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.location.FakeLocationSource
import com.example.jalanterus.data.room.EntryMode
import com.example.jalanterus.data.room.FakeRoomBackend
import com.example.jalanterus.data.room.PresenceState
import com.example.jalanterus.data.room.RoomFixtures
import com.example.jalanterus.data.room.RoomReadState
import com.example.jalanterus.ui.components.LargeActionButton

/**
 * DRAFT DEMO SCREEN ONLY (replaceable by ANIQ).
 * Exercises ROOM-01..ROOM-12 and LOC-01..LOC-03 against local fakes.
 * All business rules live in RoomRules, FakeRoomBackend, and FakeLocationSource — never here.
 */
@Composable
fun RoomDemoScreen(
    viewModel: RoomViewModel,
    roomBackend: FakeRoomBackend,
    locationSource: FakeLocationSource,
    clock: FakeClock,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val isOffline by roomBackend.offline.collectAsState()
    val nowMs by clock.nowMs.collectAsState()

    var roomNameInput by remember { mutableStateOf("KL to Ipoh Convoy") }
    var createEntryMode by remember { mutableStateOf(EntryMode.APPROVAL_REQUIRED) }
    var codeInput by remember { mutableStateOf("") }
    var inviteTokenInput by remember { mutableStateOf("") }
    var sweepMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Convoy Rooms & Live Locations (Draft)", style = MaterialTheme.typography.headlineSmall)
        Text(
            "LOCAL SIMULATION: not real Firebase (ROOM-01..12, LOC-01..03)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.error,
        )

        // --- 1. Simulation Controls ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Simulation Controls", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Acting as: ${state.currentUid ?: "Signed out"} | Offline: $isOffline | FakeClock: ${nowMs / 1_000L} s",
                    style = MaterialTheme.typography.bodySmall,
                )

                // Acting-as identity switcher (ROOM-11)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val identities: List<Pair<String, Uid?>> = listOf(
                        "Signed out" to null,
                        "host" to RoomFixtures.HOST_UID,
                        "m1" to RoomFixtures.MEMBER_1_UID,
                        "m2" to RoomFixtures.MEMBER_2_UID,
                        "newcomer" to RoomFixtures.NEWCOMER_UID,
                    )
                    for ((label, uid) in identities) {
                        val selected = state.currentUid == uid
                        if (selected) {
                            Button(onClick = { roomBackend.actAs(uid) }) { Text(label) }
                        } else {
                            OutlinedButton(onClick = { roomBackend.actAs(uid) }) { Text(label) }
                        }
                    }
                }

                // Connectivity & Host Offline toggles (ROOM-06, ROOM-09)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = { roomBackend.setOffline(!isOffline) }) {
                        Text(if (isOffline) "Go Online (Reconnect)" else "Go Offline")
                    }
                    val roomId = state.selectedRoomId
                    if (roomId != null) {
                        OutlinedButton(
                            onClick = {
                                val next = if (state.hostOnline) PresenceState.DISCONNECTED else PresenceState.CONNECTED
                                roomBackend.setMemberPresenceForDemo(roomId, RoomFixtures.HOST_UID, next)
                            },
                        ) {
                            Text(if (state.hostOnline) "Set Host Offline" else "Set Host Online")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            roomBackend.reset()
                            locationSource.reset()
                            viewModel.selectRoom(null)
                            codeInput = ""
                            inviteTokenInput = ""
                            sweepMessage = "Simulation reset."
                        },
                    ) {
                        Text("Reset Demo")
                    }
                }

                // FakeClock controls & 24 h inactivity sweep (ROOM-08, ROOM-10)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = { clock.advanceBy(10_000L) }) { Text("+10 s") }
                    OutlinedButton(onClick = { clock.advanceBy(31_000L) }) { Text("+31 s") }
                    OutlinedButton(onClick = { clock.advanceBy(60L * 60L * 1_000L) }) { Text("+1 h") }
                    OutlinedButton(onClick = { clock.advanceBy(24L * 60L * 60L * 1_000L) }) { Text("+24 h") }
                    OutlinedButton(
                        onClick = {
                            val expired = roomBackend.sweepExpiredRooms()
                            sweepMessage = if (expired.isEmpty()) {
                                "Sweep ran: 0 rooms expired."
                            } else {
                                "Sweep expired & deleted: ${expired.joinToString()}"
                            }
                        },
                    ) {
                        Text("Run 24 h Sweep")
                    }
                }
                if (sweepMessage != null) {
                    Text(sweepMessage!!, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // --- 2. Outcome & Pending Command Status ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Command Status", style = MaterialTheme.typography.titleMedium)
                if (state.isPendingCommand) {
                    Text("Pending: ${state.pendingCommandLabel ?: "Working…"}")
                }
                Text("Last outcome: ${state.lastOutcomeMessage ?: "None yet"}")
                Text("Last rejection code: ${state.lastRejectionReason ?: "None"}")
                Text("Join status: ${state.joinStatus ?: "None"}")
            }
        }

        // --- 3. Entrant Fix Controls (ROOM-02 & ROOM-10 boundaries) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Current Device Fix (ROOM-02 / ROOM-10)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Position: ${state.positionPreset.label} | Age: ${state.fixAgeSec} s | Accuracy: ${state.fixAccuracyM} m | Mock: ${state.fixIsMock}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (preset in PositionPreset.entries) {
                        if (preset == state.positionPreset) {
                            Button(onClick = { viewModel.setPositionPreset(preset) }) { Text(preset.label) }
                        } else {
                            OutlinedButton(onClick = { viewModel.setPositionPreset(preset) }) { Text(preset.label) }
                        }
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = { viewModel.setFixAgeSec(2) }) { Text("Age 2 s") }
                    OutlinedButton(onClick = { viewModel.setFixAgeSec(30) }) { Text("Age 30 s") }
                    OutlinedButton(onClick = { viewModel.setFixAgeSec(31) }) { Text("Age 31 s") }
                    OutlinedButton(onClick = { viewModel.setFixAccuracyM(10f) }) { Text("Acc 10 m") }
                    OutlinedButton(onClick = { viewModel.setFixAccuracyM(50f) }) { Text("Acc 50 m") }
                    OutlinedButton(onClick = { viewModel.setFixAccuracyM(51f) }) { Text("Acc 51 m") }
                    OutlinedButton(onClick = { viewModel.setFixIsMock(!state.fixIsMock) }) {
                        Text(if (state.fixIsMock) "Mock: ON" else "Mock: OFF")
                    }
                }
            }
        }

        // --- 4. Create Room (ROOM-01, ROOM-04) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create Room (ROOM-01)", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = roomNameInput,
                    onValueChange = { roomNameInput = it },
                    label = { Text("Room name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (mode in EntryMode.entries) {
                        if (mode == createEntryMode) {
                            Button(onClick = { createEntryMode = mode }) { Text(mode.name) }
                        } else {
                            OutlinedButton(onClick = { createEntryMode = mode }) { Text(mode.name) }
                        }
                    }
                }
                LargeActionButton(
                    text = "Create Room",
                    onClick = { viewModel.createRoom(roomNameInput, createEntryMode) },
                )
            }
        }

        // --- 5. Discover & Join Room (ROOM-01, ROOM-02, ROOM-07) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Discover or Join Room (ROOM-01 / ROOM-02 / ROOM-07)", style = MaterialTheme.typography.titleMedium)
                LargeActionButton(
                    text = "Find Nearby Rooms (<= 200 m)",
                    secondary = true,
                    onClick = { viewModel.discoverNearbyRooms() },
                )
                for (nearby in state.nearbyRooms) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("${nearby.name} (${nearby.code}) — Host: ${nearby.hostDisplayName}")
                        OutlinedButton(onClick = { viewModel.joinByDiscovery(nearby.roomId) }) {
                            Text("Join")
                        }
                    }
                }

                HorizontalDivider()
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Room code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LargeActionButton(
                    text = "Join by Code",
                    onClick = { viewModel.joinByCode(codeInput) },
                )

                OutlinedTextField(
                    value = inviteTokenInput,
                    onValueChange = { inviteTokenInput = it },
                    label = { Text("Invite token (App Link /r/{token})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LargeActionButton(
                    text = "Join by Invite Link Token",
                    onClick = { viewModel.joinByInviteToken(inviteTokenInput) },
                )
            }
        }

        // --- 6. Active Room State, Host Controls, Leave/Rejoin (ROOM-03..06, 08, 09, 12) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Selected Room State", style = MaterialTheme.typography.titleMedium)
                Text("Selected roomId: ${state.selectedRoomId ?: "None"}")
                Text("Read state: ${state.roomReadState ?: "None"}")
                Text("Participation: ${state.participation ?: "None"}")

                val activeRoom = state.room
                if (activeRoom != null) {
                    Text("Name: ${activeRoom.name} | Status: ${activeRoom.status}")
                    Text("Code: ${activeRoom.code} | Invite token: ${activeRoom.inviteToken ?: "Disabled"}")
                    Text("Entry mode: ${activeRoom.entryMode}")
                    Text("Host: ${activeRoom.hostDisplayName} (${if (state.hostOnline) "Host online" else "Host offline"})")

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(onClick = { codeInput = activeRoom.code }) { Text("Copy Code to Join Box") }
                        if (activeRoom.inviteToken != null) {
                            OutlinedButton(onClick = { inviteTokenInput = activeRoom.inviteToken }) {
                                Text("Copy Token to Join Box")
                            }
                        }
                    }

                    HorizontalDivider()
                    Text("Members (${state.members.size})", style = MaterialTheme.typography.titleSmall)
                    for (member in state.members) {
                        Text("- ${member.displayName} [${member.uid}] (${member.role}, ${member.participation})")
                    }

                    HorizontalDivider()
                    Text("Host Controls (UX-04 single tap)", style = MaterialTheme.typography.titleSmall)
                    Text("Pending join requests: ${state.pendingRequests.size}")
                    for (req in state.pendingRequests) {
                        LargeActionButton(
                            text = "Approve ${req.displayName} (${req.via}, ${req.distanceM.toInt()} m)",
                            onClick = { viewModel.approveJoin(req.uid) },
                        )
                    }
                    if (state.pendingRequests.isNotEmpty()) {
                        LargeActionButton(
                            text = "Accept All (${state.pendingRequests.size})",
                            onClick = { viewModel.acceptAll() },
                        )
                    }

                    Text("Entry Settings (ROOM-04)", style = MaterialTheme.typography.labelLarge)
                    for (mode in EntryMode.entries) {
                        LargeActionButton(
                            text = "Set Entry Mode: ${mode.name}",
                            secondary = mode != activeRoom.entryMode,
                            onClick = { viewModel.updateEntryMode(mode) },
                        )
                    }

                    LargeActionButton(
                        text = "End Room & Delete All Data (Host)",
                        secondary = true,
                        onClick = { viewModel.endRoom() },
                    )
                }

                if (state.selectedRoomId != null) {
                    HorizontalDivider()
                    LargeActionButton(
                        text = "Leave Room (ROOM-12)",
                        secondary = true,
                        onClick = { viewModel.leaveRoom() },
                    )
                    LargeActionButton(
                        text = "Rejoin Room (ROOM-05, no checks)",
                        onClick = { viewModel.rejoinRoom() },
                    )
                }

                if (state.roomReadState == RoomReadState.DeniedLeft) {
                    Text(
                        "You left this room. Live data reads are denied until you tap Rejoin.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        // --- 7. Verified Rooms Restore List (ROOM-05 / ROOM-06) ---
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("My Verified Rooms (Restore List)", style = MaterialTheme.typography.titleMedium)
                if (state.userRooms.isEmpty()) {
                    Text("No verified rooms for current user.")
                } else {
                    for (entry in state.userRooms) {
                        LargeActionButton(
                            text = "${entry.name} (${entry.participation}) — Open / Rejoin",
                            secondary = true,
                            onClick = { viewModel.rejoinRoom(entry.roomId) },
                        )
                    }
                }
            }
        }

        // --- 8. Live Locations Panel (LOC-01..LOC-03) ---
        LocationDemoPanel(
            roomId = state.selectedRoomId,
            positionPreset = state.positionPreset,
            fixAccuracyM = state.fixAccuracyM,
            fixIsMock = state.fixIsMock,
            locationSource = locationSource,
            clock = clock,
        )
    }
}