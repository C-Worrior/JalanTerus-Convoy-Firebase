package com.example.jalanterus.feature.sos

import com.example.jalanterus.core.model.PersonalNavPurpose
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.data.sos.FakeSosBackend
import com.example.jalanterus.data.sos.SosDetailCategory
import com.example.jalanterus.data.sos.SosOutcome
import com.example.jalanterus.data.sos.SosStatus
import com.example.jalanterus.feature.sos.demo.RecordingNavigator
import com.example.jalanterus.feature.sos.demo.StandInRoomContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * ViewModel checks: the 5-second confirmation countdown (start shows 5 s, cancel/expiry/
 * late confirm send nothing, confirm-before-expiry sends once even with duplicate taps),
 * details for the active sender only, alert priority, local dismissal, navigation target,
 * notification tap.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SosViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var clock: FakeClock
    private lateinit var room: StandInRoomContext
    private lateinit var backend: FakeSosBackend
    private lateinit var navigator: RecordingNavigator
    private lateinit var vm: SosViewModel

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        clock = FakeClock()
        room = StandInRoomContext(clock)
        backend = FakeSosBackend(room, clock)
        navigator = RecordingNavigator()
        vm = SosViewModel(backend, room, navigator, clock, backend)
    }

    @After fun tearDown() { Dispatchers.resetMain() }

    private suspend fun awaitIncident(): String =
        vm.uiState.first { it.incidents.isNotEmpty() }.incidents.single().incidentId

    @Test fun `details open only after acceptance including retry`() = runTest(dispatcher) {
        backend.offline = true
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        assertNull(vm.uiState.value.detailsPromptIncidentId)
        assertTrue(vm.uiState.value.incidents.isEmpty())
        backend.offline = false
        vm.retryCreate(); advanceUntilIdle()
        val id = awaitIncident()
        assertEquals(id, vm.uiState.value.detailsPromptIncidentId)
        assertNull(vm.uiState.value.lastRejection)
        vm.saveDetails(id, SosDetailCategory.CAR_OR_MOTORCYCLE_PROBLEM); advanceUntilIdle()
        assertNull(vm.uiState.value.detailsPromptIncidentId)
        assertEquals(3, backend.notificationAttemptCount)
    }

    @Test fun `all members see SOS and dismissal preserves marker until sender settles`() = runTest(dispatcher) {
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        assertEquals(id, vm.uiState.value.detailsPromptIncidentId)
        vm.saveDetails(id, SosDetailCategory.FLAT_TIRE); advanceUntilIdle()
        for (uid in listOf("m1", "m2", "host")) {
            room.actAs(uid); advanceUntilIdle()
            assertEquals(id, vm.uiState.value.alertIncident?.incidentId)
            assertEquals(SosDetailCategory.FLAT_TIRE, vm.uiState.value.alertIncident?.detailCategory)
            vm.dismissAlert(id); advanceUntilIdle()
            assertNull(vm.uiState.value.alertIncident)
            assertEquals(id, vm.uiState.value.markers.single().incidentId)
        }
        clock.advance3h(); advanceUntilIdle()
        assertEquals(1, vm.uiState.value.markers.size)
        room.actAs("sender"); advanceUntilIdle()
        vm.endSos(id, SosOutcome.RESOLVED); advanceUntilIdle()
        for (uid in listOf("sender", "m1", "m2", "host")) {
            room.actAs(uid); advanceUntilIdle()
            assertNull(vm.uiState.value.alertIncident)
            assertTrue(vm.uiState.value.markers.isEmpty())
            assertEquals(SosStatus.RESOLVED, vm.uiState.value.incidents.single().status)
        }
    }

    @Test fun `failed navigation keeps alert and success hides only local popup`() = runTest(dispatcher) {
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        room.actAs("m1"); advanceUntilIdle()
        backend.failNext("PROVIDER_UNAVAILABLE")
        vm.navigateToSender(id); advanceUntilIdle()
        assertNotNull(vm.uiState.value.alertIncident)
        assertTrue(navigator.starts.value.isEmpty())
        vm.navigateToSender(id); advanceUntilIdle()
        assertNull(vm.uiState.value.alertIncident)
        assertEquals(1, vm.uiState.value.markers.size)
        assertEquals(SosStatus.ACTIVE, vm.uiState.value.incidents.single().status)
        room.actAs("m2"); advanceUntilIdle()
        assertNotNull(vm.uiState.value.alertIncident)
    }

    @Test fun `identity change abandons confirmation without a clock tick`() = runTest(dispatcher) {
        vm.startConfirmation(); advanceUntilIdle()
        room.actAs("m1"); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        assertNull(vm.uiState.value.confirmation)
        assertTrue(vm.uiState.value.incidents.isEmpty())
    }

    @Test fun `expiry exposes cancellation message without sending`() = runTest(dispatcher) {
        vm.startConfirmation(); advanceUntilIdle()
        clock.advanceBy(5_000); advanceUntilIdle()
        assertEquals("SOS cancelled — no alert sent.", vm.uiState.value.cancellationMessage)
        assertEquals(0, backend.notificationAttemptCount)
    }

    @Test fun `same ID retry retains original activation fix`() = runTest(dispatcher) {
        backend.offline = true
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        val pendingId = vm.uiState.value.pendingCreate!!.clientIncidentId
        room.moveSender(4.0, 102.0); backend.offline = false
        vm.retryCreate(); vm.retryCreate(); advanceUntilIdle()
        val incident = vm.uiState.value.incidents.single()
        assertEquals(pendingId, incident.incidentId)
        assertEquals(3.1400, incident.activationLocation!!.lat, 0.000001)
        assertEquals(3, backend.notificationAttemptCount)
    }

    @Test fun `identity change cancels a delayed send`() = runTest(dispatcher) {
        backend.latencyMs = 2_000
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos()
        runCurrent()
        assertEquals(PendingState.SENDING, vm.uiState.value.pendingCreate!!.state)
        room.actAs("m1"); advanceUntilIdle()
        assertTrue(backend.observeIncidents("room-demo").first().isEmpty())
        assertNull(vm.uiState.value.pendingCreate)
    }

    @Test fun `dismissal stays with its simulated identity`() = runTest(dispatcher) {
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        room.actAs("m1"); advanceUntilIdle(); vm.dismissAlert(id); advanceUntilIdle()
        room.actAs("m2"); advanceUntilIdle(); assertNotNull(vm.uiState.value.alertIncident)
        room.actAs("m1"); advanceUntilIdle(); assertNull(vm.uiState.value.alertIncident)
    }

    @Test fun `missing location and ended incident never start navigation`() = runTest(dispatcher) {
        room.stopSenderUpdates()
        vm.startConfirmation(); advanceUntilIdle(); vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        room.actAs("m1"); advanceUntilIdle(); vm.navigateToSender(id); advanceUntilIdle()
        assertTrue(navigator.starts.value.isEmpty())
        assertTrue(vm.uiState.value.respondersByIncident[id].orEmpty().isEmpty())
        room.actAs("sender"); room.moveSender(3.2, 101.7); advanceUntilIdle()
        vm.endSos(id, SosOutcome.RESOLVED); advanceUntilIdle()
        room.actAs("m1"); advanceUntilIdle(); vm.navigateToSender(id); advanceUntilIdle()
        assertTrue(navigator.starts.value.isEmpty())
        assertEquals("SOS_NOT_ACTIVE", vm.uiState.value.lastRejection)
    }

    // ---- confirmation countdown (SOS-01 Proposed) ----

    @Test fun `opening SOS shows five seconds and sends zero requests`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation()
        advanceUntilIdle()
        val c = vm.uiState.value.confirmation
        assertNotNull(c)
        assertEquals(5_000L, c!!.remainingMs)
        assertEquals(0, vm.uiState.value.notificationAttemptCount)
        assertTrue(vm.uiState.value.incidents.isEmpty())
    }

    @Test fun `cancel sends zero requests and clears the prompt`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation()
        advanceUntilIdle()
        vm.cancelConfirmation()
        advanceUntilIdle()
        assertNull(vm.uiState.value.confirmation)
        assertTrue(vm.uiState.value.incidents.isEmpty())
        assertEquals(0, vm.uiState.value.notificationAttemptCount)
    }

    @Test fun `expiry after five seconds sends zero requests`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation()
        advanceUntilIdle()
        clock.advanceBy(5_000L) // exactly at deadline: expired
        advanceUntilIdle()
        assertNull(vm.uiState.value.confirmation) // prompt discarded
        assertTrue(vm.uiState.value.incidents.isEmpty())
        assertEquals(0, vm.uiState.value.notificationAttemptCount)
    }

    @Test fun `confirm just before expiry sends once and duplicate taps send nothing extra`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation()
        advanceUntilIdle()
        clock.advanceBy(4_999L) // one ms before deadline
        vm.confirmSos()
        vm.confirmSos() // duplicate tap
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.incidents.size)
        assertEquals(3, vm.uiState.value.notificationAttemptCount) // one create only
        assertNull(vm.uiState.value.confirmation)
        assertNull(vm.uiState.value.pendingCreate)
    }

    @Test fun `confirm after expiry sends nothing`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation()
        advanceUntilIdle()
        clock.advanceBy(4_000L)
        vm.startConfirmation() // repeated tap: original deadline stays
        advanceUntilIdle()
        clock.advanceBy(1_500L) // total 5.5 s: expired despite the second tap
        vm.confirmSos() // late confirmation
        advanceUntilIdle()
        assertTrue(vm.uiState.value.incidents.isEmpty())
        assertEquals(0, vm.uiState.value.notificationAttemptCount)
    }

    // ---- details (U-08) ----

    @Test fun `details available only to the active sender after acceptance`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        assertNull(vm.uiState.value.incidents.single().detailCategory)

        vm.saveDetails(id, SosDetailCategory.FLAT_TIRE)
        advanceUntilIdle()
        assertEquals(SosDetailCategory.FLAT_TIRE, vm.uiState.value.incidents.single().detailCategory)
        assertEquals(SosStatus.ACTIVE, vm.uiState.value.incidents.single().status)

        // non-sender cannot save
        room.actAs("m1")
        vm.saveDetails(id, SosDetailCategory.ACCIDENT)
        advanceUntilIdle()
        assertEquals(SosDetailCategory.FLAT_TIRE, vm.uiState.value.incidents.single().detailCategory)
        assertEquals("NOT_SOS_AUTHORITY", vm.uiState.value.lastRejection)
    }

    @Test fun `skipping details leaves the incident Active`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()
        vm.openDetailsPrompt(id); advanceUntilIdle()
        vm.closeDetailsPrompt(); advanceUntilIdle()
        assertNull(vm.uiState.value.incidents.single().detailCategory)
        assertEquals(SosStatus.ACTIVE, vm.uiState.value.incidents.single().status)
    }

    // ---- alert, dismissal, navigation, notification tap ----

    @Test fun `alert shows for responders with priority and hides when dismissed locally`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        awaitIncident()

        room.actAs("m1")
        advanceUntilIdle() // process the recombination before/while awaiting the emission
        val withAlert = vm.uiState.first { it.alertIncident != null }
        assertEquals(100, withAlert.topAlertPriority) // SOS-02: outranks ordinary popups

        vm.dismissAlert(withAlert.alertIncident!!.incidentId)
        advanceUntilIdle()
        val afterDismiss = vm.uiState.value
        assertNull(afterDismiss.alertIncident)
        assertNull(afterDismiss.topAlertPriority)
        // Marker and incident remain active (SOS-04).
        assertEquals(SosStatus.ACTIVE, afterDismiss.incidents.single().status)
        assertEquals(1, afterDismiss.markers.size)
        assertEquals(1, afterDismiss.dismissedIncidentIds.size)
    }

    @Test fun `sender sees no alert for own incident but has controls`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        awaitIncident()
        val state = vm.uiState.value
        assertNull(state.alertIncident) // own incident: controls, not alert
        assertEquals("sender", state.currentUid)
    }

    @Test fun `navigate to member uses live position and records NAVIGATING without ending`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()

        room.actAs("m1")
        room.moveSender(3.1600, 101.7000)
        vm.navigateToSender(id)
        advanceUntilIdle()

        val start = navigator.starts.value.single()
        assertEquals(PersonalNavPurpose.TO_SOS_SENDER, start.purpose)
        assertEquals(3.1600, start.waypoints.single().lat, 1e-9) // live position
        assertTrue(vm.uiState.value.incidents.single().status == SosStatus.ACTIVE)
        assertTrue(vm.uiState.value.respondersByIncident[id].orEmpty().any { it.navigating })
        assertTrue(vm.uiState.value.routeVersionLabel.contains("v1")) // AT-13: route unchanged
    }

    @Test fun `stale live position falls back to activation location`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()

        room.actAs("m1")
        room.stopSenderUpdates() // live location missing
        vm.navigateToSender(id)
        advanceUntilIdle()

        val incident = backend.observeIncidents("room-demo").first().single()
        val start = navigator.starts.value.single()
        assertEquals(incident.activationLocation!!.lat, start.waypoints.single().lat, 1e-9) // activation fallback
    }

    @Test fun `notification tap opens the current state including resolved`() = runTest(dispatcher) {
        room.actAs("sender")
        vm.startConfirmation(); advanceUntilIdle()
        vm.confirmSos(); advanceUntilIdle()
        val id = awaitIncident()

        room.actAs("host")
        vm.endSos(id, SosOutcome.RESOLVED, hostConfirmed = true)
        advanceUntilIdle()

        vm.simulateNotificationTap(id) // SOS-07: tap after resolution
        val state = vm.uiState.first { it.focusedIncidentId == id }
        assertEquals(SosStatus.RESOLVED, state.incidents.single().status)
    }
}
