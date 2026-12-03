package com.example.jalanterus.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.example.jalanterus.core.model.ApplyStatus
import com.example.jalanterus.core.model.RoundStatus
import com.example.jalanterus.core.model.RoundSummary

/** UX-01 R2: outcomes are text, never colour or sound alone. Live region so screen readers announce changes. */
@Composable
fun OutcomeText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    Text(text, style = style, modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** Readable round outcome, e.g. "Approved 3-2, 1 did not vote". [eligibleCount] is everyone allowed to vote. */
fun roundOutcomeText(round: RoundSummary, eligibleCount: Int, closedByHost: Boolean = false): String {
    val a = round.acceptCount
    val r = round.rejectCount
    val notVoted = (eligibleCount - a - r).coerceAtLeast(0)
    val tally = "$a-$r, $notVoted did not vote"
    val early = if (closedByHost) ". Closed early by host" else ""
    val base = when (round.status) {
        RoundStatus.OPEN -> "Voting open: $a accept, $r reject, $notVoted not voted yet"
        RoundStatus.APPROVED -> "Approved $tally$early"
        RoundStatus.REJECTED -> "Rejected $tally$early"
        RoundStatus.AWAITING_HOST -> "Tied $tally$early. Waiting for host"
        RoundStatus.KEPT -> "Kept current route (host decision after $a-$r tie)"
    }
    val apply = when (round.applyStatus) {
        ApplyStatus.APPLYING -> ". Updating route…"
        ApplyStatus.APPLIED -> ". Route updated"
        ApplyStatus.APPLY_FAILED -> ". Route update failed, host can retry"
        null -> ""
    }
    return base + apply
}

/** Countdown as text (UX-01): "12 s left", then "Closing…" until the backend finalizes the round. */
fun countdownText(expiresAtMs: Long, nowMs: Long): String {
    val left = expiresAtMs - nowMs
    return if (left > 0) "${(left + 999) / 1000} s left" else "Closing…"
}

/** UX-01 R3: plain-text reason for a rejected command. Codes from system design/04 §1. */
fun reasonText(reason: String): String = when (reason) {
    "AUTH_REQUIRED" -> "Please sign in again."
    "NOT_ACTIVE_MEMBER" -> "You are no longer in this room."
    "NOT_HOST" -> "Only the host can do that."
    "NOT_DRIVER" -> "Only the driver can approve or decline."
    "NOT_COPILOT" -> "You are no longer the co-pilot."
    "NOT_ELIGIBLE" -> "You can't vote in this round."
    "NOT_SOS_AUTHORITY" -> "Only the sender or the host can end this SOS."
    "ROUND_BUSY" -> "Another vote is already running. Try again when it closes."
    "ROUND_CLOSED" -> "This vote has already closed."
    "NOT_AWAITING_HOST" -> "This vote doesn't need a host decision."
    "VOTE_FINAL" -> "Your vote is already recorded and can't be changed."
    "PROPOSAL_NOT_PENDING" -> "This proposal was already decided."
    "SOS_NOT_ACTIVE" -> "This SOS has already ended."
    "CONFIRMATION_REQUIRED" -> "Tap again to confirm."
    "INVALID_DURATION" -> "Pick a duration between 15 and 120 seconds."
    "PLACE_UNRESOLVED" -> "Couldn't find that place. Try another suggestion or search manually."
    "PROVIDER_UNAVAILABLE" -> "Service unavailable right now. Please try again."
    "RATE_LIMITED" -> "Too many attempts. Please wait a moment."
    else -> "Couldn't complete that ($reason)."
}
