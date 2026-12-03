package com.example.jalanterus.feature.demo

import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.Place
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * DEMO stand-in for AH SENG's RoomContext (guide §6.4), so the convoy map works without Firebase.
 * shortcut: fixed KL -> Ipoh / Cameron Highlands routes with coarse polylines; replace with AH SENG's RoomContext at merge.
 */
class DemoRoomContext : RoomContext {
    private val route = MutableStateFlow<SharedRoute?>(ROUTE_V1)

    override val currentUid: StateFlow<Uid?> = MutableStateFlow("me").asStateFlow()

    override fun observeMembers(roomId: String): Flow<List<RoomMember>> = flowOf(
        listOf(
            RoomMember("host", "Host (Aiman)", RoomRole.HOST, Participation.ACTIVE),
            RoomMember("me", "Me", RoomRole.MEMBER, Participation.ACTIVE),
            RoomMember("m2", "Mei Ling", RoomRole.MEMBER, Participation.ACTIVE),
        )
    )

    override fun observeLocations(roomId: String): Flow<Map<Uid, LocationFix>> = flowOf(emptyMap())

    override fun observeRoute(roomId: String): Flow<SharedRoute?> = route

    /** Simulates the backend applying an approved vote: route v1 -> v2 (new destination). */
    fun publishApprovedUpdate() {
        route.value = ROUTE_V2.copy(version = (route.value?.version ?: 0) + 1)
    }

    fun reset() {
        route.value = ROUTE_V1
    }

    companion object {
        const val ROOM_ID = "demo-room"
        private val TAPAH = Place("demo-tapah-rnr", "Tapah R&R", LatLng(4.1980, 101.2310))

        val ROUTE_V1 = SharedRoute(
            routeId = "demo-route",
            version = 1,
            destination = Place("demo-ipoh-old-town", "Ipoh Old Town", LatLng(4.5960, 101.0780)),
            stops = listOf(TAPAH),
            origin = LatLng(3.1717, 101.6720),
            polyline = "cnjR_ypkRgg\\rrQ{~eAzmJ_jZngUgzgAfx`@_ct@f|JorW~}P",
            etaSec = 7_800,
            travelMode = TravelMode.DRIVE,
        )
        val ROUTE_V2 = ROUTE_V1.copy(
            version = 2,
            destination = Place("demo-tanah-rata", "Cameron Highlands (Tanah Rata)", LatLng(4.4700, 101.3780)),
            polyline = "cnjR_ypkRgg\\rrQ{~eAzmJ_jZngUgzgAfx`@?ozD_ei@oyV_}If^",
            etaSec = 9_600,
        )

        /** A point east of the convoy route near Tanjung Malim, used to simulate a separated member. */
        val OFF_ROUTE_POINT = LatLng(3.7000, 101.6000)
    }
}
