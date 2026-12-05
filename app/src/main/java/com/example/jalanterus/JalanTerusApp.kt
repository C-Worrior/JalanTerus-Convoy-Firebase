package com.example.jalanterus

import android.app.Application
import com.example.jalanterus.core.navigation.GoogleNavigator
import com.example.jalanterus.data.place.GooglePlaceSearch
import com.example.jalanterus.feature.demo.DemoRoomContext
import com.google.android.libraries.places.api.Places
import com.example.jalanterus.data.firebase.FirebaseEmulators

/** App-wide singletons (no DI framework, Stack §4). Firebase init is added here later. */
class JalanTerusApp : Application() {
    val navigator by lazy { GoogleNavigator(this) }
    val placeSearch by lazy { GooglePlaceSearch(this) }

    // Stand-in for AH SENG's RoomContext until the room branch is merged (guide §6.4).
    val demoRoom by lazy { DemoRoomContext() }

    override fun onCreate() {
        super.onCreate()
	if (BuildConfig.DEBUG) {
            FirebaseEmulators.connectIfNeeded()
        }
        if (BuildConfig.MAPS_API_KEY.isNotBlank()) {
            Places.initializeWithNewPlacesApiEnabled(this, BuildConfig.MAPS_API_KEY)
        }
    }
}
