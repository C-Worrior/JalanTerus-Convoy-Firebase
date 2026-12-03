# 04 — Interfaces and command contracts

Back to [README](README.md). Sources: [Stack §5-10](../Stack.md), [PRD §5-8, §13](../JalanTerus-PRD.md).

**Read this first.** Command names are **illustrative logical operations** (Stack §5), not deployed function names, SDK methods, or guaranteed provider APIs. They may be grouped into a few deployed handlers per domain ([ADR-01](09-decisions-and-open-questions.md#proposed-architecture-decisions)). Field names are **Proposed**. Commands marked *(new)* are not in the Stack and are proposed by this package; each is listed in [09](09-decisions-and-open-questions.md).

## 1. Common contract rules

| Rule | Detail |
| --- | --- |
| Transport | Firebase callable functions over HTTPS (Proposed); task handlers via Firebase task queue functions; sweep via scheduled function |
| Authentication | Every callable requires a verified Firebase ID token. Identity is `auth.uid`; any client-supplied user ID is ignored (Stack §5) |
| Authorization guards | `requireAuth`, `requireActiveMember(roomId)`, `requireVerifiedMember(roomId)`, `requireHost(roomId)`, `requireDriver(sessionId)`, `requireCopilot(sessionId)` (Stack §4 `lib/auth.ts`) |
| Time | Server time is authoritative for every deadline and freshness check; client clocks are never trusted |
| Lazy finalization | Every voting/room command that reads a round past `expiresAt` while `open` finalizes it first (Stack §7) |
| Activity | Room commands update `meta/lastActivityAt` (Proposed) |
| Errors | `HttpsError` code plus stable `details.reason` (table below) |
| Idempotency | Every command is safe to retry: repeated calls return the existing result instead of creating a second record |
| Rate limits | **Decision required** for code lookup and discovery ([DR-05](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)); `RATE_LIMITED` reserved |

### Stable error categories (Proposed)

| HttpsError code | `reason` values |
| --- | --- |
| `unauthenticated` | `AUTH_REQUIRED` |
| `permission-denied` | `NOT_ACTIVE_MEMBER`, `NOT_VERIFIED`, `NOT_HOST`, `NOT_DRIVER`, `NOT_COPILOT`, `NOT_ELIGIBLE`, `NOT_SOS_AUTHORITY` |
| `not-found` | `ROOM_NOT_FOUND` (includes ended and deleted), `ROUND_NOT_FOUND`, `SESSION_NOT_FOUND`, `INCIDENT_NOT_FOUND`, `PROPOSAL_NOT_FOUND` |
| `failed-precondition` | `ROOM_ENDED`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `LINKS_DISABLED`, `ROUND_BUSY`, `ROUND_CLOSED`, `NOT_AWAITING_HOST`, `ROUTE_ALREADY_SET`, `ROUTE_OBSOLETE`, `SLOT_OCCUPIED`, `TOKEN_INVALID`, `SESSION_ENDED`, `PROPOSAL_NOT_PENDING`, `SOS_NOT_ACTIVE`, `CONFIRMATION_REQUIRED`, `PLACE_UNRESOLVED`, `VOICE_DISABLED`, `AI_SESSION_BUSY` |
| `already-exists` | `VOTE_FINAL` (a different choice after an accepted vote) |
| `invalid-argument` | `INVALID_FIX`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `INVALID_INPUT` |
| `resource-exhausted` | `RATE_LIMITED` |
| `unavailable` | `PROVIDER_UNAVAILABLE` (Routes, Places, ILMU, LiveKit, FCM); retryable |

## 2. Auth and room lifecycle

**createRoom** — caller: signed-in user (becomes host).
- Request: `name`, `settings.entryMode`, `fix {lat, lng, accuracy, ageMs, isMock}` (`ageMs` from the device's monotonic elapsed-realtime clock, never wall-clock time; see [ROOM-10](requirements/Convoy%20room%20entry%20and%20membership/ROOM-10.md)). All commands below use this fix shape.
- Checks: fix fresh (≤ 30 s), accurate (≤ 50 m), not mock (needed for the discovery index).
- Writes: `meta` (status active, hostUid, code, settings), `roomCodes/{code}`, `roomInvites/{inviteToken}` unless links disabled, `discoveryIndex/{roomId}`, host `verifiedMembers`, `participants` (role host), `userRooms`.
- Response: `roomId`, `code`, `inviteLink`.
- Idempotency: client request ID (Proposed) prevents duplicate rooms on retry. Errors: `LOCATION_*`, `INVALID_INPUT`.

**updateRoomSettings** — caller: host (`requireHost`).
- Request: `roomId`, optional `entryMode`, optional `fix` to re-index discovery location.
- Writes: `meta/settings`; links disabled -> delete `roomInvites` entry; re-enabled -> new token; fix -> rewrite `discoveryIndex`.
- Errors: `NOT_HOST`, `ROOM_ENDED`, `LOCATION_*`.

**leaveRoom** — caller: active member.
- Writes: `participants/{uid}.status = left`; delete own `locations/{uid}` and `presence/{uid}` (Proposed [ADR-07](09-decisions-and-open-questions.md#proposed-architecture-decisions)). Verified membership, votes, eligibility, and own SOS incidents are untouched (VOTE-03, SOS-10).
- Host leaving does not end the room (ROOM-09). Idempotent.

**rejoinRoom** — caller: verified member with Left status, or any verified member re-opening the app.
- Checks: `verifiedMembers/{uid}` exists, room active. **No** proximity or approval (ROOM-05).
- Writes: `participants/{uid}.status = active`. Response: room summary. Errors: `NOT_VERIFIED`, `ROOM_NOT_FOUND`.

**endRoom** — caller: host. Writes: two-phase end ([ADR-08](09-decisions-and-open-questions.md#proposed-architecture-decisions)): `meta/status = ended`, then deletion of all room data, indexes, `userRooms` entries, and the Storage folder. Idempotent.

## 3. Discovery and join

**findNearbyRooms** — caller: signed-in user.
- Request: `fix`. Checks: fix fresh, accurate, not mock.
- Reads: geohash ranges over `discoveryIndex` (geofire-common), filter by true distance ≤ about 200 m, then re-check each candidate host's live fix in `locations/{hostUid}` ([U-13](09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Response: list of `{roomId, name, code, hostDisplayName}`. **Never** coordinates (ROOM-07). No writes.

**requestJoin** — caller: signed-in user.
- Request: `roomRef` (one of `roomId` from discovery, `code`, `inviteToken` from link), `via`, `fix`, optional `integrityToken`.
- Resolution: `code` via `roomCodes`; `inviteToken` via `roomInvites` (missing -> `LINKS_DISABLED` or `ROOM_NOT_FOUND`).
- If caller is already verified -> treat as `rejoinRoom` and return `alreadyVerified` (ROOM-05).
- First join: validate entrant fix and host fix from `locations/{hostUid}`: each age ≤ `MAX_FIX_AGE_SEC` (30), accuracy ≤ `MAX_ACCURACY_M` (50), not mock; distance ≤ `MAX_JOIN_DISTANCE_M` (100) (ROOM-10).
- Entry setting: link entry rejected when `linkDisabled`; approval needed per entry-mode semantics ([U-01](09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Writes: approval needed -> `joinRequests/{uid}` pending with fix and distance; otherwise verify (multi-path: `verifiedMembers`, `participants` active, `userRooms`, `joinRequests` approved).
- Response: `{status: verified | pending | alreadyVerified, roomId}`.
- Idempotency: repeated request while pending returns pending; while verified returns alreadyVerified.
- Errors: `ROOM_NOT_FOUND`, `ROOM_ENDED`, `LINKS_DISABLED`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `RATE_LIMITED`.

**approveJoin** / **acceptAll** — caller: host.
- Request: `roomId`, `uid` (approveJoin) or none (acceptAll).
- Writes: for each pending request, verify (same multi-path as above). Approval does not repeat proximity; proximity was validated at request time.
- Idempotent: already-approved requests are skipped. Errors: `NOT_HOST`, `ROOM_ENDED`.
- Declining or expiring a pending request is not specified ([U-20](09-decisions-and-open-questions.md#newly-identified-unknowns)).

## 4. Shared route

**setInitialRoute** — caller: host. Request: `roomId`, `destination {placeId}`, `stops[]`, `travelMode`.
- Checks: `route` absent (VOTE-10), host fix available for origin.
- Calls Routes API `computeRoutes` (route token requested where supported, Feasibility gate S1); writes `route` version 1 by transaction.
- Errors: `NOT_HOST`, `ROUTE_ALREADY_SET`, `PROVIDER_UNAVAILABLE`, `HOST_LOCATION_UNAVAILABLE`.

**applyApprovedRoute** (internal) — invoked after Approved. Sets `applyStatus = applying`; origin = host's latest valid fix (NAV-05); computes route; transaction on `route` (version must equal `baseRouteVersion`); on success `applyStatus = applied`, `appliedRouteVersion`; on provider failure `applyFailed` and enqueue an automatic retry task. Releases `activeRoundId` on Applied or Apply Failed (Stack §7). Repeated apply for the same round is a no-op.

**retryRouteApply** — caller: host, or backend retry task. Request: `roomId`, `roundId`. Checks: round `applyFailed`; `route.version == baseRouteVersion` else `ROUTE_OBSOLETE`. Reuses the approved decision; never opens a vote (VOTE-13).

## 5. Voting

**startVote** — caller: active member (`source = member`) or the assistant core (`source = ai`).
- Request: `roomId`, `change {type, placeId, stopIndex?}` **or** `recommendationRef {sessionId, recommendationId}` (Proposed: submits a stored AI recommendation as `source = ai`, see [AI-05](requirements/AI%20destination%20assistant/AI-05.md)), `mode` (`timed` | `free`), `durationSec` (default 30, 15-120).
- Exactly-once for recommendations: transaction on the recommendation's `proposalId`; a repeat returns the existing round.
- Checks: change resolves to a real place (Places); duration and mode valid; lazily finalize any expired active round.
- Transaction: claim `meta/activeRoundId` (busy -> `ROUND_BUSY` with `currentRoundId`).
- Writes: `proposals/{id}`, `rounds/{id}/meta` (status open, `openedAt` = now, `expiresAt` = now + duration, `baseRouteVersion`), `eligibleVoters` = verified members with active participation, and for `source = member` the proposer's Accept in `votes/{uid}` (VOTE-01); none for `ai` (AI-07). Adds a voice speaking exception if voice is enabled (VOICE-04).
- Side effect: enqueue `finalizeVote` at `expiresAt`.
- Errors: `NOT_ACTIVE_MEMBER`, `ROUND_BUSY`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `PLACE_UNRESOLVED`.

**castVote** — caller: signed-in user on the frozen list.
- Request: `roomId`, `roundId`, `choice` (`accept` | `reject`).
- Transaction on `rounds/{roundId}`: status open AND now < `expiresAt` AND uid in `eligibleVoters` AND `votes/{uid}` absent -> write `{choice, acceptedAt}`.
- Retry with same choice -> success no-op. Different choice -> `VOTE_FINAL` (VOTE-03). Not on list -> `NOT_ELIGIBLE` (VOTE-04). After deadline -> lazily finalize and return `ROUND_CLOSED` with outcome.
- Authorization uses the frozen list plus verified membership; active participation is not required by the backend ([U-06](09-decisions-and-open-questions.md#newly-identified-unknowns)).

**endVote** — caller: host. Free Control only (VOTE-06). Request: `roomId`, `roundId`. Finalizes now with `closedBy = host`. Errors: `NOT_HOST`, `ROUND_CLOSED`, `INVALID_MODE` (timed round).

**finalizeVote** (task, also called lazily) — Transaction: if open and (now ≥ `expiresAt` or host early close): tally valid votes; Accept > Reject -> approved; Reject > Accept -> rejected; equal (including 0-0) -> awaitingHost with `awaitingHostExpiresAt` = now + 2 min and enqueue `expireAwaitingHost`. Approved -> `applyApprovedRoute`. Rejected -> release slot. Not open -> no-op. Removes the round's voice exception when the round leaves open/awaitingHost.

**resolveInconclusiveVote** — caller: host. Request: `roomId`, `roundId`, `decision` (`approve` | `keep`). Checks: status awaitingHost and now < `awaitingHostExpiresAt`, else `NOT_AWAITING_HOST`. approve -> approved -> apply. keep -> kept, release slot.

**expireAwaitingHost** (task) — If still awaitingHost: set kept, release slot (VOTE-12). Otherwise no-op.

### Most important cross-system interaction: round to applied route

```mermaid
sequenceDiagram
    participant MA as Member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    participant RA as Routes API
    MA->>Fn: startVote(change, mode, durationSec)
    Fn->>DB: Txn claim meta/activeRoundId, freeze eligibleVoters, expiresAt
    Fn->>TQ: enqueue finalizeVote at expiresAt
    Fn-->>MA: roundId, expiresAt
    MA->>Fn: castVote(choice)
    Fn->>DB: Txn on round: write votes/uid if open, eligible, absent, now before expiresAt
    alt task arrives first
        TQ->>Fn: finalizeVote(roundId)
    else member command after expiresAt
        MA->>Fn: any room command
        Note over Fn: lazy finalization
    end
    Fn->>DB: Txn open to approved, rejected, or awaitingHost
    opt approved
        Fn->>DB: applyStatus applying
        Fn->>RA: computeRoutes(origin host fix, stops, destination)
        alt route computed
            Fn->>DB: Txn route version base to base+1, applyStatus applied, release slot
        else provider failure
            Fn->>DB: applyStatus applyFailed, release slot, keep old route
            Fn->>TQ: enqueue automatic retry
        end
    end
    DB-->>MA: listeners deliver outcome and route version
```

A duplicate or late `finalizeVote` finds the round already closed and changes nothing; votes are judged against `expiresAt`, not task arrival.

## 6. Co-Pilot

**createCopilotSession** — caller: signed-in driver in Solo Mode. Writes `meta` (driverUid, status openSlot, tokenVersion 1), `joinToken`. Response: `sessionId`, `joinToken` (QR payload = sessionId + token).

**getCopilotJoinToken** *(new, [U-21](09-decisions-and-open-questions.md#newly-identified-unknowns))* — caller: driver. Returns the current token when status is openSlot, so the driver can show a fresh QR after a reissue without the token ever being client-readable in RTDB.

**joinCopilot** — caller: signed-in user scanning QR. Request: `sessionId`, `joinToken`. Transaction on `copilotSessions/{s}`: token matches AND `copilotUid` null AND status not ended -> set `copilotUid`, status occupied, clear token. Errors: `TOKEN_INVALID`, `SLOT_OCCUPIED`, `SESSION_ENDED`. Convoy membership is never consulted (CP-06). Retry by the same uid after success returns success.

**proposeCopilotChange** — caller: current co-pilot (`copilotUid == auth.uid`). Request: `sessionId`, `change`. Writes proposal pending (older pending proposals superseded, Proposed). Errors: `NOT_COPILOT`, `SESSION_ENDED`.

**approveCopilotChange** — caller: driver. Request: `sessionId`, `proposalId`, `decision` (`approve` | `decline`; decline is Proposed). Sets proposal status. On approve the driver app applies the change in its Navigation SDK and writes `copilotSessions/{s}/route`. Errors: `NOT_DRIVER`, `PROPOSAL_NOT_PENDING`.

**leaveCopilot** (co-pilot) / **removeCopilot** (driver) — clear `copilotUid`, status openSlot, generate new `joinToken`, increment `tokenVersion` (CP-07). **endCopilot** (driver) — status ended, clear token. All idempotent. Network drops do nothing (CP-08).

## 7. AI assistant

**sendAssistantMessage** — caller: active member.
- Request: `roomId`, `sessionId?` (absent = start session), `text?` or `audio?` (speech input; formats **TBD**, S2).
- Checks: one active AI session per room (Proposed, `AI_SESSION_BUSY`, [U-11](09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Flow: optional ILMU STT -> append member message -> ILMU chat with stage (category first, then preferences) -> if the model proposes a place, Places Text Search must return a place ID, else the assistant says it could not verify and offers another suggestion or manual search (AI-09) -> append assistant message -> ILMU TTS once, save to Cloud Storage, store `speechPath` (AI-08) -> for a resolved recommendation call voting core `startVote(source = ai)`.
- Response: message IDs, optional `roundId`. Errors: `NOT_ACTIVE_MEMBER`, `PROVIDER_UNAVAILABLE`, `PLACE_UNRESOLVED`, `ROUND_BUSY` (recommendation stored but not yet proposed).
- Idempotency: client message ID (Proposed) prevents duplicate messages and duplicate speech on retry.

**getAssistantSpeech** — caller: active member. Request: `roomId`, `sessionId`, `messageId`. Response: short-lived signed URL (lifetime **TBD**). Errors: `NOT_ACTIVE_MEMBER`, `not-found`.

**closeAssistantSession** *(new, [U-11](09-decisions-and-open-questions.md#newly-identified-unknowns))* — caller: active member. Sets session closed; removes its voice speaking exception.

## 8. Music

No backend command is required for MUSIC-06. The host app writes `rooms/{r}/music` directly (Rules: host only). Spotify calls happen on the host device (Section 12).

## 9. SOS and notifications

**createSOS** — caller: active member. Request: `roomId`, `type`, `location`, client incident ID (Proposed idempotency key). Writes `sos/{incidentId}` (active, activation location). Side effect: one FCM high-priority message per other member's registered tokens (SOS-08); invalid tokens removed. Response: `incidentId`.

**respondToSOS** — caller: active member. Request: `roomId`, `incidentId`, `response` (`seen` | `helping` | `navigating`). Writes `sosResponses/{incidentId}/{uid}`. Never changes status (SOS-03).

**endSOS** — caller: sender, or host with `hostConfirmed: true`. Request: `roomId`, `incidentId`, `outcome` (`resolved` | `cancelled`), `hostConfirmed?`. Transaction active -> outcome. Errors: `NOT_SOS_AUTHORITY` (other member), `CONFIRMATION_REQUIRED` (host without flag), `SOS_NOT_ACTIVE` (already ended: returns final status). Sender with Left participation: [U-05](09-decisions-and-open-questions.md#newly-identified-unknowns).

**registerPushToken** — owner; may be a direct client write to `users/{uid}/pushTokens` (Stack §5).

**FCM message (Proposed)** — high priority, SOS channel; data `{type: "sos", roomId, incidentId}`; visible text names room and sender but no coordinates. Tap -> deep link -> app loads current incident from RTDB, including if resolved.

## 10. Optional voice (if Walkie-Talkie ships)

**issueVoiceToken** — caller: active member; voice enabled. Returns a LiveKit participant token whose publish grant reflects effective permission ([ADR-05](09-decisions-and-open-questions.md#proposed-architecture-decisions)). Errors: `VOICE_DISABLED`, `NOT_ACTIVE_MEMBER`.

**updateSpeakingPermissions** — caller: host (enable/disable feature, Mute All on/off), or backend (add/remove exceptions on round or AI session start/end). Writes `voice`; calls LiveKit server API to update participants' publish permission. Never publishes or unmutes a microphone (VOICE-04).

## 11. Maintenance

**sweepExpiredRooms** (scheduled hourly) — Enumerate Active rooms via `discoveryIndex` keys; compute inactivity ([U-03](09-decisions-and-open-questions.md#newly-identified-unknowns)); end rooms inactive ≥ 24 h using the `endRoom` deletion path. Idempotent.

## 12. Client direct RTDB access and Security Rules obligations

| Path | Client read | Client write | Rules obligation (Proposed) |
| --- | --- | --- | --- |
| `rooms/{r}/locations/{uid}` | active members | owner while active | `auth.uid == $uid`; owner participation active; fields `lat`, `lng`, `heading`, `accuracy` numeric in range; `ts == now` (server timestamp); `mock == false`; no other fields |
| `rooms/{r}/presence/{uid}` | active members | owner while active | `auth.uid == $uid`; `state` in allowed set; `lastChanged == now`; verify `onDisconnect` behaviour in emulator |
| `rooms/{r}/music` | active members | host | `auth.uid == meta.hostUid`; allowed fields only; no token fields |
| `users/{uid}/pushTokens` | owner | owner | `auth.uid == $uid` |
| `copilotSessions/{s}/route` | driver, co-pilot | driver | `auth.uid == meta.driverUid` |
| `copilotSessions/{s}/meta`, `proposals` | driver, co-pilot | none | read if `auth.uid` is driver or current co-pilot |
| `userRooms/{uid}` | owner | none | — |
| All other `rooms/{r}` subtrees | active members (joinRequests: host and own entry; verifiedMembers/participants: also own entry) | none | Backend-only writes |
| `roomCodes`, `roomInvites`, `discoveryIndex`, `copilotSessions/{s}/joinToken` | none | none | Deny all |
| Cloud Storage | none | none | Deny all; signed URLs only |

Location updates never call a function (Stack §5).

## 13. Provider calls (backend unless noted)

| Provider call | Caller | Purpose | Gate |
| --- | --- | --- | --- |
| Routes API `computeRoutes` with route token where supported | `setInitialRoute`, apply core | Canonical route, polyline, ETA | S1 |
| Places API (New) Text Search | `startVote`, assistant | Place ID grounding | AI-09 |
| Places SDK autocomplete/details | App | User place search | — |
| Navigation SDK set destinations, optional route token | App | Guidance | S1 |
| ILMU chat, STT, TTS | assistant | Conversation and speech | S2 |
| Spotify Accounts PKCE, Web API playlist/player, App Remote | Host app | Host music control | S3 |
| FCM HTTP v1 send | `createSOS` | Notification attempt | S4 |
| Cloud Tasks enqueue/dispatch | voting | Deadline backstop | S5 |
| LiveKit server API (tokens, participant permissions) | voice | Optional voice | C-01 |
| Play Integrity verdict | `requestJoin` (optional) | Tamper signal | Optional |

Exact request/response fields of provider APIs must be taken from current official documentation at implementation time ([08](08-integrations-and-feasibility-gates.md)).
