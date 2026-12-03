package com.example.jalanterus.data.sos

import com.example.jalanterus.core.model.CommandResult
import com.example.jalanterus.data.fake.FakeClock
import com.example.jalanterus.feature.sos.demo.StandInRoomContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * FakeSosBackend behaviour: category-free idempotent create, sender-only detail updates,
 * attempts = other active members x incidents, responses idempotent and never ending
 * incidents, clock/disconnect/leave never end (SOS-06/10), detail/end serialization.
 */
class FakeSosBackendTest {

    private lateinit var clock: FakeClock
    private lateinit var room: StandInRoomContext
    private lateinit var backend: FakeSosBackend

    @Before fun setUp() {
        clock = FakeClock()
        room = StandInRoomContext(clock)
        backend = FakeSosBackend(room, clock)
    }

    private suspend fun createAs(uid: String, clientId: String): CommandResult<String> {
        room.actAs(uid)
        return backend.createSos("room-demo", clientId, null)
    }

    @Test fun `create is category-free, idempotent, one attempt per other active member`() = runTest {
        val first = createAs("sender", "id-1")
        assertTrue(first is CommandResult.Ok)
        val incident = backend.observeIncidents("room-demo").first().single()
        assertNull(incident.detailCategory) // created without a category (SOS-01 Proposed)
        assertEquals(3, backend.notificationAttemptCount) // host + m1 + m2, not sender

        val retry = createAs("sender", "id-1")
        assertEquals("id-1", (retry as CommandResult.Ok).value)
        assertEquals(3, backend.notificationAttemptCount) // retry adds zero attempts
        assertEquals(1, backend.observeIncidents("room-demo").first().size)
    }

    @Test fun `left member cannot create`() = runTest {
        room.senderLeaves()
        val result = createAs("sender", "id-left")
        assertEquals("NOT_ACTIVE_MEMBER", (result as CommandResult.Rejected).reason)
    }

    @Test fun `two incidents are independent with separate attempts`() = runTest {
        createAs("sender", "id-1")
        createAs("m1", "id-2")
        assertEquals(6, backend.notificationAttemptCount) // 3 + 3 other-active-members
        val incidents = backend.observeIncidents("room-demo").first()
        assertEquals(2, incidents.size)
        assertEquals(setOf("sender", "m1"), incidents.map { it.senderUid }.toSet())
    }

    // ---- detail updates (U-08 Proposed) ----

    @Test fun `sender saves each of the four categories on an Active incident`() = runTest {
        createAs("sender", "id-1")
        room.actAs("sender")
        for (cat in SosDetailCategory.entries) {
            val r = backend.updateSosDetails("room-demo", "id-1", cat)
            assertTrue(r is CommandResult.Ok)
            assertEquals(cat, backend.observeIncidents("room-demo").first().single().detailCategory)
        }
        assertEquals(3, backend.notificationAttemptCount) // saves never add attempts
    }

    @Test fun `details rejected for non-sender including host`() = runTest {
        createAs("sender", "id-1")
        room.actAs("host")
        val hostAttempt = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.ACCIDENT)
        assertEquals("NOT_SOS_AUTHORITY", (hostAttempt as CommandResult.Rejected).reason)
        room.actAs("m1")
        val memberAttempt = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.FLAT_TIRE)
        assertEquals("NOT_SOS_AUTHORITY", (memberAttempt as CommandResult.Rejected).reason)
    }

    @Test fun `details rejected for missing or ended incident, left sender`() = runTest {
        createAs("sender", "id-1")
        // ended incident
        room.actAs("sender")
        backend.endSos("room-demo", "id-1", SosOutcome.CANCELLED)
        val ended = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.NEED_HELP)
        assertEquals("SOS_NOT_ACTIVE", (ended as CommandResult.Rejected).reason)
        // missing incident
        val missing = backend.updateSosDetails("room-demo", "nope", SosDetailCategory.ACCIDENT)
        assertEquals("INCIDENT_NOT_FOUND", (missing as CommandResult.Rejected).reason)
        // sender leaves, then tries to save details on their still-Active incident
        createAs("m1", "id-2")
        room.senderLeaves()
        room.actAs("sender")
        val leftSender = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.ACCIDENT)
        assertEquals("NOT_ACTIVE_MEMBER", (leftSender as CommandResult.Rejected).reason)
    }

    @Test fun `saving details does not change status and retry after failed save keeps details`() = runTest {
        createAs("sender", "id-1")
        room.actAs("sender")
        backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.FLAT_TIRE)
        val incident = backend.observeIncidents("room-demo").first().single()
        assertEquals(SosStatus.ACTIVE, incident.status)
        assertEquals(SosDetailCategory.FLAT_TIRE, incident.detailCategory)

        // a failed save (offline) keeps the last accepted details; retry succeeds
        backend.offline = true
        val failed = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.NEED_HELP)
        assertTrue(failed is CommandResult.Rejected)
        assertEquals(SosDetailCategory.FLAT_TIRE, backend.observeIncidents("room-demo").first().single().detailCategory)
        backend.offline = false
        val retried = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.NEED_HELP)
        assertTrue(retried is CommandResult.Ok)
        assertEquals(SosDetailCategory.NEED_HELP, backend.observeIncidents("room-demo").first().single().detailCategory)
    }

    @Test fun `late detail save cannot mutate a final record - save vs end serialization`() = runTest {
        createAs("sender", "id-1")
        // end the incident first
        room.actAs("sender")
        backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED)
        // late save arrives after the end
        val lateSave = backend.updateSosDetails("room-demo", "id-1", SosDetailCategory.ACCIDENT)
        assertEquals("SOS_NOT_ACTIVE", (lateSave as CommandResult.Rejected).reason)
        val incident = backend.observeIncidents("room-demo").first().single()
        assertEquals(SosStatus.RESOLVED, incident.status)
        assertNull(incident.detailCategory) // final record unchanged
    }

    // ---- responses ----

    @Test fun `responses are idempotent per uid and never change status`() = runTest {
        createAs("sender", "id-1")
        room.actAs("m1")
        backend.respond("room-demo", "id-1", SosResponseKind.HELPING)
        backend.respond("room-demo", "id-1", SosResponseKind.HELPING) // retry
        val responses = backend.observeResponses("room-demo").first()["id-1"].orEmpty()
        assertEquals(1, responses.size) // still one record for m1
        assertEquals(1, responses.count { it.helpingAtMs != null })
        assertTrue(backend.observeIncidents("room-demo").first().all { it.status == SosStatus.ACTIVE })
    }

    @Test fun `response to ended incident gets SOS_NOT_ACTIVE`() = runTest {
        createAs("sender", "id-1")
        backend.endSos("room-demo", "id-1", SosOutcome.CANCELLED) // sender cancels own
        room.actAs("m1")
        val result = backend.respond("room-demo", "id-1", SosResponseKind.SEEN)
        assertEquals("SOS_NOT_ACTIVE", (result as CommandResult.Rejected).reason)
    }

    @Test fun `clock advancing hours and sender leaving keep incident active`() = runTest {
        createAs("sender", "id-1")
        clock.advance3h()
        room.senderLeaves()
        val incidents = backend.observeIncidents("room-demo").first()
        assertEquals(SosStatus.ACTIVE, incidents.single().status) // SOS-06, SOS-10
    }

    // ---- ending ----

    @Test fun `host ends another member's incident only with the flag`() = runTest {
        createAs("sender", "id-1")
        room.actAs("host")
        val noFlag = backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED)
        assertEquals("CONFIRMATION_REQUIRED", (noFlag as CommandResult.Rejected).reason)
        val withFlag = backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED, hostConfirmed = true)
        assertTrue(withFlag is CommandResult.Ok)
        val incident = backend.observeIncidents("room-demo").first().single()
        assertEquals(SosStatus.RESOLVED, incident.status)
        assertEquals(SosEndedByRole.HOST, incident.endedByRole)
    }

    @Test fun `other member cannot end and second end gets SOS_NOT_ACTIVE with final status`() = runTest {
        createAs("sender", "id-1")
        room.actAs("m1")
        val attempt = backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED)
        assertEquals("NOT_SOS_AUTHORITY", (attempt as CommandResult.Rejected).reason)

        room.actAs("sender")
        backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED)
        val second = backend.endSos("room-demo", "id-1", SosOutcome.CANCELLED)
        val rejected = second as CommandResult.Rejected
        assertEquals("SOS_NOT_ACTIVE", rejected.reason)
        assertTrue(rejected.message.orEmpty().contains("endedByRole=sender")) // final status carried
    }

    @Test fun `different sender cannot reuse an incident ID`() = runTest {
        createAs("sender", "collision")
        val result = createAs("m1", "collision")
        assertEquals("NOT_SOS_AUTHORITY", (result as CommandResult.Rejected).reason)
        assertEquals(3, backend.notificationAttemptCount)
    }

    @Test fun `departed sender must rejoin before ending`() = runTest {
        createAs("sender", "id-1"); room.senderLeaves()
        assertEquals("NOT_ACTIVE_MEMBER", (backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED) as CommandResult.Rejected).reason)
        room.senderRejoins()
        assertTrue(backend.endSos("room-demo", "id-1", SosOutcome.RESOLVED) is CommandResult.Ok)
    }

    @Test fun `offline create is rejected and never shown as sent`() = runTest {
        backend.offline = true
        val result = createAs("sender", "id-1")
        assertEquals("PROVIDER_UNAVAILABLE", (result as CommandResult.Rejected).reason)
        assertTrue(backend.observeIncidents("room-demo").first().isEmpty())
        backend.offline = false
        assertTrue(createAs("sender", "id-1") is CommandResult.Ok) // retry succeeds
    }
}
