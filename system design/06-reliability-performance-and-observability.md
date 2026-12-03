# 06 — Reliability, performance, and observability

Back to [README](README.md). Sources: [PRD §8, §11-13](../JalanTerus-PRD.md), [Stack §7, §9.4, §13](../Stack.md). Only source-backed targets are stated. Every unmeasured latency, battery, capacity, or retention target is **TBD**.

## 1. Consistency model

| Data | Consistency approach |
| --- | --- |
| Round status, votes, route, Co-Pilot slot, SOS status | Single writer (Cloud Functions) using RTDB transactions; clients read via listeners; eventual convergence after reconnect (PRD §11) |
| Locations, presence | Last-writer-wins per owner; timestamps distinguish live from last-known |
| Music metadata | Last-writer-wins by host device |
| Device-local state | Not synchronized by design |

Clients never display an unconfirmed local action as a final shared decision. States shown: *Sending...* (command in flight), *Closing...* (between `expiresAt` and recorded outcome), *Applying...* / *Apply Failed* (route), *Reconnecting...* (RTDB offline).

## 2. Retries, idempotency, and late or duplicate work

| Situation | Behaviour | Source |
| --- | --- | --- |
| Client retries a command after timeout | Same result returned; uid-keyed records and transactions prevent duplicates | Stack §6-7 |
| Duplicate `castVote` with same choice | No-op success | VOTE-03 |
| `castVote` with different choice | Rejected `VOTE_FINAL` | VOTE-03 |
| Vote arrives after `expiresAt` | Rejected; round lazily finalized; closed result returned | PRD §13 |
| `finalizeVote` task late | Votes already judged against `expiresAt`; lazy finalization may have closed it; task no-op | Stack §7 |
| `finalizeVote` task duplicated | Transaction sees non-open status; no-op | S5 |
| `expireAwaitingHost` after host decided | No-op | VOTE-12 |
| Route calculation fails | `applyFailed`; previous route stays; automatic retry task; host manual retry; retry refused as `ROUTE_OBSOLETE` if version changed | VOTE-13 |
| Route apply repeated | Version check makes it a no-op | Stack §7 |
| Concurrent proposals | One wins the `activeRoundId` transaction; others `ROUND_BUSY` | VOTE-11 |
| Concurrent QR scans | One wins slot transaction; other `SLOT_OCCUPIED` | CP-02 |
| `createSOS` retried | Client incident ID makes it idempotent (Proposed); one notification attempt per incident | SOS-08 |
| `endRoom` or sweep partially fails | Re-run completes deletion (idempotent) | ROOM-08 |
| Automatic route-apply retry count and backoff | **TBD**; must stop once the route version changes | — |

## 3. Reconnect behaviour

1. RTDB client reconnects and listeners resynchronize current state.
2. Presence writes `connected` and re-registers `onDisconnect`.
3. On app launch the app reads `userRooms/{uid}` and calls `rejoinRoom` where needed; no proximity or approval (ROOM-05/06).
4. Active round: the app shows the vote controls only if the uid is in `eligibleVoters` and server time is before `expiresAt` (VOTE-03/04).
5. Co-Pilot: network drop does not release the slot (CP-08); the app re-attaches to `copilotSessions/{s}`.
6. SOS: incidents load from RTDB regardless of notification state.

## 4. Task execution and deadlines

- `expiresAt` controls vote validity. A delayed finalizer never extends the window; a repeated finalizer never applies twice (Stack §7).
- Lazy finalization in room commands closes rounds promptly when members are active; the Cloud Tasks finalizer is the backstop when nobody acts.
- Android countdowns are display-only, driven by server `expiresAt` and a server-time offset (Proposed).
- Dispatch delay distribution is unknown until spike S5. If Cloud Tasks proves unsuitable, fallback is lazy finalization plus a shorter backstop schedule (Stack §13).

## 5. Room expiry

Hourly `sweepExpiredRooms` ends rooms with no member presence or location activity for 24 hours. Derived bound: a room ends between 24 h and about 25 h after its last activity (24 h + one sweep interval + run time). The sweep is idempotent and resumes partial deletions ([ADR-08](09-decisions-and-open-questions.md#proposed-architecture-decisions)).

## 6. Provider outage isolation

| Provider down | Still works | Degrades |
| --- | --- | --- |
| ILMU | Map, navigation, voting with manual proposals, SOS | AI messages and speech fail with retry and manual search offer (PRD §13) |
| Routes API | Current route stays active | Initial route and approved changes go to Apply Failed with retry |
| Places API | Existing route | AI recommendations cannot become proposals (AI-09); manual search via SDK may also fail |
| Spotify | Everything else | Music unavailable message; no fake playback (PRD §13) |
| LiveKit | All core features through buttons/text (VOICE-05) | Walkie-Talkie unavailable |
| FCM | In-app SOS through RTDB listeners | Background notification attempts may fail; no delivery claim |
| Cloud Tasks | Lazy finalization | Rounds in idle rooms close only on the next room command |

## 7. Location freshness

- Target: about 3-5-second connected updates under supported conditions (LOC-02); working assumption about 4 s (PRD §11.1).
- Markers show last-updated/stale state when updates stop; the stale threshold is **TBD** ([U-10](09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Battery and network impact must be measured before any wider guarantee (PRD §11). OEM battery managers common in Malaysia (Xiaomi, Oppo, Vivo) are in the device matrix; users are guided to exempt the app where needed.

## 8. Notifications

FCM is a delivery **attempt**, not proof of receipt. Spike S4 records results per state (foreground, background, locked, swiped away, force-stopped, offline then online, notifications denied) on one stock-Android phone and one Xiaomi, Oppo, or Vivo phone. Force-stopped delivery is expected to fail on Android. With notifications denied, the app shows active SOS incidents on open.

## 9. Quality-attribute scenarios

| ID | Stimulus | Environment | Response | Measure |
| --- | --- | --- | --- | --- |
| QS-01 | Vote submitted after `expiresAt`, finalizer task not yet run | Normal | Vote rejected | 0 late votes accepted (PRD §11) |
| QS-02 | Voter retries after reconnect | Flaky network | One vote counted | 0 duplicates (AT-08) |
| QS-03 | Routes API fails during apply | Provider outage | Old route visible; Apply Failed; retry applies once | AT-35 |
| QS-04 | Verified member reconnects 5 km away | Normal | Room restored without approval | AT-04; restore time **TBD** |
| QS-05 | Group drives with app foregrounded | Supported device | Positions update about every 3-5 s | Measured interval **TBD** (AT-05) |
| QS-06 | SOS created while member's app is backgrounded | Varies | Notification attempt; tap opens current incident | Recorded per S4; no guarantee |
| QS-07 | ILMU unavailable | Provider outage | Map, voting, SOS usable | Functional pass (PRD §11) |
| QS-08 | Host offline during tied round | Host disconnected | Kept after 2 minutes | AT-30, AT-34 |
| QS-09 | Room idle 24 h | No activity | Room ended and data deleted | Within about 25 h (derived) |
| QS-10 | Two co-pilots scan simultaneously | Concurrent | Exactly one claims slot | AT-14 |
| QS-11 | Approved decision to visible route on connected devices | Normal | New version rendered | Latency **TBD** (PRD §12 metric) |

## 10. Sizing (working assumptions, not commitments)

Inputs (PRD §11.1, Adopted default sizing): N = 20 members/room, R = 50 concurrent rooms, interval i = 4 s, trip T = 12 h.

| Quantity | Derivation | Result |
| --- | --- | --- |
| Location writes per room | N / i = 20 / 4 | 5 writes/s (≈ 300/min, matches PRD) |
| Location writes total | R × N / i | 250 writes/s |
| Listener deliveries per room | N × (N − 1) / i = 20 × 19 / 4 | 95 events/s |
| Listener deliveries total | R × 95 | 4,750 events/s |
| Concurrent RTDB connections | R × N | about 1,000 |
| Writes per member per trip | T × 3600 / i | 10,800 |
| Writes per full room per trip | N × 10,800 | 216,000 |
| Rounds per room | 1 active at a time (VOTE-11) | task load negligible |
| SOS | design for at least 3 concurrent per room | small FCM fan-out (≤ 19 members each) |

Bandwidth and cost require a measured payload size per location record (**TBD**) and current RTDB/Maps pricing; check against current RTDB limits documentation before pilot. Each listener delivery cost depends on payload; keep location records to the fields in [03](03-data-model-and-erd.md).

## 11. Observability (Proposed)

**Backend:** structured Cloud Logging entries per command with `command`, `roomId` (or hashed), `reason`, latency, outcome. Logs must not contain coordinates, AI transcripts, audio, or tokens. Proposed alerts (thresholds **TBD**): function error rate, task queue backlog or failures, sweep failures, Apply Failed rate, FCM invalid-token rate, provider error rate.

**Product metrics (PRD §12):** aggregate events only.

| Event | Fields (no coordinates, voice, or transcripts) | Metric |
| --- | --- | --- |
| `room_join_result` | outcome, reason, via, entry mode, latency | Room entry success, join time |
| `room_reconnect_result` | outcome, latency | Reconnection success, recovery time |
| `vote_closed` | outcome, mode, duration, eligible count, accept/reject/absent counts, closedBy | Voting integrity |
| `route_applied` / `route_apply_failed` | latency from decision, attempt count, reason | Route update latency |
| `ai_recommendation_result` | approved/rejected, rounds to decision, place resolved | AI decision usefulness |
| `copilot_access_ended` | reason (leave, removal, end) | Co-Pilot completion |
| `sos_resolved` | outcome, endedByRole, duration | SOS drill completion |
| `sos_notification_attempt` | count sent, count invalid tokens | SOS delivery attempts (not receipt) |
| `non_voice_task_completed` | task type | Non-voice completion |

Analytics tool and retention: **Decision required** ([DR-08](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)).

## 12. Recovery UX summary

| Condition | UI |
| --- | --- |
| Missing/stale/inaccurate/mock fix at first join | Retry state explaining what to fix; no entry (ROOM-10) |
| Too far | Move-closer message (ROOM-02) |
| Busy room | Busy message naming the current round (VOTE-11) |
| Deadline passed | Closing..., then result |
| Apply Failed | Previous route kept; banner; host Retry button (VOTE-13) |
| Host offline | Host offline indicator; host-only actions unavailable (ROOM-09) |
| Room ended | "Room ended or no longer available" ([U-14](09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Provider failure | Feature-level error with retry; text/buttons remain |
| Used QR | Clear rejection; driver shows fresh QR (CP-07) |
