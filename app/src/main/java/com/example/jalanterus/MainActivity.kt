package com.example.jalanterus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.location.FakeLocationSource
import com.example.jalanterus.data.room.FakeRoomBackend
import com.example.jalanterus.data.sos.FakeSosBackend
import com.example.jalanterus.data.vote.FakeVoteBackend
import com.example.jalanterus.feature.access.AccessDemoScreen
import com.example.jalanterus.feature.convoy.ConvoyMapScreen
import com.example.jalanterus.feature.convoy.ConvoyMapViewModel
import com.example.jalanterus.feature.demo.DemoLauncherScreen
import com.example.jalanterus.feature.demo.DemoRoomContext
import com.example.jalanterus.feature.room.RoomDemoScreen
import com.example.jalanterus.feature.room.RoomViewModel
import com.example.jalanterus.feature.solo.SoloNavScreen
import com.example.jalanterus.feature.solo.SoloNavViewModel
import com.example.jalanterus.feature.sos.SosDemoScreen
import com.example.jalanterus.feature.sos.SosViewModel
import com.example.jalanterus.feature.sos.demo.RecordingNavigator
import com.example.jalanterus.feature.sos.demo.StandInRoomContext
import com.example.jalanterus.feature.sos.demo.StandInRoomControls
import com.example.jalanterus.feature.voice.VoiceDemoScreen
import com.example.jalanterus.feature.voting.VotingDemoScreen
import com.example.jalanterus.feature.voting.VotingViewModel
import com.example.jalanterus.ui.theme.JalanTerusTheme

import com.example.jalanterus.data.firebase.FirebaseLocationRepository
import com.example.jalanterus.data.firebase.FirebaseRoomRepository
import com.example.jalanterus.feature.room.FirebaseRoomDemoScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as JalanTerusApp
        setContent {
            JalanTerusTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    val nav = rememberNavController()
                    NavHost(nav, startDestination = "demo", modifier = Modifier.padding(innerPadding)) {
                        composable("demo") { DemoLauncherScreen(open = { nav.navigate(it) }) }
                        composable("solo") {
                            SoloNavScreen(viewModel { SoloNavViewModel(app.navigator, app.placeSearch) }, app.navigator)
                        }
                        composable("convoy") {
                            val vm = viewModel { ConvoyMapViewModel(app.demoRoom, app.navigator, app.navigator.myLocation, DemoRoomContext.ROOM_ID) }
                            ConvoyMapScreen(vm, app.navigator, app.demoRoom)
                        }
                        composable("voice") { VoiceDemoScreen() } // DANISH draft demo
                        composable("sos") { // KHAI draft demo (guide 5.4: one route line)
                            val clock = remember { FakeClock() }
                            val room = remember { StandInRoomContext(clock) }
                            val backend = remember { FakeSosBackend(room, clock) }
                            val vm = viewModel { SosViewModel(backend, room, RecordingNavigator(), clock, backend) }
                            SosDemoScreen(vm, StandInRoomControls(room, clock, backend, vm))
                        }
                        composable("access") { AccessDemoScreen() }
                        composable("rooms") { // AH SENG draft demo (guide 5.4: one route line)
                            val clock = remember { FakeClock(startMs = 1_700_000_000_000L) }
                            val roomBackend = remember { FakeRoomBackend(clock) }
                            val locationSource = remember { FakeLocationSource(roomBackend, clock) }
                            val vm = viewModel { RoomViewModel(roomBackend, roomBackend) }
                            RoomDemoScreen(vm, roomBackend, locationSource, clock)
                        }
			composable("rooms-firebase") { //Firebase Room - Ah Seng
				val roomRepo = remember { FirebaseRoomRepository() }
    				val locationRepo = remember { FirebaseLocationRepository() }
    				val vm = viewModel { RoomViewModel(roomRepo, roomRepo) }
    				FirebaseRoomDemoScreen(vm, locationRepo)
			}

                        composable("voting") { // AH SENG draft demo (guide 5.4: one route line)
                            val clock = remember { FakeClock(startMs = 1_700_000_000_000L) }
                            val roomBackend = remember { FakeRoomBackend(clock) }
                            val voteBackend = remember { FakeVoteBackend(roomBackend, clock) }
                            val vm = viewModel { VotingViewModel(voteBackend, roomBackend, clock.nowMs) }
                            VotingDemoScreen(vm, roomBackend, voteBackend, clock)
                        }
                    }
                }
            }
        }
    }
}
