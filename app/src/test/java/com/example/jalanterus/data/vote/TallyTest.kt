package com.example.jalanterus.data.vote

import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.VoteChoice
import org.junit.Assert.assertEquals
import org.junit.Test

class TallyTest {

    // --- AT-07 / VOTE-07 required boundary cases ---

    @Test
    fun zeroToZero_isAwaitingHost() {
        val eligible = setOf("host", "m1", "m2")
        val result = Tally.evaluate(eligible, emptyMap())

        assertEquals(0, result.acceptCount)
        assertEquals(0, result.rejectCount)
        assertEquals(3, result.absentCount)
        assertEquals(RoundStatus.AWAITING_HOST, result.outcome)
    }

    @Test
    fun oneToOneTie_isAwaitingHost() {
        val eligible = setOf("host", "m1", "m2")
        val votes = mapOf(
            "host" to VoteChoice.ACCEPT,
            "m1" to VoteChoice.REJECT,
        )
        val result = Tally.evaluate(eligible, votes)

        assertEquals(1, result.acceptCount)
        assertEquals(1, result.rejectCount)
        assertEquals(1, result.absentCount)
        assertEquals(RoundStatus.AWAITING_HOST, result.outcome)
    }

    @Test
    fun oneToZero_isApproved() {
        val eligible = setOf("host", "m1", "m2", "m3")
        val votes = mapOf("m1" to VoteChoice.ACCEPT)
        val result = Tally.evaluate(eligible, votes)

        assertEquals(1, result.acceptCount)
        assertEquals(0, result.rejectCount)
        assertEquals(3, result.absentCount)
        assertEquals(RoundStatus.APPROVED, result.outcome)
    }

    @Test
    fun zeroToOne_isRejected() {
        val eligible = setOf("host", "m1", "m2", "m3")
        val votes = mapOf("m1" to VoteChoice.REJECT)
        val result = Tally.evaluate(eligible, votes)

        assertEquals(0, result.acceptCount)
        assertEquals(1, result.rejectCount)
        assertEquals(3, result.absentCount)
        assertEquals(RoundStatus.REJECTED, result.outcome)
    }

    @Test
    fun eightEligible_threeAcceptTwoRejectThreeAbsent_isApproved() {
        // Required PRD / AT-07 example: no quorum or majority-of-all-members requirement.
        val eligible = setOf("u1", "u2", "u3", "u4", "u5", "u6", "u7", "u8")
        val votes = mapOf(
            "u1" to VoteChoice.ACCEPT,
            "u2" to VoteChoice.ACCEPT,
            "u3" to VoteChoice.ACCEPT,
            "u4" to VoteChoice.REJECT,
            "u5" to VoteChoice.REJECT,
        )
        val result = Tally.evaluate(eligible, votes)

        assertEquals(3, result.acceptCount)
        assertEquals(2, result.rejectCount)
        assertEquals(3, result.absentCount)
        assertEquals(RoundStatus.APPROVED, result.outcome)
    }

    @Test
    fun eightEligible_twoAcceptThreeRejectThreeAbsent_isRejected() {
        // Required AT-07 rejection case.
        val eligible = setOf("u1", "u2", "u3", "u4", "u5", "u6", "u7", "u8")
        val votes = mapOf(
            "u1" to VoteChoice.ACCEPT,
            "u2" to VoteChoice.ACCEPT,
            "u3" to VoteChoice.REJECT,
            "u4" to VoteChoice.REJECT,
            "u5" to VoteChoice.REJECT,
        )
        val result = Tally.evaluate(eligible, votes)

        assertEquals(2, result.acceptCount)
        assertEquals(3, result.rejectCount)
        assertEquals(3, result.absentCount)
        assertEquals(RoundStatus.REJECTED, result.outcome)
    }

    @Test
    fun votesOutsideFrozenEligibleList_areIgnored() {
        val eligible = setOf("host", "m1")
        val votes = mapOf(
            "host" to VoteChoice.ACCEPT,
            "newcomer1" to VoteChoice.REJECT,
            "newcomer2" to VoteChoice.REJECT,
        )
        val result = Tally.evaluate(eligible, votes)

        assertEquals(1, result.acceptCount)
        assertEquals(0, result.rejectCount)
        assertEquals(1, result.absentCount)
        assertEquals(RoundStatus.APPROVED, result.outcome)
    }
}