# Proposals and voting — feature design (VOTE-01 to VOTE-13)

Feature-level view of the whole voting capability: one end-to-end sequence and one architecture diagram covering every voting requirement. Detailed per-requirement designs are in this folder: [VOTE-01](VOTE-01.md) · [VOTE-02](VOTE-02.md) · [VOTE-03](VOTE-03.md) · [VOTE-04](VOTE-04.md) · [VOTE-05](VOTE-05.md) · [VOTE-06](VOTE-06.md) · [VOTE-07](VOTE-07.md) · [VOTE-08](VOTE-08.md) · [VOTE-09](VOTE-09.md) · [VOTE-10](VOTE-10.md) · [VOTE-11](VOTE-11.md) · [VOTE-12](VOTE-12.md) · [VOTE-13](VOTE-13.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Proposals and voting (including shared route application) |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.4; rules 4-8 in §5.1; §8 state model; §13; §16 D-04, D-05 |
| Stack source | [Stack.md](../../../Stack.md) §5 (voting commands), §7 (voting implementation contract), §13 spike S5 |
| Overall status | Confirmed core capability; VOTE-10 to VOTE-13 are adopted defaults; deadline backstop depends on **Feasibility gate S5** |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| VOTE-01 | Let any member propose a destination or stop change. Record a member-proposer's acceptance as that person's one vote. Do not apply a proposal immediately. | Confirmed |
| VOTE-02 | Freeze eligible member IDs when the round opens. Drivers and passengers receive equal voting rights, one counted vote per eligible person. | Confirmed |
| VOTE-03 | Preserve eligibility and submitted votes after departure or connection loss. An eligible returning member may vote before closure; reconnection must not create a duplicate vote. A submitted vote cannot be changed. | Confirmed + adopted default |
| VOTE-04 | Exclude members outside the frozen list from that round, even if they join or reconnect while it is open. They may participate in the next round. | Confirmed |
| VOTE-05 | Every round has a finite deadline, default 30 seconds; another duration can be selected before opening through voice and on-screen controls. The proposer selects Timed or Free Control and 15-120 seconds. | Confirmed + adopted default; gate S5; voice path U-02 |
| VOTE-06 | Timed closure and Free Control. In Free Control only the host may close early (DONE VOTE / End Voting); the deadline still closes it otherwise. | Confirmed; gate S5 |
| VOTE-07 | Accept greater than Reject approves; Reject greater than Accept rejects; abstentions and missing responses count for neither; no turnout or majority quota. | Confirmed |
| VOTE-08 | A tied or inconclusive result lets the host approve or retain the route; the current route stays until a decision is applied. | Confirmed |
| VOTE-09 | An approved proposal updates shared destination/stops, route, and ETA; a rejection leaves the route unchanged; a clear rejection cannot be overridden. | Confirmed |
| VOTE-10 | The host sets the room's first destination and stops directly, without a vote. All later changes use proposals. | Adopted default |
| VOTE-11 | At most one active round per room (Open or Awaiting Host); a new proposal gets a busy response naming the current round. | Adopted default |
| VOTE-12 | Awaiting Host expires after 2 minutes without a host decision; outcome Kept; route retained; proposals allowed again. | Adopted default; gate S5 |
| VOTE-13 | Approved -> Applying; success publishes a new route version (Applied); failure is Apply Failed with previous route kept, automatic backend retry, and host manual retry; retries never open a new vote. | Adopted default |

Required example (PRD): eight eligible voters, three Accept, two Reject, three non-responses means **approval**.

## Purpose and scope

- **User need:** any member can suggest a stop or new destination; the group decides fairly and quickly; ties do not stall the convoy; a provider failure never makes phones disagree about the active route.
- **Actors:** proposing member (any active member, host included); eligible voters; host (initial route, Free Control early close, tie-break, manual retry); Cloud Functions (`voting` handlers, finalizer, apply core); Cloud Tasks (deadline and retry backstop); Routes API; the assistant core (AI proposals, see AI feature).
- **Triggers:** host sets the first route; member taps Propose; members vote; deadline passes or host closes early; tie; route calculation succeeds or fails; retry timer or host Retry.
- **Preconditions:** room Active; proposer Active; for proposals, a route already exists (U-28); one active round at most.
- **Postconditions:** each round closes exactly once with a recorded tally and outcome; at most one counted vote per eligible uid; approved changes publish exactly one new route version; the previous route stays authoritative until then.
- **Out of scope:** indefinitely open rounds (PRD §4.2); vote editing; weighting by role or vehicle; queuing proposals; AI proposal conversation (AI feature); Co-Pilot proposals (no voting).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | `setInitialRoute` only by the host and only when `route` is absent (create-if-absent transaction); afterwards `ROUTE_ALREADY_SET`. | VOTE-10 | Cloud Functions |
| R2 | `startVote` requires Active participation and a resolvable place (`setDestination`, `addStop`, `removeStop`, **Proposed** U-12). A member proposal writes `votes/{proposerUid} = accept`; an AI proposal writes no vote (AI-07). Nothing is applied at proposal time. | VOTE-01 | `startVote` |
| R3 | `eligibleVoters` = verified members with Active participation at open; written once; never changed by joins, leaves, or disconnects. One vote per uid, equal weight. | VOTE-02, VOTE-04 | `startVote`, `castVote` |
| R4 | One slot `meta/activeRoundId`, claimed by transaction (null -> roundId) and released only by transaction (roundId -> null if equal) on Rejected, Kept, Applied, or Apply Failed. Round record written first, then claimed; busy claim deletes the record (**Proposed**, ADR-11). Busy returns `ROUND_BUSY` + `currentRoundId`. | VOTE-11 | `startVote` |
| R5 | `durationSec` integer 15-120, default 30; mode `timed` or `free`; `openedAt`, `expiresAt` from server time; finalizer task enqueued at `expiresAt`. Countdown is display-only. Voice selection via a grammar over speech-to-text (U-02). | VOTE-05 | `startVote` |
| R6 | `castVote` transaction on `rooms/{r}/rounds/{roundId}`: status open AND server time before `expiresAt` AND uid in list AND no vote yet -> write. Same choice again = no-op success; different choice = `VOTE_FINAL`; not listed = `NOT_ELIGIBLE`; late = lazy finalize + `ROUND_CLOSED`. Authorization = frozen list + verified membership (U-06). | VOTE-03, VOTE-04 | `castVote` (ADR-10) |
| R7 | Early close only by host, only in Free Control, only while open and before `expiresAt` (`endVote`); timed rounds -> `INVALID_MODE`. Deadline always closes otherwise. Any command that sees an expired open round finalizes it (lazy). | VOTE-06 | `endVote`, finalizer |
| R8 | Tally in pure `lib/tally`: Accept > Reject approved; Reject > Accept rejected; equal (incl. 0-0) awaitingHost. No quorum. Clients never compute outcomes. | VOTE-07 | Finalizer |
| R9 | Host fallback only from awaitingHost before `awaitingHostExpiresAt` (`resolveInconclusiveVote` approve/keep); clear rejections refused (`NOT_AWAITING_HOST`). | VOTE-08, VOTE-09 | Cloud Functions |
| R10 | Awaiting Host expires 2 minutes after entry (task + lazy check); late host decisions refused. | VOTE-12 | `expireAwaitingHost` |
| R11 | Apply: `applying` -> compute route from current route + change -> transaction writes route only if `version == baseRouteVersion` -> `applied`. Failure -> `applyFailed`, slot released, automatic retry; host `retryRouteApply`; retry refused as `ROUTE_OBSOLETE` if version moved. Repeat apply is a no-op. Retry count/backoff TBD. | VOTE-09, VOTE-13 | Apply core |
| R12 | Host-facing controls (End Voting, Approve/Keep, Retry) are large single-tap buttons (UX-04). | VOTE-06, 08, 13 | App |

## Happy-path sequence

One room's decision lifecycle covering all thirteen requirements: initial route, proposal, busy handling, voting with retries and outsiders, closure, tally, and every outcome path including tie-break, expiry, and route-apply failure.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant MA as Member app
    participant NA as Newcomer app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    participant RA as Routes API
    Note over H,RA: VOTE-10 host sets the first route without a vote
    H->>HA: destination, stops, travel mode
    HA->>Fn: setInitialRoute(roomId, destination, stops, travelMode)
    Fn->>RA: computeRoutes(host fix, stops, destination)
    RA-->>Fn: polyline, etaSec
    Fn->>DB: Txn create route version 1 only if absent
    Note over MA,TQ: VOTE-01, VOTE-02, VOTE-05, VOTE-11 open one round
    MA->>Fn: startVote(change addStop, mode, durationSec 15 to 120)
    Fn->>DB: write proposal, round open, expiresAt, eligibleVoters snapshot, votes/proposer accept
    Fn->>DB: Txn claim meta/activeRoundId
    alt slot free
        Fn->>TQ: enqueue finalizeVote at expiresAt
        Fn-->>MA: roundId, expiresAt
    else another round open or awaitingHost
        Fn->>DB: delete unclaimed round record
        Fn-->>MA: ROUND_BUSY with currentRoundId
    end
    Note over MA,DB: VOTE-03 and VOTE-04 voting rules
    MA->>Fn: castVote(roundId, accept) as another eligible member
    Fn->>DB: Txn on round: open, before expiresAt, listed, no vote, write votes/uid
    MA->>Fn: castVote(roundId, accept) retry after reconnect
    Fn-->>MA: ok, no-op
    MA->>Fn: castVote(roundId, reject) change attempt
    Fn-->>MA: VOTE_FINAL
    NA->>Fn: castVote(roundId, accept) joined after open
    Fn-->>NA: NOT_ELIGIBLE, vote next round
    Note over HA,TQ: VOTE-06 closure: host early in Free Control, or deadline
    alt Free Control and host taps DONE VOTE
        HA->>Fn: endVote(roundId)
    else deadline reached
        TQ->>Fn: finalizeVote(roundId), may be late or repeated
    else member command after expiresAt
        MA->>Fn: any room command, lazy finalization
    end
    Note over Fn,DB: VOTE-07 tally inside the round transaction
    Fn->>DB: Txn open to outcome with tally (8 eligible, 3 accept, 2 reject: approved)
    alt approved
        Note over Fn,RA: VOTE-09 and VOTE-13 apply exactly once
        Fn->>DB: applyStatus applying
        Fn->>RA: computeRoutes(host fix, new stops, destination)
        alt route computed
            RA-->>Fn: polyline, etaSec
            Fn->>DB: Txn route version base to base+1, applyStatus applied, release slot
        else provider failure
            Fn->>DB: applyStatus applyFailed, release slot, previous route kept
            Fn->>TQ: enqueue automatic retry
            HA->>Fn: retryRouteApply(roundId) optional
            Fn->>DB: retry only if route version still equals base, else ROUTE_OBSOLETE
        end
    else rejected
        Fn->>DB: status rejected, release slot, route unchanged
        HA->>Fn: resolveInconclusiveVote(approve)
        Fn-->>HA: NOT_AWAITING_HOST, clear rejection cannot be overridden
    else tie
        Note over H,TQ: VOTE-08 and VOTE-12 host fallback with 2-minute expiry
        Fn->>DB: status awaitingHost, awaitingHostExpiresAt now plus 2 min
        Fn->>TQ: enqueue expireAwaitingHost
        alt host decides in time
            H->>HA: Approve or Keep
            HA->>Fn: resolveInconclusiveVote(approve or keep)
            Fn->>DB: approved then apply, or kept and release slot
        else no decision within 2 minutes
            TQ->>Fn: expireAwaitingHost(roundId)
            Fn->>DB: status kept, release slot, route unchanged
        end
    end
    DB-->>MA: outcome, tally, route version
```

## Requirement-focused system architecture

Whole voting slice: client commands, the round node as the single transaction scope, the active-round slot, task-driven deadlines, and the version-checked route publisher.

```mermaid
flowchart LR
    subgraph Device["Member and host devices (untrusted)"]
        Prop["Propose sheet: place, mode, duration (buttons, voice TBD)"]
        Card["Vote card: Accept, Reject, countdown, outcome text"]
        HostC["Host controls: initial route, End Voting, Approve or Keep, Retry"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Init["Cloud Functions: setInitialRoute"]
        Start["Cloud Functions: startVote"]
        Cast["Cloud Functions: castVote"]
        HostCmd["Cloud Functions: endVote, resolveInconclusiveVote, retryRouteApply"]
        Fin["Finalizer: lib/tally, lazy finalization"]
        Apply["Apply core: derive waypoints, version check"]
        Tasks["Cloud Tasks: vote-finalize, awaiting-host, route-apply"]
        Mem[("RTDB: verifiedMembers, participants")]
        Slot[("RTDB: meta/activeRoundId")]
        Round[("RTDB: proposals, rounds/id: meta, eligibleVoters, votes")]
        Route[("RTDB: rooms/r/route (versioned)")]
        HostFix[("RTDB: locations/hostUid")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    HostC -->|"setInitialRoute"| Init
    Init -->|"create version 1"| Route
    Prop -->|"startVote"| Start
    Mem -->|"frozen electorate"| Start
    Start -->|"round, snapshot, proposer accept"| Round
    Start -->|"claim txn"| Slot
    Start -->|"enqueue at expiresAt"| Tasks
    Card -->|"castVote"| Cast
    Cast -->|"txn on round node"| Round
    HostC -->|"host decisions"| HostCmd
    HostCmd -->|"close, decide"| Fin
    Tasks -->|"finalize, expire, retry"| Fin
    Fin -->|"status, tally"| Round
    Fin -->|"release txn"| Slot
    Fin -->|"approved"| Apply
    HostFix -->|"origin"| Apply
    Init -->|"computeRoutes"| Routes
    Apply -->|"computeRoutes"| Routes
    Apply -->|"version-checked write"| Route
    Apply -->|"retry on failure"| Tasks
    Round -->|"round listener"| Card
    Route -->|"route listener"| Card
```

## State and data

| Entity | Path | Key fields | Writer | Requirement |
| --- | --- | --- | --- | --- |
| PROPOSAL | `rooms/{r}/proposals/{proposalId}` | `source` (member/ai), `proposerUid?`, `aiSessionId?`, `change {type, place}`, `roundId` | Cloud Functions | VOTE-01 |
| ROUND | `rooms/{r}/rounds/{roundId}/meta` | `status`, `mode`, `durationSec`, `openedAt`, `expiresAt`, `closedAt`, `closedBy`, `tally {accept, reject}`, `baseRouteVersion`, `awaitingHostExpiresAt?`, `hostDecision?`, `applyStatus?`, `applyAttempts`, `appliedRouteVersion?` | Cloud Functions | VOTE-05 to VOTE-13 |
| ELIGIBLE_VOTER | `rooms/{r}/rounds/{roundId}/eligibleVoters/{uid}` | `true`; written once | Cloud Functions | VOTE-02, VOTE-04 |
| VOTE | `rooms/{r}/rounds/{roundId}/votes/{uid}` | `choice`, `acceptedAt`; immutable | Cloud Functions | VOTE-01, VOTE-03 |
| Active-round slot | `rooms/{r}/meta/activeRoundId` | roundId or null | Cloud Functions (txn) | VOTE-11 |
| SHARED_ROUTE | `rooms/{r}/route` | `version`, destination, stops, polyline, `etaSec` | Cloud Functions (txn) | VOTE-09, VOTE-10, VOTE-13 |

| From | To | Trigger | Holds active-round slot after? |
| --- | --- | --- | --- |
| — | Open | `startVote` | Yes |
| Open | Approved / Rejected / AwaitingHost | Tally at closure: accept greater / reject greater / tie | Approved and AwaitingHost: yes; Rejected: no |
| AwaitingHost | Approved | Host approves before expiry | Yes |
| AwaitingHost | Kept | Host keeps, or 2-minute expiry | No |
| Approved | Applying | Apply core starts | Yes |
| Applying | Applied / ApplyFailed | Route calculated / calculation fails | No |
| ApplyFailed | Applying | Automatic or host retry with the same decision | No (slot already released) |

Round and route-application lifecycle (PRD §8). Open and AwaitingHost hold the active-round slot; Rejected, Kept, Applied, and ApplyFailed release it. All voting data is readable by active members (individual vote visibility U-07) and deleted at room end. Entity detail: [03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions); transactions: [03 §4](../../03-data-model-and-erd.md#4-atomicity-idempotency-and-uniqueness).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| `startVote` retried after timeout | VOTE-01 | Client request ID returns the same round (Proposed) | One round |
| Proposal while a round is active | VOTE-11 | `ROUND_BUSY` with `currentRoundId`; unclaimed record deleted | Existing round |
| Slot held by an expired round | VOTE-11 | Lazy finalization / expiry before claim | Slot released if terminal |
| Proposal before any route | VOTE-10 | Refused, `failed-precondition` (U-28) | No round |
| Place not resolvable / invalid duration or mode | VOTE-01, 05 | `PLACE_UNRESOLVED`, `INVALID_DURATION`, `INVALID_MODE` | No round |
| Vote retried after reconnect | VOTE-03 | Same choice no-op | One vote |
| Changed choice | VOTE-03 | `VOTE_FINAL` | First vote |
| Voter left or disconnected | VOTE-03 | Still eligible; rejoin to read the round | Frozen list unchanged |
| Newcomer or Left-at-open member votes | VOTE-04 | `NOT_ELIGIBLE` | Unchanged |
| Vote after `expiresAt` | VOTE-03, 05 | Lazy finalize, `ROUND_CLOSED`; never queued | Closed outcome |
| Client clock changed | VOTE-05 | No effect; server time decides | — |
| Task late / duplicated / never runs | VOTE-05, 06, 12 | Lazy paths close rounds; duplicates no-op (S5) | First committed outcome |
| `endVote` races deadline | VOTE-06 | Same-node transactions serialize; one closure | First commit |
| Host offline during tie | VOTE-08, 12 | Kept after 2 minutes | Route unchanged |
| Late host decision | VOTE-12 | `NOT_AWAITING_HOST` | Kept |
| Crash after Approved before apply | VOTE-07, 13 | Retry task or host retry re-drives apply (Proposed) | Previous route |
| Routes API failure | VOTE-13 | Apply Failed, slot released, automatic + host retry | Previous route version |
| Route changed since approval | VOTE-13 | Retry refused `ROUTE_OBSOLETE`; automatic retries stop | Newer version |
| Apply invoked twice | VOTE-09 | Version check -> no-op | One new version |

## Interfaces and contracts

| Command / task | Caller | Key request fields | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| `setInitialRoute` | Host | `destination`, `stops`, `travelMode` | `NOT_HOST`, `ROUTE_ALREADY_SET`, `HOST_LOCATION_UNAVAILABLE`, `PROVIDER_UNAVAILABLE` | VOTE-10 |
| `startVote` | Active member or assistant core | `change` or `recommendationRef`, `mode`, `durationSec` | `NOT_ACTIVE_MEMBER`, `ROUND_BUSY`, `INVALID_*`, `PLACE_UNRESOLVED` | VOTE-01, 02, 05, 11 |
| `castVote` | Uid on frozen list | `roundId`, `choice` | `NOT_ELIGIBLE`, `VOTE_FINAL`, `ROUND_CLOSED` | VOTE-03, 04 |
| `endVote` | Host | `roundId` | `NOT_HOST`, `INVALID_MODE`, `ROUND_CLOSED` | VOTE-06 |
| `finalizeVote` (task + lazy) | Backend | `roomId`, `roundId` | no-op if not open | VOTE-06, 07 |
| `resolveInconclusiveVote` | Host | `roundId`, `decision` approve/keep | `NOT_HOST`, `NOT_AWAITING_HOST` | VOTE-08, 09 |
| `expireAwaitingHost` (task) | Backend | `roundId` | no-op if decided | VOTE-12 |
| `applyApprovedRoute` (internal) / `retryRouteApply` | Backend / host | `roundId` | `ROUTE_OBSOLETE`, `PROVIDER_UNAVAILABLE`, `NOT_HOST` | VOTE-09, 13 |
| Routes API `computeRoutes` | Backend | origin, stops, destination, mode | provider errors | VOTE-09, 10, 13 |

Full contracts: [04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route), [04 §5](../../04-interfaces-and-command-contracts.md#5-voting).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| VOTE-01 | AT-06; supporting AT-27 | Emulator: proposer vote once, retry no duplicate, route unchanged; Rules: client writes to proposals/rounds/votes denied |
| VOTE-02 | AT-07, AT-08 | Unit: snapshot excludes Left and unverified; emulator: joins/leaves leave list unchanged |
| VOTE-03 | AT-08, AT-09, AT-34; supporting AT-27 | Emulator: concurrent duplicate votes give one record; changed choice refused |
| VOTE-04 | AT-09 | Emulator: Left-at-open member rejoins mid-round -> `NOT_ELIGIBLE`, included next round |
| VOTE-05 | AT-10 | Unit: 14/15/120/121 s and default; S5: vote just after `expiresAt` rejected before task; changed client clock |
| VOTE-06 | AT-10, AT-11 | Emulator: `endVote` on Timed -> `INVALID_MODE`; endVote + task -> one closure; member command rejected |
| VOTE-07 | AT-07 | Unit: tallies 0-0, 1-1, 1-0, 0-1, 3-2 with 3 absent |
| VOTE-08 | AT-12 | Emulator: non-host -> `NOT_HOST`; rejected round -> `NOT_AWAITING_HOST` |
| VOTE-09 | AT-07, AT-12, AT-13; supporting AT-27 | Unit: waypoint derivation per change type; emulator: double apply -> one version |
| VOTE-10 | AT-34 | Emulator: member rejected; second call `ROUTE_ALREADY_SET`; concurrent calls one version |
| VOTE-11 | AT-34 | Emulator: parallel `startVote` -> one round; release on each terminal state |
| VOTE-12 | AT-34 | Emulator: clock past expiry -> Kept; late decision refused; S5 queue delay |
| VOTE-13 | AT-35 | Emulator with stubbed Routes client: fail then succeed, obsolete after another applied round, no new round |

## Open questions and feasibility gates

- **S5 Cloud Tasks finalizer** — dispatch delay, duplicates, emulator support; fallback is lazy finalization plus a shorter backstop schedule ([08](../../08-integrations-and-feasibility-gates.md)).
- **S1** for route computation behaviour used by apply.
- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice commands for duration and DONE VOTE; [U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns) Left voter authorization; [U-07](../../09-decisions-and-open-questions.md#newly-identified-unknowns) vote visibility; [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns) change types and stop insertion; [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns) travel mode; [U-27](../../09-decisions-and-open-questions.md#newly-identified-unknowns) AI round mode/duration; [U-28](../../09-decisions-and-open-questions.md#newly-identified-unknowns) proposals before an initial route.
- [ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) round-node transactions; [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) write-then-claim round creation.
- Automatic route-apply retry count and backoff: TBD.
