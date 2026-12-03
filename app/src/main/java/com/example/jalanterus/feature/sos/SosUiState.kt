package com.example.jalanterus.feature.sos

import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.data.sos.SosDetailCategory
import com.example.jalanterus.data.sos.SosIncident

/**
 * State ANIQ's final UI consumes. Draft screens render it; the popup layer uses
 * [topAlertPriority] to keep the SOS alert above vote cards, AI prompts, and music notices (SOS-02 R3).
 */
data class SosUiState(
    val actingAs: String,
    /** Raw uid of the simulated current member, for sender/host checks in UI. */
    val currentUid: String?,
    val iAmHost: Boolean,
    /** Local pre-send confirmation state (SOS-01 Proposed). */
    val confirmation: SosConfirmation?,
    /** Active prompt for Add Emergency Details (sender's own Active incident only, U-08). */
    val detailsPromptIncidentId: String?,
    val incidents: List<SosIncident>,
    /** incidentId -> responders. */
    val respondersByIncident: Map<String, List<SosUiResponder>>,
    /** The active, not-dismissed incident whose alert should be shown; null = none. Never shown to its sender. */
    val alertIncident: SosIncident?,
    /** Alert priority signal for the popup layer: 100 while an SOS alert is up, null otherwise. */
    val topAlertPriority: Int?,
    /** Device-local dismissed incident IDs (SOS-04); never shared. */
    val dismissedIncidentIds: Set<String>,
    /** Incident opened from banner or simulated notification tap (SOS-07); shows its current state. */
    val focusedIncidentId: String?,
    /** Creation send state: Sending… while pending; NOT_SENT surfaces as "not sent, retrying" (guide §1.5). */
    val pendingCreate: PendingCreate?,
    val pendingCreateReason: String?,
    /** Last rejected end/details action reason, so rejections are visible in the draft UI. */
    val lastRejection: String?,
    /** Non-null after Navigate to Member: "SIMULATED NAVIGATION …" (SOS-03). */
    val simNavLabel: String?,
    val notificationsDenied: Boolean,
    /** Simulation flags so the demo shows neither ends anything (SOS-06). */
    val senderDisconnected: Boolean,
    val simulatedNowLabel: String,
    /** Activation pin + live position per active incident (SOS-09), for ANIQ's map. */
    val markers: List<SosMarkerState>,
    /** Convoy route version shown to prove SOS navigation never touches it (AT-13). */
    val routeVersionLabel: String,
    val notificationAttemptCount: Int,
    val cancellationMessage: String? = null,
)

/**
 * Local confirmation prompt before anything is sent (SOS-01 Proposed): a five-second
 * countdown; Confirm SOS sends once, Cancel or expiry discards without a repository call.
 */
data class SosConfirmation(
    /** Monotonic deadline in fake-clock ms; check on confirm and on each tick, not only the timer. */
    val deadlineMs: Long,
    val remainingMs: Long,
)

/** Pending request state — kept separate from accepted state (guide §1.5). */
data class PendingCreate(
    val clientIncidentId: String,
    val state: PendingState,
)

enum class PendingState { SENDING, NOT_SENT }

data class SosUiResponder(
    val uid: String,
    val name: String,
    val seen: Boolean,
    val helping: Boolean,
    val navigating: Boolean,
)

/**
 * Map marker per active incident (SOS-09): activation pin immutable; live position is the
 * sender's latest fix if fresh, else null (UI shows the activation point with its age).
 */
data class SosMarkerState(
    val incidentId: String,
    val senderUid: String,
    val activationLat: Double?,
    val activationLng: Double?,
    val activationLocationUnavailable: Boolean,
    val livePosition: LocationFix?,
    /** Age of the live fix in ms; null when there is no live fix. */
    val liveAgeMs: Long?,
)
