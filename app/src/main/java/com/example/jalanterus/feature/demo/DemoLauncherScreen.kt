package com.example.jalanterus.feature.demo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.jalanterus.ui.components.LargeActionButton

/** Debug list of feature demos. Each member adds one line for their feature. */
@Composable
fun DemoLauncherScreen(open: (route: String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("JalanTerus demos", style = MaterialTheme.typography.headlineSmall)
        LargeActionButton("Navigation: Solo (NAV-01)", { open("solo") })
        LargeActionButton("Navigation: Convoy map and recovery (NAV-02 to NAV-05)", { open("convoy") })
        LargeActionButton("Voice: Walkie-Talkie (VOICE-01 to VOICE-05, draft)", { open("voice") })
        LargeActionButton("SOS: Emergency SOS (SOS-01 to SOS-10, draft)", { open("sos") })
        LargeActionButton("Voice, Buttons & Text (UX-01 to UX-04)", { open("access") })
        LargeActionButton("Rooms & Live Locations (ROOM-01 to 12, LOC-01 to 03, draft)", { open("rooms") })
        LargeActionButton("Voting & Shared Routes (VOTE-01 to 13, draft)", { open("voting") })

	LargeActionButton("Rooms: Live Firebase Emulator", { open("rooms-firebase") })
    }
}
