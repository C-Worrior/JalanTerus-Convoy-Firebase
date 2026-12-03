package com.example.jalanterus.feature.convoy

import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.navigation.decodePolyline
import com.example.jalanterus.feature.demo.DemoRoomContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryLogicTest {
    private val route = DemoRoomContext.ROUTE_V1
    private val line = decodePolyline(route.polyline!!)
    private val tapah = route.stops.single().position

    @Test fun returnRejoinsAheadAndKeepsStopNotYetPassed() {
        // Off-route near Tanjung Malim (nearest vertex index 2), before Tapah.
        val wps = RecoveryLogic.returnToConvoyWaypoints(route, DemoRoomContext.OFF_ROUTE_POINT)!!
        assertEquals(listOf(line[3], tapah, route.destination.position), wps)
    }

    @Test fun returnDropsStopAlreadyPassed() {
        val pastTapah = LatLng(4.48, 101.15) // near Gopeng, north of Tapah
        val wps = RecoveryLogic.returnToConvoyWaypoints(route, pastTapah)!!
        assertEquals(listOf(route.destination.position), wps) // rejoin point is the last vertex = destination
    }

    @Test fun returnNeedsAPolyline() {
        assertNull(RecoveryLogic.returnToConvoyWaypoints(route.copy(polyline = null), tapah))
    }

    @Test fun ownRouteGoesToDestinationOnly() {
        assertEquals(listOf(route.destination.position), RecoveryLogic.ownRouteWaypoints(route))
    }

    @Test fun convoyWaypointsAreStopsInOrderThenDestination() {
        assertEquals(listOf(tapah, route.destination.position), RecoveryLogic.convoyWaypoints(route))
    }

    @Test fun demoRouteFixtureHasEveryNav05Field() {
        for (r in listOf(DemoRoomContext.ROUTE_V1, DemoRoomContext.ROUTE_V2)) {
            assertNotNull(r.origin); assertNotNull(r.polyline); assertNotNull(r.etaSec)
            assert(r.routeId.isNotBlank() && r.version > 0)
        }
    }
}
