package com.example.jalanterus.core.navigation

import com.example.jalanterus.core.model.LatLng
import kotlin.math.cos
import kotlin.math.sqrt

/** Decodes a Google encoded polyline (the format of SharedRoute.polyline, NAV-05). */
fun decodePolyline(encoded: String): List<LatLng> {
    val points = mutableListOf<LatLng>()
    var index = 0
    var lat = 0
    var lng = 0
    while (index < encoded.length) {
        for (axis in 0..1) {
            var shift = 0
            var result = 0
            var b: Int
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20)
            val delta = if (result and 1 != 0) (result shr 1).inv() else result shr 1
            if (axis == 0) lat += delta else lng += delta
        }
        points += LatLng(lat / 1e5, lng / 1e5)
    }
    return points
}

/** Approximate distance in metres. shortcut: equirectangular, fine for nearest-point picks; use haversine if exact distances matter. */
fun distanceM(a: LatLng, b: LatLng): Double {
    val x = Math.toRadians(b.lng - a.lng) * cos(Math.toRadians((a.lat + b.lat) / 2))
    val y = Math.toRadians(b.lat - a.lat)
    return sqrt(x * x + y * y) * 6_371_000
}
