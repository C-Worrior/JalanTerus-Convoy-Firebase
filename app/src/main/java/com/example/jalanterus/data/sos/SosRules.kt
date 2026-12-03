package com.example.jalanterus.data.sos

import com.example.jalanterus.core.model.Uid

/** Pure SOS authority rules (SOS-05). No Android, no coroutines — unit-testable. */
sealed interface EndSosDecision {
    data object Allowed : EndSosDecision
    data class Denied(val reason: String) : EndSosDecision
}

object SosRules {

    /**
     * Who may end an incident (SOS-05, PRD rule 11):
     * - sender (senderUid == actorUid): resolved or cancelled, no confirmation needed
     * - host: only with hostConfirmed == true
     * - anyone else: NOT_SOS_AUTHORITY
     * - already ended: SOS_NOT_ACTIVE (caller then shows the final status)
     * A host who is also the sender ends it as sender.
     */
    fun endDecision(
        actorUid: Uid,
        incident: SosIncident,
        actorIsHost: Boolean,
        hostConfirmed: Boolean,
    ): EndSosDecision = when {
        incident.status != SosStatus.ACTIVE -> EndSosDecision.Denied("SOS_NOT_ACTIVE")
        actorUid == incident.senderUid -> EndSosDecision.Allowed
        actorIsHost && hostConfirmed -> EndSosDecision.Allowed
        actorIsHost -> EndSosDecision.Denied("CONFIRMATION_REQUIRED")
        else -> EndSosDecision.Denied("NOT_SOS_AUTHORITY")
    }

    /** Responses are only accepted on an active incident (SOS_NOT_ACTIVE otherwise, Proposed SOS-02). */
    fun canRespond(incident: SosIncident): Boolean = incident.status == SosStatus.ACTIVE
}
