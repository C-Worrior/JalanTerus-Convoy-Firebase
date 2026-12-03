package com.example.jalanterus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.jalanterus.feature.access.AccessDemoScreen
import com.example.jalanterus.feature.convoy.ConvoyMapScreen
import com.example.jalanterus.feature.convoy.ConvoyMapViewModel
import com.example.jalanterus.feature.demo.DemoLauncherScreen
import com.example.jalanterus.feature.demo.DemoRoomContext
import com.example.jalanterus.feature.solo.SoloNavScreen
import com.example.jalanterus.feature.solo.SoloNavViewModel
import com.example.jalanterus.feature.voice.VoiceDemoScreen
import com.example.jalanterus.ui.theme.JalanTerusTheme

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
                            val vm = viewModel {
                                ConvoyMapViewModel(app.demoRoom, app.navigator, app.navigator.myLocation, DemoRoomContext.ROOM_ID)
                            }
                            ConvoyMapScreen(vm, app.navigator, app.demoRoom)
                        }
                        composable("voice") { VoiceDemoScreen() } // DANISH draft demo
                        composable("access") { AccessDemoScreen() }
                    }
                }
            }
        }
    }
}
