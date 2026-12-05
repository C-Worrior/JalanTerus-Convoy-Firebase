package com.example.jalanterus.data.firebase

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.location.LocationFreshness
import com.example.jalanterus.data.location.LocationRepository
import com.example.jalanterus.data.location.MemberMarkerState
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseException
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine

/**
 * Live Firebase Realtime Database implementation of [LocationRepository] (LOC-01..LOC-03).
 * Writes directly to `rooms/{roomId}/locations/{uid}` using RTDB server timestamps.
 */
class FirebaseLocationRepository(
    private val auth: FirebaseAuth = FirebaseEmulators.auth(),
    private val database: FirebaseDatabase = FirebaseEmulators.database(),
) : LocationRepository {

    override suspend fun publishOwnFix(
        roomId: String,
        position: LatLng,
        headingDeg: Float?,
        accuracyM: Float,
        isMock: Boolean,
    ): CommandResult<LocationFix> {
        val uid = auth.currentUser?.uid
            ?: return CommandResult.Rejected("AUTH_REQUIRED", "Sign in before sharing location.")

        if (isMock) {
            return CommandResult.Rejected("LOCATION_MOCK", "Mock locations are not allowed.")
        }
        if (position.lat !in -90.0..90.0 || position.lng !in -180.0..180.0 || accuracyM < 0f) {
            return CommandResult.Rejected("INVALID_INPUT", "Invalid location coordinates or accuracy.")
        }

        val payload = buildMap<String, Any> {
            put("lat", position.lat)
            put("lng", position.lng)
            put("accuracyM", accuracyM.toDouble())
            put("tsMs", ServerValue.TIMESTAMP)
            put("isMock", false)
            if (headingDeg != null) put("headingDeg", headingDeg.toDouble())
        }

        val ref = database.reference
            .child("rooms").child(roomId)
            .child("locations").child(uid)

        return try {
            ref.setValue(payload).awaitResult()
            val savedTs = ref.child("tsMs").get().awaitResult().getValue(Long::class.java)
                ?: System.currentTimeMillis()
            CommandResult.Ok(
                LocationFix(
                    position = position,
                    headingDeg = headingDeg,
                    accuracyM = accuracyM,
                    tsMs = savedTs,
                    isMock = false,
                )
            )
        } catch (e: DatabaseException) {
            CommandResult.Rejected("PERMISSION_DENIED", e.message ?: "Unable to publish location.")
        } catch (e: Exception) {
            CommandResult.Rejected("PROVIDER_UNAVAILABLE", e.message ?: "Location publish failed.")
        }
    }

    override fun observeMemberMarkers(roomId: String): Flow<List<MemberMarkerState>> {
        val roomRef = database.reference.child("rooms").child(roomId)
        val locationsFlow = observeSnapshot(roomRef.child("locations"))
        val participantsFlow = observeSnapshot(roomRef.child("participants"))
        val presenceFlow = observeSnapshot(roomRef.child("presence"))
        val serverOffsetFlow = observeServerTimeOffset()

        return combine(
            locationsFlow,
            participantsFlow,
            presenceFlow,
            serverOffsetFlow,
        ) { locSnap, partSnap, presSnap, offsetMs ->
            if (locSnap == null || partSnap == null) return@combine emptyList()
            val estimatedServerNowMs = System.currentTimeMillis() + offsetMs

            val markers = mutableListOf<MemberMarkerState>()
            for (locChild in locSnap.children) {
                val uid: Uid = locChild.key ?: continue
                val participant = partSnap.child(uid)
                if (participant.child("participation").getValue(String::class.java) != "ACTIVE") {
                    continue
                }

                val lat = locChild.child("lat").getValue(Double::class.java) ?: continue
                val lng = locChild.child("lng").getValue(Double::class.java) ?: continue
                val accuracyM = locChild.child("accuracyM").getValue(Double::class.java)?.toFloat() ?: continue
                val tsMs = locChild.child("tsMs").getValue(Long::class.java) ?: continue
                val headingDeg = locChild.child("headingDeg").getValue(Double::class.java)?.toFloat()
                val displayName = participant.child("displayName").getValue(String::class.java) ?: uid
                val isConnected = presSnap?.child(uid)?.child("state")
                    ?.getValue(String::class.java) == "CONNECTED"

                val ageMs = LocationFreshness.ageMs(tsMs, estimatedServerNowMs)
                val isStale = LocationFreshness.isStale(tsMs, estimatedServerNowMs)
                val statusLabel = LocationFreshness.formatStatusLabel(ageMs, isStale, isConnected)

                markers += MemberMarkerState(
                    uid = uid,
                    displayName = displayName,
                    position = LatLng(lat, lng),
                    headingDeg = headingDeg,
                    accuracyM = accuracyM,
                    ageMs = ageMs,
                    isConnected = isConnected,
                    isStale = isStale,
                    statusLabel = statusLabel,
                )
            }
            markers
        }
    }

    private fun observeSnapshot(ref: DatabaseReference): Flow<DataSnapshot?> =
        callbackFlow {
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    trySend(snapshot)
                }

                override fun onCancelled(error: DatabaseError) {
                    trySend(null)
                }
            }
            ref.addValueEventListener(listener)
            awaitClose { ref.removeEventListener(listener) }
        }

    private fun observeServerTimeOffset(): Flow<Long> = callbackFlow {
        val ref = database.getReference(".info/serverTimeOffset")
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot.getValue(Long::class.java) ?: 0L)
            }

            override fun onCancelled(error: DatabaseError) {
                trySend(0L)
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }
}