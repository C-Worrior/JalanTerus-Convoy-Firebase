// core/model/SharedContracts.kt
// PROPOSED shared contract from the JalanTerus member guides (3 Dec 2026).
// Keep this file byte-identical on every branch. Change it only after the team agrees,
// then update all four member guides. Replace <app.package> with the shell's real package.
package com.example.jalanterus.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

typealias Uid = String

data class LatLng(val lat: Double, val lng: Double)

/** Device fix. tsMs is RTDB server time in production (ADR-03); a fake clock locally. */
data class LocationFix(
    val position: LatLng,
    val headingDeg: Float?,
    val accuracyM: Float,
    val tsMs: Long,
    val isMock: Boolean = false,
)

enum class RoomRole { HOST, MEMBER }
enum class Participation { ACTIVE, LEFT }
data class RoomMember(val uid: Uid, val displayName: String, val role: RoomRole, val participation: Participation)

data class Place(val placeId: String, val name: String, val position: LatLng)
enum class TravelMode { DRIVE, TWO_WHEELER }

/** Canonical convoy route (NAV-05). Written only by the trusted backend in production. */
data class SharedRoute(
    val routeId: String,
    val version: Int,
    val destination: Place,
    val stops: List<Place>,
    val origin: LatLng?,
    val polyline: String?,
    val etaSec: Int?,
    val travelMode: TravelMode,
)

/** Command outcome. `reason` uses the stable codes in system design/04 §1, e.g. "ROUND_BUSY". */
sealed interface CommandResult<out T> {
    data class Ok<out T>(val value: T) : CommandResult<T>
    data class Rejected(val reason: String, val message: String? = null) : CommandResult<Nothing>
}

enum class VoteChoice { ACCEPT, REJECT }
enum class ProposalSource { MEMBER, AI }
enum class ChangeType { SET_DESTINATION, ADD_STOP, REMOVE_STOP } // Proposed, U-12
enum class RoundStatus { OPEN, APPROVED, REJECTED, AWAITING_HOST, KEPT }
enum class ApplyStatus { APPLYING, APPLIED, APPLY_FAILED }

data class RoundSummary(
    val roundId: String,
    val source: ProposalSource,
    val changeType: ChangeType,
    val place: Place,
    val status: RoundStatus,
    val expiresAtMs: Long,
    val acceptCount: Int,
    val rejectCount: Int,
    val iAmEligible: Boolean,
    val myVote: VoteChoice?,
    val applyStatus: ApplyStatus?,
)

/** Provided by AH SENG (rooms, live locations, shared route). Read-only view for other features. */
interface RoomContext {
    val currentUid: StateFlow<Uid?>
    fun observeMembers(roomId: String): Flow<List<RoomMember>>
    fun observeLocations(roomId: String): Flow<Map<Uid, LocationFix>>
    fun observeRoute(roomId: String): Flow<SharedRoute?>
}

/** Provided by AH SENG (voting). Used by ANIQ's AI assistant; AI rounds record no automatic vote (AI-07). */
interface VotingGateway {
    fun observeActiveRound(roomId: String): Flow<RoundSummary?>
    suspend fun submitAiRecommendation(
        roomId: String, aiSessionId: String, recommendationId: String, place: Place,
    ): CommandResult<String> // roundId; "ROUND_BUSY" leaves the recommendation pending (AI-05)
    suspend fun castVote(roomId: String, roundId: String, choice: VoteChoice): CommandResult<Unit>
}

enum class PersonalNavPurpose { SOLO, RETURN_TO_CONVOY, OWN_ROUTE, TO_SOS_SENDER }

/** Provided by ANIQ (navigation). Device-local guidance only; never writes the convoy route (NAV-04). */
interface PersonalNavigator {
    val activePurpose: StateFlow<PersonalNavPurpose?>
    suspend fun start(purpose: PersonalNavPurpose, waypoints: List<LatLng>, travelMode: TravelMode): CommandResult<Unit>
    fun stop()
}
