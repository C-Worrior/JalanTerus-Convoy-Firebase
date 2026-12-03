package com.example.jalanterus.data.sos

import com.example.jalanterus.core.model.CommandResult
import kotlinx.coroutines.flow.Flow

/**
 * SOS commands and listeners, mirroring the logical operations in system design/04 §9
 * (createSOS / respondToSOS / endSOS) plus the Proposed category-free create and
 * updateSOSDetails (SOS-01 revision; not yet in the source contract).
 * Production implements this against Firebase; locally FakeSosBackend simulates the backend.
 */
interface SosRepository {
    /**
     * Category-free create, called only after a valid local confirmation (SOS-01 Proposed).
     * Create-if-absent by clientIncidentId (idempotent, Proposed): a retry with the same ID
     * returns the same incident with its details unchanged. Returns the incidentId.
     */
    suspend fun createSos(
        roomId: String,
        clientIncidentId: String,
        activationLocation: SosActivationLocation?,
    ): CommandResult<String>

    /**
     * Proposed (U-08): the active sender saves/replaces the category on their Active incident.
     * Details publish through [observeIncidents]; status and notification attempts unchanged.
     */
    suspend fun updateSosDetails(
        roomId: String,
        incidentId: String,
        category: SosDetailCategory,
    ): CommandResult<SosIncident>

    /** Records a per-uid response. Never changes incident status (SOS-03). */
    suspend fun respond(roomId: String, incidentId: String, kind: SosResponseKind): CommandResult<Unit>

    /** Sender, or host with hostConfirmed. SOS_NOT_ACTIVE carries the final status in [CommandResult.Rejected.message]. */
    suspend fun endSos(
        roomId: String,
        incidentId: String,
        outcome: SosOutcome,
        hostConfirmed: Boolean = false,
    ): CommandResult<SosIncident>

    fun observeIncidents(roomId: String): Flow<List<SosIncident>>
    fun observeResponses(roomId: String): Flow<Map<String, List<SosResponse>>>
}
