package com.example.jalanterus.feature.sos.demo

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
import com.example.jalanterus.data.fake.FakeClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * DEMO-ONLY stand-in for AH SENG's RoomContext (replaced at combination time).
 * Fixed members: host, sender, m1, m2; controllable sender location; toggles for
 * "sender leaves" and "sender stops sharing / disconnects" (leaving never touches SOS, SOS-10).
 */
class StandInRoomContext(private val clock: FakeClock) : RoomContext {

    private val members = MutableStateFlow(
        listOf(
            RoomMember("host", "Host Aman", RoomRole.HOST, Participation.ACTIVE),
            RoomMember("sender", "Sara Sender", RoomRole.MEMBER, Participation.ACTIVE),
            RoomMember("m1", "Mia Member1", RoomRole.MEMBER, Participation.ACTIVE),
            RoomMember("m2", "Miq Member2", RoomRole.MEMBER, Participation.ACTIVE),
        )
    )

    /** Sender's latest fix; null models the sender leaving (ADR-07 deletes it) or not sharing. */
    private val senderFix = MutableStateFlow<LocationFix?>(
        LocationFix(LatLng(3.1400, 101.6900), headingDeg = 90f, accuracyM = 8f, tsMs = 0L)
    )

    private val _currentUid = MutableStateFlow<Uid?>("sender")

    private val route = MutableStateFlow(
        SharedRoute(
            routeId = "route-1", version = 1,
            destination = Place("place-1", "R&R Serdang", LatLng(3.0000, 101.7000)),
            stops = emptyList(), origin = null, polyline = null, etaSec = 1800, travelMode = TravelMode.DRIVE,
        )
    )

    override val currentUid: StateFlow<Uid?> = _currentUid.asStateFlow()

    override fun observeMembers(roomId: String): Flow<List<RoomMember>> = members.map { it }

    override fun observeLocations(roomId: String): Flow<Map<Uid, LocationFix>> =
        senderFix.map { fix -> if (fix == null) emptyMap() else mapOf("sender" to fix) }

    override fun observeRoute(roomId: String): Flow<SharedRoute?> = route.map { it }

    // --- demo controls ---
    fun actAs(uid: Uid) { _currentUid.value = uid }
    fun moveSender(lat: Double, lng: Double) {
        senderFix.value = LocationFix(LatLng(lat, lng), headingDeg = 90f, accuracyM = 8f, tsMs = clock.now())
    }

    fun stopSenderUpdates() { senderFix.value = null }

    /** Leaving is AH SENG's leaveRoom: touches participation and own location only — never incidents. */
    fun senderLeaves() {
        members.value = members.value.map {
            if (it.uid == "sender") it.copy(participation = Participation.LEFT) else it
        }
        senderFix.value = null
    }

    /** Rejoin without checks (ROOM-05), U-05 Proposed path. */
    fun senderRejoins() {
        members.value = members.value.map {
            if (it.uid == "sender") it.copy(participation = Participation.ACTIVE) else it
        }
        senderFix.value = LocationFix(LatLng(3.1500, 101.6950), headingDeg = 90f, accuracyM = 8f, tsMs = clock.now())
    }
}
