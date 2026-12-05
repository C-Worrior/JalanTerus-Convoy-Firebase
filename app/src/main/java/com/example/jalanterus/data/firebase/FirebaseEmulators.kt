package com.example.jalanterus.data.firebase

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.functions.FirebaseFunctions

/**
 * Connects Firebase SDKs to the local Emulator Suite (Auth 9099, RTDB 9000, Functions 5001).
 * - Android Studio Emulator: use host "10.0.2.2"
 * - Physical phone over USB: run `adb reverse` for ports 9099, 9000, 5001 and use "127.0.0.1"
 */
object FirebaseEmulators {
    const val FUNCTIONS_REGION = "asia-southeast1"
    const val ANDROID_EMULATOR_HOST = "10.0.2.2"
    const val USB_REVERSE_HOST = "127.0.0.1"

    @Volatile
    private var configured = false

    fun connectIfNeeded(host: String = ANDROID_EMULATOR_HOST) {
        if (configured) return
        synchronized(this) {
            if (configured) return
            FirebaseAuth.getInstance().useEmulator(host, 9099)
            FirebaseDatabase.getInstance().useEmulator(host, 9000)
            FirebaseFunctions.getInstance(FUNCTIONS_REGION).useEmulator(host, 5001)
            configured = true
        }
    }

    fun auth(): FirebaseAuth = FirebaseAuth.getInstance()
    fun database(): FirebaseDatabase = FirebaseDatabase.getInstance()
    fun functions(): FirebaseFunctions = FirebaseFunctions.getInstance(FUNCTIONS_REGION)
}