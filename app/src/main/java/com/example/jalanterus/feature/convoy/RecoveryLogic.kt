package com.example.jalanterus.feature.convoy

import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.navigation.decodePolyline
import com.example.jalanterus.core.navigation.distanceM

/** Pure waypoint rules for following the convoy route and for recovery (NAV-02, NAV-03). Never writes the route (NAV-04). */
object RecoveryLogic {

    fun convoyWaypoints(route: SharedRoute): List<LatLng> =
        route.stops.map { it.position } + route.destination.position

    /**
     * Return to Convoy Route (Proposed mechanism): the polyline point just ahead of the member's nearest point,
     * then the stops not yet passed, then the destination. Null when the route has no usable polyline.
     */
    fun returnToConvoyWaypoints(route: SharedRoute, me: LatLng): List<LatLng>? {
        val line = route.polyline?.let(::decodePolyline)?.takeIf { it.size >= 2 } ?: return null
        val rejoinIndex = (nearestIndex(line, me) + 1).coerceAtMost(line.lastIndex)
        val remainingStops = route.stops.filter { nearestIndex(line, it.position) >= rejoinIndex }
        return (listOf(line[rejoinIndex]) + remainingStops.map { it.position } + route.destination.position).distinct()
    }

    /** Use My Own Route: convoy destination only. TODO(U-23) decide whether remaining shared stops are included. */
    fun ownRouteWaypoints(route: SharedRoute): List<LatLng> = listOf(route.destination.position)

    private fun nearestIndex(line: List<LatLng>, p: LatLng): Int = line.indices.minBy { distanceM(line[it], p) }
}
