package com.example.jalanterus.feature.sos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.core.model.PersonalNavigator
import com.example.jalanterus.core.model.RoomContext
import com.example.jalanterus.core.model.RoomMember
import com.example.jalanterus.core.model.RoomRole
import com.example.jalanterus.core.model.SharedRoute
import com.example.jalanterus.core.model.TravelMode
import com.example.jalanterus.core.model.Uid
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.sos.FakeSosBackend
import com.example.jalanterus.data.sos.SosActivationLocation
import com.example.jalanterus.data.sos.SosDetailCategory
import com.example.jalanterus.data.sos.SosIncident
import com.example.jalanterus.data.sos.SosOutcome
import com.example.jalanterus.data.sos.SosRepository
import com.example.jalanterus.data.sos.SosResponse
import com.example.jalanterus.data.sos.SosResponseKind
import com.example.jalanterus.data.sos.SosStatus
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import com.example.jalanterus.core.model.Participation
import kotlinx.coroutines.sync.withLock

/** TODO(U-10): stale threshold not decided; 2 minutes assumed for the demo only. */
private const val STALE_MS = 2 * 60_000L
private const val ROOM_ID = "room-demo"
/** SOS-01 Proposed: five-second confirmation countdown before anything is sent. */
private const val CONFIRMATION_MS = 5_000L

/**
 * Draft SOS ViewModel: local confirmation countdown (SOS-01 Proposed), send state, detail
 * updates (U-08), and the repository/RoomContext/PersonalNavigator mapping into [SosUiState].
 * ANIQ replaces the screens, not this state contract.
 */
class SosViewModel(
    private val repo: SosRepository,
    private val roomContext: RoomContext,
    private val navigator: PersonalNavigator,
    private val clock: FakeClock,
    private val backend: FakeSosBackend,
) : ViewModel() {

    private data class Prompt(
        val deadlineMs: Long,
        val clientIncidentId: String,
        val sent: Boolean,
        val owner: Uid,
    )

    private val prompt = MutableStateFlow<Prompt?>(null) // Awaiting Confirmation
    private val promptCancelledLabel = MutableStateFlow<String?>(null) // "SOS cancelled — no alert sent."
    private val pendingCreate = MutableStateFlow<PendingCreate?>(null)
    private val pendingCreateReason = MutableStateFlow<String?>(null)
    private val detailsPrompt = MutableStateFlow<String?>(null)
    private val lastRejection = MutableStateFlow<String?>(null)
    private val dismissed = MutableStateFlow<Set<String>>(emptySet())
    private val focusedIncidentId = MutableStateFlow<String?>(null)
    private val simNavLabel = MutableStateFlow<String?>(null)
    private val notificationsDenied = MutableStateFlow(false)
    private val senderDisconnected = MutableStateFlow(false)
    private val dismissalsByUser = mutableMapOf<Uid, Set<String>>()
    private var pendingActivation: SosActivationLocation? = null
    private var sendJob: Job? = null
    private var sessionOwner: Uid? = roomContext.currentUid.value
    private var sessionActive = true

    private fun synchronizeIdentity() {
        val uid = roomContext.currentUid.value
        if (uid != sessionOwner) {
            resetLocalState(clearDismissals = false)
            sessionOwner = uid
            dismissed.value = dismissalsByUser[uid].orEmpty()
        }
    }

    init {
        viewModelScope.launch {
            combine(roomContext.currentUid, roomContext.observeMembers(ROOM_ID), clock.nowMs) { uid, members, now ->
                Triple(uid, members.any { it.uid == uid && it.participation == Participation.ACTIVE }, now)
            }.collect { (uid, active, now) ->
                if (uid != sessionOwner || (sessionActive && !active)) {
                    resetLocalState(clearDismissals = false)
                    sessionOwner = uid
                    dismissed.value = dismissalsByUser[uid].orEmpty()
                }
                sessionActive = active
                prompt.value?.let { if (now >= it.deadlineMs && !it.sent) cancelConfirmation() }
            }
        }
    }

    /** Shell calls this on room end/reset; no abandoned request can cross into a new session. */
    fun resetLocalState(clearDismissals: Boolean = true) {
        sendJob?.cancel(); sendJob = null
        prompt.value = null; pendingCreate.value = null; pendingCreateReason.value = null
        pendingActivation = null; detailsPrompt.value = null; focusedIncidentId.value = null
        promptCancelledLabel.value = null; lastRejection.value = null; simNavLabel.value = null
        if (clearDismissals) { dismissalsByUser.clear(); dismissed.value = emptySet() }
    }

    // Serialization: one confirmation lifecycle at a time (guide §6.2: serialize
    // confirmation, cancellation, and expiry; repeated taps keep the original deadline).
    private val promptMutex = kotlinx.coroutines.sync.Mutex()

    private data class Snapshot(
        val incidents: List<SosIncident>,
        val responses: Map<String, List<SosResponse>>,
        val members: List<RoomMember>,
        val locations: Map<Uid, LocationFix>,
        val route: SharedRoute?,
        val now: Long,
        val currentUid: Uid?,
    )

    private val snapshot = combine(
        repo.observeIncidents(ROOM_ID),
        repo.observeResponses(ROOM_ID),
        roomContext.observeMembers(ROOM_ID),
        roomContext.observeLocations(ROOM_ID),
        roomContext.observeRoute(ROOM_ID),
    ) { incidents, responses, members, locations, route ->
        Snapshot(incidents, responses, members, locations, route, clock.now(), roomContext.currentUid.value)
    }

    // combine() overloads stop at 5 flows; nest in triples.
    private val local = combine(
        combine(prompt, promptCancelledLabel, roomContext.currentUid) { p, c, u -> Triple(p, c, u) },
        combine(pendingCreate, pendingCreateReason, detailsPrompt) { pc, pr, dp -> Triple(pc, pr, dp) },
        combine(lastRejection, dismissed, focusedIncidentId) { lr, d, f -> Triple(lr, d, f) },
        combine(simNavLabel, notificationsDenied, senderDisconnected) { sn, nd, sd -> Triple(sn, nd, sd) },
        clock.nowMs,
    ) { (p, c, u), (pc, pr, dp), (lr, d, f), (sn, nd, sd), now ->
        Local(p, c, pc, pr, dp, lr, d, f, sn, nd, sd, now, u)
    }

    private data class Local(
        val prompt: Prompt?,
        val cancelledLabel: String?,
        val pendingCreate: PendingCreate?,
        val pendingCreateReason: String?,
        val detailsPrompt: String?,
        val lastRejection: String?,
        val dismissed: Set<String>,
        val focused: String?,
        val simNav: String?,
        val notifDenied: Boolean,
        val disconnected: Boolean,
        val now: Long,
        val currentUid: Uid?,
    )

    val uiState: StateFlow<SosUiState> = combine(snapshot, local) { s, l ->
        buildState(s, l)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SosUiState(
        actingAs = "—", currentUid = null, iAmHost = false, confirmation = null,
        detailsPromptIncidentId = null, incidents = emptyList(), respondersByIncident = emptyMap(),
        alertIncident = null, topAlertPriority = null, dismissedIncidentIds = emptySet(),
        focusedIncidentId = null, pendingCreate = null, pendingCreateReason = null,
        lastRejection = null, simNavLabel = null, notificationsDenied = false,
        senderDisconnected = false, simulatedNowLabel = "T+0 min", markers = emptyList(),
        routeVersionLabel = "", notificationAttemptCount = 0,
    ))

    // ---- confirmation state machine (SOS-01 Proposed) ----

    /** Opens the 5-second confirmation prompt. Repeated taps keep the original deadline. */
    fun startConfirmation() {
        synchronizeIdentity()
        viewModelScope.launch {
            promptMutex.withLock {
                val uid = roomContext.currentUid.value ?: return@withLock
                if (roomContext.observeMembers(ROOM_ID).firstOrNull().orEmpty().none { it.uid == uid && it.participation == Participation.ACTIVE }) {
                    lastRejection.value = "NOT_ACTIVE_MEMBER"; return@withLock
                }
                if (pendingCreate.value != null) return@withLock
                promptCancelledLabel.value = null
                val p = prompt.value ?: Prompt(
                    deadlineMs = clock.now() + CONFIRMATION_MS,
                    clientIncidentId = UUID.randomUUID().toString(),
                    sent = false,
                    owner = uid,
                )
                prompt.value = p
            }
        }
    }

    /** Cancel: back to Idle without any repository call. */
    fun cancelConfirmation() {
        if (pendingCreate.value?.state == PendingState.SENDING) return
        prompt.value = null
        promptCancelledLabel.value = "SOS cancelled — no alert sent."
    }

    /**
     * Confirm SOS: consumes the valid prompt once, then sends. At/after deadline the prompt
     * has already expired (expiry is checked against the clock, not just the timer).
     */
    fun confirmSos() {
        synchronizeIdentity()
        if (sendJob?.isActive == true) return
        sendJob = viewModelScope.launch {
            promptMutex.withLock {
                val p = prompt.value ?: return@withLock
                // Check the deadline directly: a stale timer callback must not send late.
                if (p.sent || clock.now() >= p.deadlineMs || p.owner != roomContext.currentUid.value) {
                    cancelConfirmation()
                    return@withLock
                }
                prompt.value = p.copy(sent = true) // consume: duplicate taps send nothing
                pendingCreate.value = PendingCreate(p.clientIncidentId, PendingState.SENDING)
                pendingCreateReason.value = null
                pendingActivation = currentActivationLocation()
                when (val result = repo.createSos(ROOM_ID, p.clientIncidentId, pendingActivation)) {
                    is CommandResult.Ok -> { pendingCreate.value = null; prompt.value = null; focusedIncidentId.value = result.value; detailsPrompt.value = result.value; lastRejection.value = null }
                    is CommandResult.Rejected -> {
                        pendingCreate.value = PendingCreate(p.clientIncidentId, PendingState.NOT_SENT)
                        pendingCreateReason.value = result.reason
                        lastRejection.value = result.reason
                        prompt.value = null // keep the NOT_SENT retry state; a fresh SOS opens a new prompt
                    }
                }
            }
        }
    }

    private suspend fun currentActivationLocation(): SosActivationLocation? {
        val locations = roomContext.observeLocations(ROOM_ID).firstOrNull() ?: emptyMap()
        val uid = roomContext.currentUid.value ?: return null
        val fix = locations[uid] ?: return null
        return SosActivationLocation(fix.position.lat, fix.position.lng, fix.accuracyM, fix.tsMs)
    }

    /** Retry the not-sent create with the same client incident ID (idempotent backend). */
    fun retryCreate() {
        synchronizeIdentity()
        if (sendJob?.isActive == true) return
        pendingCreate.value?.let { pending ->
            if (pending.state != PendingState.NOT_SENT) return
            sendJob = viewModelScope.launch {
                pendingCreate.value = PendingCreate(pending.clientIncidentId, PendingState.SENDING)
                pendingCreateReason.value = null
                when (val result = repo.createSos(ROOM_ID, pending.clientIncidentId, pendingActivation)) {
                    is CommandResult.Ok -> { pendingCreate.value = null; focusedIncidentId.value = result.value; detailsPrompt.value = result.value; lastRejection.value = null }
                    is CommandResult.Rejected -> {
                        pendingCreate.value = PendingCreate(pending.clientIncidentId, PendingState.NOT_SENT)
                        pendingCreateReason.value = result.reason
                    }
                }
            }
        }
    }

    // ---- details (U-08 Proposed) ----

    fun openDetailsPrompt(incidentId: String) {
        val incident = uiState.value.incidents.find { it.incidentId == incidentId }
        if (incident?.senderUid == roomContext.currentUid.value && incident?.status == SosStatus.ACTIVE) detailsPrompt.value = incidentId
    }

    fun closeDetailsPrompt() { detailsPrompt.value = null }

    /** Abandon an unsuccessful local request; never cancels an accepted incident. */
    fun discardFailedCreate() {
        if (pendingCreate.value?.state != PendingState.NOT_SENT) return
        pendingCreate.value = null
        pendingCreateReason.value = null
        pendingActivation = null
        lastRejection.value = null
    }

    /** Active sender saves the category; failure keeps last accepted details and is retryable. */
    fun saveDetails(incidentId: String, category: SosDetailCategory) {
        synchronizeIdentity()
        viewModelScope.launch {
            when (val result = repo.updateSosDetails(ROOM_ID, incidentId, category)) {
                is CommandResult.Ok -> detailsPrompt.value = null
                is CommandResult.Rejected -> lastRejection.value = result.reason
            }
        }
    }

    // ---- responses, navigation, dismissal, ending (unchanged rules) ----

    /** SOS-02: record a response. */
    fun respond(incidentId: String, kind: SosResponseKind) {
        synchronizeIdentity()
        viewModelScope.launch {
            when (val result = repo.respond(ROOM_ID, incidentId, kind)) {
                is CommandResult.Rejected -> lastRejection.value = result.reason
                is CommandResult.Ok -> Unit
            }
        }
    }

    /** SOS-03: navigate to the sender via PersonalNavigator (never writes the convoy route). */
    fun navigateToSender(incidentId: String) {
        synchronizeIdentity()
        viewModelScope.launch {
            lastRejection.value = null
            simNavLabel.value = null
            val incident = repo.observeIncidents(ROOM_ID).firstOrNull()?.find { it.incidentId == incidentId } ?: return@launch
            val live = roomContext.observeLocations(ROOM_ID).firstOrNull()?.get(incident.senderUid)
            val ageMs = live?.let { clock.now() - it.tsMs }
            val stale = live == null || (ageMs != null && ageMs > STALE_MS)
            val target = if (stale) incident.activationLocation else null
            val waypoints = when {
                live != null && !stale -> listOf(live.position)
                target != null -> listOf(com.example.jalanterus.core.model.LatLng(target.lat, target.lng))
                else -> emptyList()
            }
            if (waypoints.isEmpty()) { lastRejection.value = "Location unavailable; navigation not started"; return@launch }
            when (val response = repo.respond(ROOM_ID, incidentId, SosResponseKind.NAVIGATING)) {
                is CommandResult.Rejected -> { lastRejection.value = response.reason; return@launch }
                is CommandResult.Ok -> Unit
            }
            when (val navigation = navigator.start(PersonalNavPurpose.TO_SOS_SENDER, waypoints, TravelMode.DRIVE)) {
                is CommandResult.Rejected -> { lastRejection.value = navigation.reason; simNavLabel.value = null; return@launch }
                is CommandResult.Ok -> Unit
            }
            val label = if (live != null && !stale) {
                "SIMULATED NAVIGATION to ${incident.senderName}'s live position"
            } else if (target != null) {
                "SIMULATED NAVIGATION to activation point (age shown; live position ${if (live == null) "unavailable" else "stale"})"
            } else {
                "SIMULATED NAVIGATION unavailable: no location for this incident"
            }
            simNavLabel.value = label
            // Hide only this user's popup after successful navigation. Failures remain visible.
            dismissAlert(incidentId)
        }
    }

    /** SOS-04: dismiss locally. */
    fun dismissAlert(incidentId: String) {
        synchronizeIdentity()
        dismissed.value = dismissed.value + incidentId
        roomContext.currentUid.value?.let { dismissalsByUser[it] = dismissed.value }
    }

    /** SOS-05: sender resolve/cancel, host end with confirmation. */
    fun endSos(incidentId: String, outcome: SosOutcome, hostConfirmed: Boolean = false) {
        synchronizeIdentity()
        viewModelScope.launch {
            when (val result = repo.endSos(ROOM_ID, incidentId, outcome, hostConfirmed)) {
                is CommandResult.Rejected -> lastRejection.value = result.reason + " " + (result.message ?: "")
                is CommandResult.Ok -> Unit
            }
        }
    }

    /** SOS-07 simulation: a notification tap loads the incident's CURRENT state. */
    fun simulateNotificationTap(incidentId: String) {
        focusedIncidentId.value = incidentId
    }

    fun focusIncident(incidentId: String?) {
        focusedIncidentId.value = incidentId
    }

    // ---- demo-only toggles ----
    fun setNotificationsDenied(denied: Boolean) { notificationsDenied.value = denied }
    fun setSenderDisconnected(d: Boolean) { senderDisconnected.value = d }
    fun advanceClock10Min() = clock.advance10Min()
    fun advanceClock3h() = clock.advance3h()
    fun advanceClock5s() = clock.advanceBy(5_000L)
    fun clearRejection() { lastRejection.value = null }

    private fun buildState(s: Snapshot, l: Local): SosUiState {
        // Expiry enforced at read time against the clock (not a timer callback): an expired,
        // unconfirmed prompt is discarded and never sends. remainingMs always reflects now.
        val isActive = s.members.any { it.uid == l.currentUid && it.participation == Participation.ACTIVE }
        val livePrompt = l.prompt?.takeIf { !it.sent && l.now < it.deadlineMs && it.owner == l.currentUid && isActive }
        val nameByUid = s.members.associate { it.uid to it.displayName }
        val responders = s.responses.mapValues { (_, list) ->
            list.sortedBy { it.uid }.map { r ->
                SosUiResponder(
                    uid = r.uid, name = nameByUid[r.uid] ?: r.uid,
                    seen = r.seenAtMs != null, helping = r.helpingAtMs != null, navigating = r.navigatingAtMs != null,
                )
            }
        }
        // Alert = newest active incident not dismissed locally and not my own (sender gets controls, not an alert).
        val alert = s.incidents.takeIf { isActive }.orEmpty().firstOrNull {
            it.status == SosStatus.ACTIVE && it.incidentId !in l.dismissed && it.senderUid != l.currentUid
        }
        val markers = s.incidents.filter { it.status == SosStatus.ACTIVE }.map { inc ->
            val live = s.locations[inc.senderUid]
            val ageMs = live?.let { l.now - it.tsMs }
            val stale = live == null || (ageMs != null && ageMs > STALE_MS)
            SosMarkerState(
                incidentId = inc.incidentId,
                senderUid = inc.senderUid,
                activationLat = inc.activationLocation?.lat,
                activationLng = inc.activationLocation?.lng,
                activationLocationUnavailable = inc.activationLocation == null,
                livePosition = if (stale) null else live,
                liveAgeMs = if (stale) null else ageMs,
            )
        }
        return SosUiState(
            actingAs = nameByUid[l.currentUid] ?: l.currentUid ?: "—",
            currentUid = l.currentUid,
            iAmHost = s.members.find { it.uid == l.currentUid }?.role == RoomRole.HOST,
            confirmation = livePrompt?.let {
                SosConfirmation(deadlineMs = it.deadlineMs, remainingMs = (it.deadlineMs - l.now).coerceAtLeast(0))
            },
            detailsPromptIncidentId = l.detailsPrompt?.takeIf { id -> isActive && s.incidents.any { it.incidentId == id && it.senderUid == l.currentUid && it.status == SosStatus.ACTIVE } },
            incidents = if (isActive) s.incidents else emptyList(),
            respondersByIncident = if (isActive) responders else emptyMap(),
            alertIncident = alert,
            topAlertPriority = if (alert != null) 100 else null,
            dismissedIncidentIds = l.dismissed,
            focusedIncidentId = l.focused,
            pendingCreate = l.pendingCreate,
            pendingCreateReason = l.pendingCreateReason,
            lastRejection = l.lastRejection,
            simNavLabel = l.simNav,
            notificationsDenied = l.notifDenied,
            senderDisconnected = l.disconnected,
            simulatedNowLabel = "T+${l.now / 60000} min",
            markers = if (isActive) markers else emptyList(),
            routeVersionLabel = "route v${s.route?.version ?: "?"}",
            notificationAttemptCount = backend.notificationAttemptCount,
            cancellationMessage = l.cancelledLabel,
        )
    }
}
