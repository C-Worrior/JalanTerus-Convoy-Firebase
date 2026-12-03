package com.example.jalanterus.data.sos

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.Participation
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.fake.FakeClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * DEMO/TEST ONLY. In-memory simulation of the trusted `sos` backend (04 §9 + Proposed
 * SOS-01 revision): category-free create-once by client incident ID, sender-only detail
 * updates on Active incidents (U-08), responses keyed by uid, end authority via [SosRules],
 * and a counter of SIMULATED notification attempts (one per other active member per incident,
 * only when the incident is newly created — SOS-07/08). Details never add attempts.
 * Identity and membership come from [roomContext]; in production this is Firebase Auth + RTDB.
 */
class FakeSosBackend(
    private val roomContext: RoomContext,
    private val clock: FakeClock,
) : SosRepository {

    private data class Attempt(val incidentId: String, val recipientUid: Uid)

    private data class State(
        val incidents: Map<String, SosIncident> = emptyMap(),
        val responses: Map<String, List<SosResponse>> = emptyMap(),
        val attempts: List<Attempt> = emptyList(),
    )

    private val _state = MutableStateFlow(State())

    /** SIMULATED notification attempts so far (telemetry counts attempts only, 06 §11). */
    val notificationAttemptCount: Int get() = _state.value.attempts.size
    fun attemptsFor(incidentId: String): List<Uid> = _state.value.attempts.filter { it.incidentId == incidentId }.map { it.recipientUid }

    /** Simulation controls (demo only). */
    var latencyMs: Long = 0L
    var offline: Boolean = false
    private var failNextReason: String? = null
    private var generation = 0

    fun failNext(reason: String) { failNextReason = reason }
    fun reset() { generation++; _state.value = State(); failNextReason = null; offline = false; latencyMs = 0 }

    private val mutex = Mutex()

    private fun caller(): Uid? = roomContext.currentUid.value

    private suspend fun members(roomId: String) = roomContext.observeMembers(roomId).first()

    private suspend fun gate(): CommandResult.Rejected? {
        val actor = caller()
        val epoch = generation
        if (offline) return CommandResult.Rejected("PROVIDER_UNAVAILABLE", "offline")
        failNextReason?.let { reason -> failNextReason = null; return CommandResult.Rejected(reason) }
        if (latencyMs > 0) delay(latencyMs)
        if (actor != caller() || epoch != generation) return CommandResult.Rejected("NOT_ACTIVE_MEMBER", "Session changed while request was pending")
        return null
    }

    private suspend fun requireActiveMember(roomId: String): Pair<Uid?, CommandResult.Rejected?> {
        val uid = caller() ?: return null to CommandResult.Rejected("AUTH_REQUIRED")
        val me = members(roomId).find { it.uid == uid }
        if (me == null || me.participation != Participation.ACTIVE) {
            return null to CommandResult.Rejected("NOT_ACTIVE_MEMBER")
        }
        return uid to null
    }

    override suspend fun createSos(
        roomId: String,
        clientIncidentId: String,
        activationLocation: SosActivationLocation?,
    ): CommandResult<String> = mutex.withLock {
        gate()?.let { return it }
        val (uid, denied) = requireActiveMember(roomId)
        if (denied != null || uid == null) return denied ?: CommandResult.Rejected("AUTH_REQUIRED")
        val me = members(roomId).find { it.uid == uid }!!

        // Create-if-absent keyed by the client incident ID (idempotent retries, Proposed SOS-01/08).
        // A retry returns the same incident — category included — and adds no notification attempt.
        _state.value.incidents[clientIncidentId]?.let {
            if (it.senderUid != uid) return CommandResult.Rejected("NOT_SOS_AUTHORITY")
            return CommandResult.Ok(it.incidentId)
        }
        val incident = SosIncident(
            incidentId = clientIncidentId,
            senderUid = uid,
            senderName = me.displayName,
            detailCategory = null, // created category-free; sender adds details later (U-08)
            activationLocation = activationLocation,
            createdAtMs = clock.now(),
        )
        // One notification attempt per other ACTIVE member, only on first create (R2, SOS-08).
        val recipients = members(roomId).filter { it.uid != uid && it.participation == Participation.ACTIVE }
        _state.value = _state.value.copy(
            incidents = _state.value.incidents + (incident.incidentId to incident),
            responses = _state.value.responses + (incident.incidentId to emptyList()),
            attempts = _state.value.attempts + recipients.map { Attempt(incident.incidentId, it.uid) },
        )
        return CommandResult.Ok(incident.incidentId)
    }

    override suspend fun updateSosDetails(
        roomId: String,
        incidentId: String,
        category: SosDetailCategory,
    ): CommandResult<SosIncident> = mutex.withLock {
        gate()?.let { return it }
        val (uid, denied) = requireActiveMember(roomId)
        if (denied != null || uid == null) return denied ?: CommandResult.Rejected("AUTH_REQUIRED")
        val incident = _state.value.incidents[incidentId]
            ?: return CommandResult.Rejected("INCIDENT_NOT_FOUND")
        // Only the sender of the Active incident may save details (U-08 Proposed).
        // A host or other member gets NOT_SOS_AUTHORITY; a final record gets SOS_NOT_ACTIVE.
        if (uid != incident.senderUid) return CommandResult.Rejected("NOT_SOS_AUTHORITY")
        if (incident.status != SosStatus.ACTIVE) return CommandResult.Rejected("SOS_NOT_ACTIVE")

        // Same mutex as endSos: a late save cannot mutate a final record.
        val updated = incident.copy(detailCategory = category)
        _state.value = _state.value.copy(incidents = _state.value.incidents + (incidentId to updated))
        return CommandResult.Ok(updated)
    }

    override suspend fun respond(roomId: String, incidentId: String, kind: SosResponseKind): CommandResult<Unit> = mutex.withLock {
        gate()?.let { return it }
        val (uid, denied) = requireActiveMember(roomId)
        if (denied != null || uid == null) return denied ?: CommandResult.Rejected("AUTH_REQUIRED")
        val incident = _state.value.incidents[incidentId]
            ?: return CommandResult.Rejected("INCIDENT_NOT_FOUND")
        if (!SosRules.canRespond(incident)) return CommandResult.Rejected("SOS_NOT_ACTIVE")

        val now = clock.now()
        // Keyed by uid, idempotent per field (ADR-09): re-tapping fills a null timestamp only.
        val existing = _state.value.responses[incidentId].orEmpty().toMutableList()
        val mine = existing.find { it.uid == uid }
        val updatedMine = when (kind) {
            SosResponseKind.SEEN -> mine?.copy(seenAtMs = mine.seenAtMs ?: now) ?: SosResponse(uid, seenAtMs = now)
            SosResponseKind.HELPING -> mine?.copy(helpingAtMs = mine.helpingAtMs ?: now) ?: SosResponse(uid, helpingAtMs = now)
            SosResponseKind.NAVIGATING -> mine?.copy(navigatingAtMs = mine.navigatingAtMs ?: now) ?: SosResponse(uid, navigatingAtMs = now)
        }
        if (mine != null) existing[existing.indexOfFirst { it.uid == uid }] = updatedMine else existing.add(updatedMine)
        _state.value = _state.value.copy(responses = _state.value.responses + (incidentId to existing))
        return CommandResult.Ok(Unit)
    }

    override suspend fun endSos(
        roomId: String,
        incidentId: String,
        outcome: SosOutcome,
        hostConfirmed: Boolean,
    ): CommandResult<SosIncident> = mutex.withLock {
        gate()?.let { return it }
        val uid = caller() ?: return CommandResult.Rejected("AUTH_REQUIRED")
        val incident = _state.value.incidents[incidentId]
            ?: return CommandResult.Rejected("INCIDENT_NOT_FOUND")
        val me = members(roomId).find { it.uid == uid }
        val isHost = me?.role == RoomRole.HOST
        // TODO(U-05): implement the guide's proposed rejoin-first path in the fake as well as UI.
        if (me?.participation != Participation.ACTIVE) return CommandResult.Rejected("NOT_ACTIVE_MEMBER")
        when (val d = SosRules.endDecision(uid, incident, isHost, hostConfirmed)) {
            is EndSosDecision.Allowed -> {
                val ended = incident.copy(
                    status = if (outcome == SosOutcome.RESOLVED) SosStatus.RESOLVED else SosStatus.CANCELLED,
                    endedAtMs = clock.now(),
                    endedByUid = uid,
                    endedByRole = if (uid == incident.senderUid) SosEndedByRole.SENDER else SosEndedByRole.HOST,
                )
                _state.value = _state.value.copy(incidents = _state.value.incidents + (incidentId to ended))
                CommandResult.Ok(ended)
            }
            is EndSosDecision.Denied -> CommandResult.Rejected(d.reason, incidentStatusText(incident))
        }
    }

    private fun incidentStatusText(incident: SosIncident): String =
        "status=${incident.status.name.lowercase()}" +
            (incident.endedByRole?.let { ", endedByRole=${it.name.lowercase()}" } ?: "")

    override fun observeIncidents(roomId: String): Flow<List<SosIncident>> =
        _state.map { it.incidents.values.sortedByDescending { inc -> inc.createdAtMs } }

    override fun observeResponses(roomId: String): Flow<Map<String, List<SosResponse>>> =
        _state.map { it.responses }
}
