package com.example.jalanterus.feature.room

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.location.FakeLocationSource
import com.example.jalanterus.data.location.LocationFreshness
import com.example.jalanterus.data.room.RoomFixtures
import com.example.jalanterus.ui.components.LargeActionButton
import kotlinx.coroutines.launch

/**
 * DRAFT DEMO PANEL ONLY (replaceable by ANIQ; final markers render on ANIQ's Navigation SDK map, S1).
 * Exercises LOC-01, LOC-02, and LOC-03 against FakeLocationSource and FakeClock.
 */
@Composable
fun LocationDemoPanel(
    roomId: String?,
    positionPreset: PositionPreset,
    fixAccuracyM: Float,
    fixIsMock: Boolean,
    locationSource: FakeLocationSource,
    clock: FakeClock,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var pauseM2 by remember { mutableStateOf(false) }
    var lastLocationMessage by remember { mutableStateOf<String?>(null) }

    val sharingState by locationSource.sharingState.collectAsState()
    val markersFlow = remember(roomId, locationSource) {
        if (roomId == null) null else locationSource.observeMemberMarkers(roomId)
    }
    val markers = if (markersFlow != null) {
        markersFlow.collectAsState(initial = emptyList()).value
    } else {
        emptyList()
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Live Locations (LOC-01 to LOC-03, draft)", style = MaterialTheme.typography.titleMedium)
            Text(
                "Sharing state: $sharingState | Target interval: ${LocationFreshness.DEFAULT_UPDATE_INTERVAL_MS / 1_000L} s (simulated; real interval needs device test DR-09)",
                style = MaterialTheme.typography.bodySmall,
            )

            if (roomId == null) {
                Text("Create or join an active room to test live location sharing.")
            } else {
                LargeActionButton(
                    text = "Publish Own Fix (${positionPreset.label}, mock=$fixIsMock)",
                    onClick = {
                        scope.launch {
                            val result = locationSource.publishOwnFix(
                                roomId = roomId,
                                position = positionPreset.latLng,
                                headingDeg = 90f,
                                accuracyM = fixAccuracyM,
                                isMock = fixIsMock,
                            )
                            lastLocationMessage = when (result) {
                                is CommandResult.Ok -> "Published fix at ${result.value.tsMs}"
                                is CommandResult.Rejected -> "Rejected [${result.reason}]: ${result.message.orEmpty()}"
                            }
                        }
                    },
                )

                LargeActionButton(
                    text = "Advance +4 s & Auto-Move Active Members",
                    secondary = true,
                    onClick = {
                        scope.launch {
                            clock.advanceBy(LocationFreshness.DEFAULT_UPDATE_INTERVAL_MS)
                            val paused = if (pauseM2) setOf(RoomFixtures.MEMBER_2_UID) else emptySet()
                            locationSource.autoMoveDemoMembers(roomId = roomId, pausedUids = paused)
                            lastLocationMessage = if (pauseM2) {
                                "Moved active members (+4 s); m2 paused so age grows"
                            } else {
                                "Moved active members (+4 s)"
                            }
                        }
                    },
                )

                LargeActionButton(
                    text = if (pauseM2) "Resume m2 Updates (currently paused)" else "Pause m2 Updates (test stale label)",
                    secondary = true,
                    onClick = { pauseM2 = !pauseM2 },
                )

                if (lastLocationMessage != null) {
                    Text("Location result: $lastLocationMessage", style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider()
                Text("Active Member Positions (${markers.size})", style = MaterialTheme.typography.titleSmall)

                if (markers.isEmpty()) {
                    Text("No live locations visible (either none published or current user cannot read room).")
                } else {
                    for (marker in markers) {
                        val latText = String.format("%.5f", marker.position.lat)
                        val lngText = String.format("%.5f", marker.position.lng)
                        val headingText = marker.headingDeg?.let { "${it.toInt()} deg" } ?: "n/a"
                        Text(
                            text = "${marker.displayName} (${marker.uid})\n" +
                                    "Pos: $latText, $lngText | Heading: $headingText | Age: ${marker.ageMs / 1_000L} s\n" +
                                    "Status: ${marker.statusLabel}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}