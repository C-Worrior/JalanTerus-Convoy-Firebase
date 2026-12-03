package com.example.jalanterus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.example.jalanterus.feature.voice.VoiceDemoScreen
import com.example.jalanterus.ui.theme.JalanTerusTheme

// DANISH draft demo entry (voice). ANIQ: replace with the final shell/navigation graph.
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JalanTerusTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    // Padding applied inside VoiceDemoScreen's own Scaffold.
                    VoiceDemoScreen()
                }
            }
        }
    }
}