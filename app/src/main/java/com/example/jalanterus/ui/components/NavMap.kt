package com.example.jalanterus.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.jalanterus.BuildConfig
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.navigation.GoogleNavigator
import com.example.jalanterus.core.navigation.NavigatorState
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.libraries.navigation.NavigationView
import com.google.android.gms.maps.model.LatLng as GmsLatLng

/** Extra drawing on top of the navigation map, e.g. the canonical convoy route (NAV-02). */
data class MapOverlay(val line: List<LatLng>, val markers: List<Pair<String, LatLng>>)

/**
 * Navigation SDK map (no standalone Maps SDK, Stack §8). Asks for location at this task,
 * shows the SDK terms on first use, and explains every blocked state in text.
 */
@Composable
fun NavMap(navigator: GoogleNavigator, modifier: Modifier = Modifier, overlay: MapOverlay? = null) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = it[Manifest.permission.ACCESS_FINE_LOCATION] == true
    }
    val state by navigator.state.collectAsState()

    when {
        BuildConfig.MAPS_API_KEY.isBlank() -> MapMessage(modifier, "Map unavailable: MAPS_API_KEY is empty. Add your key to local.properties and rebuild.")
        !granted -> MapMessage(modifier, "Precise location is needed for the map and turn-by-turn guidance. You can still search and plan.") {
            LargeActionButton("Allow location", {
                launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            })
        }
        state is NavigatorState.Failed -> MapMessage(modifier, navigatorFailureText((state as NavigatorState.Failed).reason)) {
            LargeActionButton("Try again", { context.findActivity()?.let(navigator::attach) })
        }
        state != NavigatorState.Ready -> {
            LaunchedEffect(Unit) { context.findActivity()?.let(navigator::attach) }
            MapMessage(modifier, "Starting navigation… accept the Google navigation terms if asked.")
        }
        else -> NavigationViewHost(modifier, overlay)
    }
}

private fun navigatorFailureText(reason: String) = when (reason) {
    "NOT_AUTHORIZED" -> "Navigation not authorized ($reason). Check MAPS_API_KEY and that the Navigation SDK is enabled for it."
    "TERMS_NOT_ACCEPTED" -> "Navigation terms were not accepted ($reason). Guidance cannot start until they are accepted."
    "NETWORK_ERROR" -> "No network ($reason). Connect and try again."
    else -> "Navigation unavailable ($reason)."
}

@Composable
private fun MapMessage(modifier: Modifier, text: String, action: @Composable () -> Unit = {}) {
    Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text)
            action()
        }
    }
}

@SuppressLint("MissingPermission") // only composed after ACCESS_FINE_LOCATION is granted
@Composable
private fun NavigationViewHost(modifier: Modifier, overlay: MapOverlay?) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = remember { NavigationView(context).apply { onCreate(null) } }
    var map by remember { mutableStateOf<GoogleMap?>(null) }

    DisposableEffect(lifecycle, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        view.getMapAsync { it.isMyLocationEnabled = true; map = it }
        onDispose {
            lifecycle.removeObserver(observer)
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }

    LaunchedEffect(map, overlay) {
        val m = map ?: return@LaunchedEffect
        m.clear()
        if (overlay == null || overlay.line.isEmpty()) return@LaunchedEffect
        val pts = overlay.line.map { GmsLatLng(it.lat, it.lng) }
        m.addPolyline(PolylineOptions().addAll(pts).width(12f).color(0xFF1565C0.toInt()))
        overlay.markers.forEach { (title, p) -> m.addMarker(MarkerOptions().position(GmsLatLng(p.lat, p.lng)).title(title)) }
        val bounds = LatLngBounds.Builder().apply { pts.forEach(::include) }.build()
        try {
            m.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 120))
        } catch (_: IllegalStateException) { // map not laid out yet
            m.moveCamera(CameraUpdateFactory.newLatLngZoom(pts.first(), 8f))
        }
    }

    AndroidView({ view }, modifier)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
