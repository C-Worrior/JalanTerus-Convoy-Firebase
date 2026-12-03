package com.example.jalanterus.feature.sos.demo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Demo controls for the stand-in room + fake backend: act-as switcher, sender movement,
 * leave/rejoin, clock, notification-denied and sender-disconnected toggles (guide §7).
 */
class StandInRoomControls(
    val room: StandInRoomContext,
    val clock: com.example.jalanterus.data.fake.FakeClock,
    val backend: com.example.jalanterus.data.sos.FakeSosBackend,
    private val vm: com.example.jalanterus.feature.sos.SosViewModel,
) {
    @Composable
    fun Controls() {
        var denied by remember { mutableStateOf(false) }
        var disconnected by remember { mutableStateOf(false) }

        Card {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Simulation controls")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("host", "sender", "m1", "m2").forEach { uid ->
                        OutlinedButton(onClick = { room.actAs(uid) }) { Text(uid) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { room.moveSender(3.1600, 101.7000) }) { Text("Move sender") }
                    OutlinedButton(onClick = { room.stopSenderUpdates() }) { Text("Stop sender updates") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { room.senderLeaves() }) { Text("Sender leaves") }
                    OutlinedButton(onClick = { room.senderRejoins() }) { Text("Sender rejoins (U-05 path)") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.advanceClock5s() }) { Text("+5 sec") }
                    OutlinedButton(onClick = { vm.advanceClock10Min() }) { Text("+10 min") }
                    OutlinedButton(onClick = { vm.advanceClock3h() }) { Text("+3 h") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { backend.failNext("NOT_ACTIVE_MEMBER") }) { Text("Fail next: NOT_ACTIVE_MEMBER") }
                    OutlinedButton(onClick = { backend.offline = true }) { Text("Set offline") }
                    OutlinedButton(onClick = { backend.offline = false; backend.latencyMs = 0; }) { Text("Go online") }
                    OutlinedButton(onClick = { backend.latencyMs = 2000 }) { Text("Latency 2s") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Notif denied")
                    Switch(checked = denied, onCheckedChange = {
                        denied = it; vm.setNotificationsDenied(it)
                    })
                    Text("Sender disconnected")
                    Switch(checked = disconnected, onCheckedChange = {
                        disconnected = it; vm.setSenderDisconnected(it)
                    })
                }
                OutlinedButton(onClick = { reset() }) { Text("Reset demo") }
            }
        }
    }

    private fun reset() {
        backend.reset()
        room.senderRejoins()
        room.actAs("sender")
        vm.setNotificationsDenied(false)
        vm.setSenderDisconnected(false)
        vm.focusIncident(null)
    }
}
