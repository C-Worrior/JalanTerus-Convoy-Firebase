package com.example.jalanterus.data.room

import com.example.jalanterus.core.model.LatLng
import com.example.jalanterus.core.model.LocationFix
import com.example.jalanterus.core.model.Uid

/**
 * DEMO/TEST ONLY. Fixed users and coordinates matching AH-SENG-Development-Guide.md §7.
 */
object RoomFixtures {
    const val HOST_UID: Uid = "host"
    const val MEMBER_1_UID: Uid = "m1"
    const val MEMBER_2_UID: Uid = "m2"
    const val NEWCOMER_UID: Uid = "newcomer"

    val DISPLAY_NAMES: Map<Uid, String> = mapOf(
        HOST_UID to "Host (Aiman)",
        MEMBER_1_UID to "Member 1 (Siti)",
        MEMBER_2_UID to "Member 2 (Mei Ling)",
        NEWCOMER_UID to "Newcomer (Hafiz)",
    )

    // Meeting point at KLCC; northward offsets give exact Haversine test distances.
    val HOST_POS = LatLng(3.1579, 101.7116)
    val POS_50M = LatLng(3.1579 + 0.0004497, 101.7116)
    val POS_99M = LatLng(3.1579 + 0.0008903, 101.7116)
    val POS_100M = LatLng(3.1579 + 0.0008993, 101.7116)
    val POS_101M = LatLng(3.1579 + 0.0009084, 101.7116)
    val POS_150M = LatLng(3.1579 + 0.0013490, 101.7116)
    val POS_250M = LatLng(3.1579 + 0.0022483, 101.7116)
    val POS_5KM = LatLng(3.1579 + 0.0450000, 101.7116)

    fun freshEntrantFix(
        position: LatLng = POS_50M,
        accuracyM: Float = 10f,
        ageMs: Long = 2_000L,
        isMock: Boolean = false,
    ) = EntrantFix(
        position = position,
        accuracyM = accuracyM,
        ageMs = ageMs,
        isMock = isMock,
    )

    fun freshLocationFix(
        nowMs: Long,
        position: LatLng = HOST_POS,
        accuracyM: Float = 10f,
        ageMs: Long = 2_000L,
        headingDeg: Float? = 0f,
        isMock: Boolean = false,
    ) = LocationFix(
        position = position,
        headingDeg = headingDeg,
        accuracyM = accuracyM,
        tsMs = nowMs - ageMs,
        isMock = isMock,
    )
}