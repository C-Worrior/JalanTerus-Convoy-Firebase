package com.example.jalanterus.data.sos

import com.example.jalanterus.core.model.Uid

/**
 * Optional post-activation category (SOS-01 Proposed / U-08): saved by the sender AFTER the
 * incident is Active, not at activation. Team approval and source-document updates pending.
 * TODO(U-08): finalize the list with the owner; sources still say TBD (+ "Other").
 */
enum class SosDetailCategory(val label: String) {
    ACCIDENT("Accident"),
    FLAT_TIRE("Flat Tire"),
    NEED_HELP("Need Help"),
    CAR_OR_MOTORCYCLE_PROBLEM("Car / Motorcycle Problem"),
}

enum class SosStatus { ACTIVE, RESOLVED, CANCELLED }

enum class SosOutcome { RESOLVED, CANCELLED }

enum class SosEndedByRole { SENDER, HOST }

enum class SosResponseKind { SEEN, HELPING, NAVIGATING }

/**
 * Location at activation, written once (SOS-09). Null = no fix and no last-known location
 * ("location unavailable", Proposed).
 */
data class SosActivationLocation(
    val lat: Double,
    val lng: Double,
    val accuracyM: Float?,
    val tsMs: Long,
)

/** Per-member response record keyed by uid (ADR-09). Never changes incident status. */
data class SosResponse(
    val uid: Uid,
    val seenAtMs: Long? = null,
    val helpingAtMs: Long? = null,
    val navigatingAtMs: Long? = null,
)

/**
 * SOS incident. Created category-free after a confirmed 5-second countdown (SOS-01 Proposed);
 * the sender may later save [detailCategory] on the Active incident (U-08 Proposed).
 */
data class SosIncident(
    val incidentId: String,
    val senderUid: Uid,
    val senderName: String,
    val detailCategory: SosDetailCategory? = null,
    val activationLocation: SosActivationLocation?,
    val status: SosStatus = SosStatus.ACTIVE,
    val createdAtMs: Long,
    val endedAtMs: Long? = null,
    val endedByUid: Uid? = null,
    val endedByRole: SosEndedByRole? = null,
)
