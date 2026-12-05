package com.example.jalanterus.data.firebase

import android.os.Build
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.functions.FirebaseFunctions

object FirebaseEmulators {
    const val FUNCTIONS_REGION = "asia-southeast1"
    const val ANDROID_EMULATOR_HOST = "10.0.2.2"
    const val USB_REVERSE_HOST = "127.0.0.1"

    @Volatile
    private var configured = false

    fun defaultHost(): String =
        if (isAndroidEmulator()) ANDROID_EMULATOR_HOST else USB_REVERSE_HOST

    fun connectIfNeeded(host: String = defaultHost()) {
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

    private fun isAndroidEmulator(): Boolean =
        Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.contains("emulator") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for x86") ||
            Build.PRODUCT.contains("sdk_gphone")
}