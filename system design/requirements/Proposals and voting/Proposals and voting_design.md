# Proposals and voting — combined design

| Field | Value |
| --- | --- |
| Domain | Proposals and voting (§6.4 of JalanTerus-PRD.md) |
| Requirements | VOTE-01 to VOTE-13 (13) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/VOTE-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [VOTE-01 — Any member proposes; proposer's acceptance is their vote](#vote-01--any-member-proposes-proposers-acceptance-is-their-vote)
- [VOTE-02 — Frozen voter list; one vote per eligible person](#vote-02--frozen-voter-list-one-vote-per-eligible-person)
- [VOTE-03 — Eligibility and votes survive departure; no duplicates; votes are final](#vote-03--eligibility-and-votes-survive-departure-no-duplicates-votes-are-final)
- [VOTE-04 — Members outside the frozen list wait for the next round](#vote-04--members-outside-the-frozen-list-wait-for-the-next-round)
- [VOTE-05 — Finite deadline, default 30 seconds, proposer-selected mode and duration](#vote-05--finite-deadline-default-30-seconds-proposer-selected-mode-and-duration)
- [VOTE-06 — Timed closure and Free Control with host-only early close](#vote-06--timed-closure-and-free-control-with-host-only-early-close)
- [VOTE-07 — Most-votes-wins tally](#vote-07--most-votes-wins-tally)
- [VOTE-08 — Host fallback for tied or inconclusive results](#vote-08--host-fallback-for-tied-or-inconclusive-results)
- [VOTE-09 — Approval updates the shared route; rejection keeps it](#vote-09--approval-updates-the-shared-route-rejection-keeps-it)
- [VOTE-10 — Host sets the initial route without a vote](#vote-10--host-sets-the-initial-route-without-a-vote)
- [VOTE-11 — At most one active round per room](#vote-11--at-most-one-active-round-per-room)
- [VOTE-12 — Awaiting Host expires to Kept after 2 minutes](#vote-12--awaiting-host-expires-to-kept-after-2-minutes)
- [VOTE-13 — Applying, Applied, and Apply Failed with retry](#vote-13--applying-applied-and-apply-failed-with-retry)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## VOTE-01 — Any member proposes; proposer's acceptance is their vote


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-01 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 4 in §5.1; journey §7.3 |
| Requirement text | "Let any member propose a destination or stop change. Record a member-proposer's acceptance as that person's one vote. Do not apply a proposal immediately." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** anyone in the convoy can suggest a stop or new destination; the group decides.
- **Actors:** proposing member (any active member, host included), Cloud Functions.
- **Trigger:** member selects a place and taps Propose.
- **Preconditions:** Active participation; no active round ([VOTE-11](#vote-11--at-most-one-active-round-per-room)); a canonical route exists ([VOTE-10](#vote-10--host-sets-the-initial-route-without-a-vote)).
- **Postconditions:** proposal and Open round recorded; proposer's Accept stored as their one vote; route unchanged.
- **Out of scope:** AI-sourced proposals (no automatic vote, [AI-07](../AI%20destination%20assistant/AI-07.md)); Co-Pilot proposals ([CP-04](../Co-Pilot/CP-04.md)).

### Rules and authorization

- `requireActiveMember`; the proposer is on the frozen list by construction (verified + Active at open).
- Change types (Proposed, [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns)): `setDestination`, `addStop`, `removeStop`; places must resolve to a Places place ID.
- The proposer's vote is written by the backend as `votes/{proposerUid} = accept` in the same round creation; the proposer cannot later change it ([VOTE-03](#vote-03--eligibility-and-votes-survive-departure-no-duplicates-votes-are-final)).
- Nothing is applied until a winning or host-approved decision and successful route calculation ([VOTE-09](#vote-09--approval-updates-the-shared-route-rejection-keeps-it)).
- Round record is written first, then the slot is claimed; a busy claim deletes the unclaimed record (**Proposed**, [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).

### Happy-path sequence

A member proposes a stop; the round opens with the proposer's Accept already counted.

```mermaid
sequenceDiagram
    actor M as Proposing member
    participant MA as Member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    M->>MA: choose place, Propose as stop
    MA->>Fn: startVote(roomId, change addStop placeId, mode, durationSec)
    Fn->>Fn: requireActiveMember, validate change and duration
    Fn->>DB: write proposal, round meta (open, expiresAt), eligibleVoters, votes/proposerUid accept
    Fn->>DB: Txn claim meta/activeRoundId
    alt slot free
        Fn->>TQ: enqueue finalizeVote at expiresAt
        Fn-->>MA: roundId, expiresAt
        DB-->>MA: round listener: open, proposer vote counted
    else round already active
        Fn->>DB: delete unclaimed round record
        Fn-->>MA: ROUND_BUSY with currentRoundId
    end
    Note over DB: rooms/r/route unchanged while open
```

### Requirement-focused system architecture

Proposal creation path; route store untouched.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Search["Place search: Places SDK"]
        Prop["Propose screen"]
    end
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Rounds[("RTDB: proposals, rounds/id")]
        Slot[("RTDB: meta/activeRoundId")]
        TQ["Cloud Tasks"]
        Route[("RTDB: route (unchanged)")]
    end
    Search -->|"placeId"| Prop
    Prop -->|"startVote(change, mode, duration)"| Start
    Start -->|"round, eligibleVoters, proposer accept"| Rounds
    Start -->|"claim slot txn"| Slot
    Start -->|"finalizeVote at expiresAt"| TQ
    Route -.->|"no write until applied"| Start
```

### State and data

- PROPOSAL (`source = member`, `proposerUid`), ROUND (open), ELIGIBLE_VOTER, VOTE (proposer accept) ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).
- Round: [*] -> Open.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Retry after timeout | Client request ID returns the same round (Proposed); no second proposal |
| Active round exists | `ROUND_BUSY` naming current round ([VOTE-11](#vote-11--at-most-one-active-round-per-room)) |
| Place not resolvable | `PLACE_UNRESOLVED` |
| Left member proposes | `NOT_ACTIVE_MEMBER` |
| Crash after claim before task enqueue | Lazy finalization closes the round on the next room command |

### Interfaces and contracts

- `startVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)). Errors: `NOT_ACTIVE_MEMBER`, `ROUND_BUSY`, `INVALID_CHANGE`, `INVALID_DURATION`, `INVALID_MODE`, `PLACE_UNRESOLVED`.

### Acceptance and test traceability

- **AT-06** (direct): ordinary member proposes a stop; acceptance counted once; route unchanged while open.
- *AT-27* (supporting): direct client write to proposals/rounds/votes denied.
- Emulator: proposer vote present exactly once; retry produces no duplicate; route version unchanged.

### Open questions and feasibility gates

- [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns) change types; [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).

---

## VOTE-02 — Frozen voter list; one vote per eligible person


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-02 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 5 in §5.1; §2 |
| Requirement text | "Freeze eligible member IDs when the round opens. Drivers and passengers receive equal voting rights, one counted vote per eligible person." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** a fair, stable electorate per round.
- **Actors:** Cloud Functions (freezes and enforces), members.
- **Trigger:** `startVote` opens a round; later `castVote` calls.
- **Preconditions:** room Active.
- **Postconditions:** `eligibleVoters` = verified members with Active participation at open; immutable for the round; each listed uid counts at most once.
- **Out of scope:** per-vehicle voting; weighting by role.

### Rules and authorization

- Snapshot computed by the backend at open: `verifiedMembers ∩ participants(status active)`. Presence (connected or not) is irrelevant.
- Written once with the round record; never modified afterwards (no client or backend path updates it).
- One counted vote per uid: votes keyed by uid, written in a transaction on the round node ([ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- No role weighting: host, drivers, riders, passengers each count 1.

### Happy-path sequence

Electorate is frozen at open; a later joiner is excluded and a leaver keeps eligibility.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant P as Passenger app
    participant D as Driver app
    participant N as Newcomer app
    Fn->>DB: read verifiedMembers and participants
    Fn->>DB: write rounds/id/eligibleVoters = active verified uids
    P->>Fn: castVote(accept)
    Fn->>DB: Txn: P in list, no prior vote, before expiresAt, write votes/P
    D->>Fn: castVote(reject)
    Fn->>DB: Txn: write votes/D (equal weight)
    N->>Fn: castVote(accept) after joining mid-round
    Fn-->>N: permission-denied NOT_ELIGIBLE
    Note over DB: eligibleVoters unchanged by joins, leaves, or disconnects
```

### Requirement-focused system architecture

Snapshot written once; every vote checked against it.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Cast["Cloud Functions: castVote"]
        Mem[("RTDB: verifiedMembers, participants")]
        Elig[("RTDB: rounds/id/eligibleVoters (write once)")]
        Votes[("RTDB: rounds/id/votes/uid")]
    end
    subgraph Device["Member devices"]
        Apps["Driver, rider, passenger apps"]
    end
    Mem -->|"active verified uids at open"| Start
    Start -->|"frozen snapshot"| Elig
    Apps -->|"castVote(choice)"| Cast
    Elig -->|"membership check"| Cast
    Cast -->|"one vote per uid"| Votes
```

### State and data

- ELIGIBLE_VOTER (immutable), VOTE keyed by uid ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). Deleted at room end.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member disconnects after open | Stays eligible ([VOTE-03](#vote-03--eligibility-and-votes-survive-departure-no-duplicates-votes-are-final)) |
| Member joins after open | `NOT_ELIGIBLE` this round ([VOTE-04](#vote-04--members-outside-the-frozen-list-wait-for-the-next-round)) |
| Duplicate vote request | No-op if same choice; `VOTE_FINAL` if different |
| Large room | Snapshot size bounded by sizing (20 members, PRD §11.1) |

### Interfaces and contracts

- `startVote`, `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-07** (direct): eight eligible members, three Accept, two Reject, three absent -> approve.
- **AT-08** (direct): disconnect after voting, reconnect, resubmit -> one vote; electorate unchanged.
- Unit: snapshot excludes Left participants and unverified users.
- Emulator: join and leave during a round do not change `eligibleVoters`.

### Open questions and feasibility gates

- Vote visibility [U-07](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

---

## VOTE-03 — Eligibility and votes survive departure; no duplicates; votes are final


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-03 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 5 in §5.1; §13 |
| Requirement text | "Preserve eligibility and submitted votes after departure or connection loss. An eligible returning member may vote before closure; reconnection must not create a duplicate vote. **Adopted default:** a submitted vote cannot be changed; the first accepted vote is final." |
| Status | **Confirmed** with an **Adopted default** clause (no vote editing). |

### Purpose and scope

- **User need:** flaky connections and departures do not distort the result.
- **Actors:** voter, Cloud Functions.
- **Trigger:** `castVote`, possibly retried; disconnect, leave, reconnect events.
- **Preconditions:** voter on the frozen list.
- **Postconditions:** at most one counted vote per voter; existing votes untouched by presence or participation changes.
- **Out of scope:** changing a vote; voting after the deadline.

### Rules and authorization

- `castVote` transaction on `rooms/{r}/rounds/{roundId}`: status open, server time before `expiresAt`, uid in `eligibleVoters`, `votes/{uid}` absent -> write. Same choice already present -> success no-op. Different choice present -> `VOTE_FINAL`.
- No code path deletes or edits a vote; `leaveRoom`, presence, and `onDisconnect` never touch rounds.
- Authorization uses the frozen list plus verified membership; Active participation is not required by the backend, but a Left member must rejoin to read the round ([U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- The app shows *Sending vote...* until the backend confirms; it never shows an unconfirmed vote as counted.

### Happy-path sequence

A voter's retry after reconnect is a no-op; a changed choice is refused; a returning eligible member votes in time.

```mermaid
sequenceDiagram
    participant V as Voter app
    participant R as Returning member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    V->>Fn: castVote(roundId, accept)
    Fn->>DB: Txn: open, before expiresAt, eligible, absent, write votes/V accept
    Note over V: connection lost before response
    V->>Fn: castVote(roundId, accept) retry after reconnect
    Fn->>DB: Txn: votes/V exists with same choice
    Fn-->>V: ok (no-op)
    alt voter tries to change choice
        V->>Fn: castVote(roundId, reject)
        Fn-->>V: already-exists VOTE_FINAL
    end
    R->>Fn: rejoinRoom then castVote(roundId, reject)
    alt before expiresAt and on frozen list
        Fn->>DB: Txn write votes/R reject
        Fn-->>R: ok
    else after expiresAt
        Fn->>DB: lazy finalize
        Fn-->>R: failed-precondition ROUND_CLOSED with outcome
    end
```

### Requirement-focused system architecture

Votes live under the round and are isolated from membership churn.

```mermaid
flowchart LR
    subgraph Device["Voter devices"]
        VA["Vote card: pending state"]
    end
    subgraph GCP["Trusted backend"]
        Cast["Cloud Functions: castVote"]
        Round[("RTDB: rounds/id: meta, eligibleVoters, votes")]
        Part[("RTDB: participants, presence")]
        Leave["Cloud Functions: leaveRoom"]
    end
    VA -->|"castVote, retries"| Cast
    Cast -->|"single txn on round node"| Round
    Round -->|"vote confirmed"| VA
    Leave -->|"participation only"| Part
    Part -.->|"never modifies votes or eligibility"| Round
```

### State and data

- VOTE: `{choice, acceptedAt}` immutable ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). ELIGIBLE_VOTER unchanged.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Timeout, unknown outcome | Retry same choice; idempotent |
| Changed device clock | Irrelevant; server time decides |
| Vote after deadline | `ROUND_CLOSED`; not queued for later (PRD §13) |
| Left voter | Eligible; rejoin to vote ([U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Concurrent vote and finalize | Same-node transactions serialize; vote counted only if committed before closure |

### Interfaces and contracts

- `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)): `VOTE_FINAL`, `ROUND_CLOSED`, `NOT_ELIGIBLE`.

### Acceptance and test traceability

- **AT-08** (direct): disconnect after voting, reconnect, resubmit -> one vote; electorate unchanged.
- **AT-09** (direct): eligible member returns while open and can vote.
- **AT-34** (direct): a second vote from the same member is rejected.
- *AT-27* (supporting): direct client write to `votes` rejected.
- Emulator: concurrent duplicate `castVote` calls produce one record.

### Open questions and feasibility gates

- [U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).

---

## VOTE-04 — Members outside the frozen list wait for the next round


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-04 |
| Category | Proposals and voting |
| PRD source | §6.4; journey §7.6 step 5 |
| Requirement text | "Exclude members outside the frozen list from that round, even if they join or reconnect while it is open. They may participate in the next round." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** late arrivals cannot swing an open vote.
- **Actors:** newcomer or member who was Left when the round opened; Cloud Functions.
- **Trigger:** `castVote` from a uid not in `eligibleVoters`.
- **Preconditions:** round open.
- **Postconditions:** vote rejected; next round's snapshot includes them if Active and verified.
- **Out of scope:** adding voters mid-round.

### Rules and authorization

- `castVote` rejects uids not in `eligibleVoters` with `NOT_ELIGIBLE`, regardless of host role.
- Examples outside the list: a member verified after open; a member whose participation was Left at open and who rejoins mid-round.
- The app shows the round read-only with "You can vote in the next round" (Proposed UX) for non-eligible viewers.

### Happy-path sequence

A newcomer sees the open round but cannot vote until the next one.

```mermaid
sequenceDiagram
    actor N as Newcomer
    participant NA as Newcomer app
    participant Fn as Cloud Functions
    participant DB as RTDB
    Note over DB: round R1 open, eligibleVoters frozen without N
    NA->>Fn: requestJoin then verified
    DB-->>NA: rounds/R1 meta and eligibleVoters
    NA-->>N: read-only card, you can vote next round
    alt modified client still votes
        NA->>Fn: castVote(R1, accept)
        Fn->>DB: Txn: uid not in eligibleVoters
        Fn-->>NA: permission-denied NOT_ELIGIBLE
    end
    Note over Fn: R1 closes
    Fn->>DB: next startVote snapshot includes N (verified, Active)
    NA->>Fn: castVote(R2, accept)
    Fn-->>NA: ok
```

### Requirement-focused system architecture

Eligibility check is the only gate; UI hint mirrors it.

```mermaid
flowchart LR
    subgraph Device["Newcomer device"]
        Card["Vote card: read-only hint"]
    end
    subgraph GCP["Trusted backend"]
        Cast["Cloud Functions: castVote"]
        Elig[("RTDB: rounds/R1/eligibleVoters")]
        Next["Cloud Functions: startVote (next round)"]
        Mem[("RTDB: verifiedMembers, participants")]
    end
    Elig -->|"is my uid listed?"| Card
    Card -->|"castVote attempt"| Cast
    Elig -->|"uid absent"| Cast
    Cast -->|"NOT_ELIGIBLE"| Card
    Mem -->|"newcomer now active verified"| Next
```

### State and data

- ELIGIBLE_VOTER (frozen per round); no state change on rejection.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Repeated attempts | Always `NOT_ELIGIBLE`; no side effects |
| Newcomer misses a decision | Sees outcome when the round closes |

### Interfaces and contracts

- `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-09** (direct): a newcomer outside the frozen list cannot vote until the next round.
- Emulator: Left-at-open member rejoins mid-round -> `NOT_ELIGIBLE`; included in next snapshot.

### Open questions and feasibility gates

None identified from the source documents.

---

## VOTE-05 — Finite deadline, default 30 seconds, proposer-selected mode and duration


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-05 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 7 in §5.1; §16 D-04 |
| Requirement text | "Give every round a finite deadline, defaulting to 30 seconds. Support selecting another duration before opening the round through voice and on-screen controls. **Adopted default:** the proposer selects the mode (Timed or Free Control) and a duration from 15 to 120 seconds before opening." |
| Status | **Confirmed** + **Adopted default**. **Feasibility gate S5** (task timing). Voice path **Decision required** ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

### Purpose and scope

- **User need:** quick decisions with a predictable end; flexibility for longer discussions.
- **Actors:** proposer (member or the assistant core), Cloud Functions, Cloud Tasks.
- **Trigger:** proposer opens the propose sheet.
- **Preconditions:** as [VOTE-01](#vote-01--any-member-proposes-proposers-acceptance-is-their-vote).
- **Postconditions:** round stores `mode`, `durationSec`, `openedAt`, `expiresAt = openedAt + durationSec`; finalizer enqueued.
- **Out of scope:** indefinitely open rounds (PRD §4.2); changing duration after opening.

### Rules and authorization

- `durationSec` integer 15-120 inclusive; default 30 if omitted. Out of range -> `INVALID_DURATION` (AT-10).
- Mode `timed` or `free`; Free Control still has this finite deadline ([VOTE-06](#vote-06--timed-closure-and-free-control-with-host-only-early-close)).
- `openedAt` and `expiresAt` use server time. The Android countdown is display-only, derived from `expiresAt` and the RTDB server-time offset (Proposed).
- On-screen controls: preset buttons (for example 15, 30, 60, 120) and a stepper, single-tap, no typing ([UX-04](../Non-voice%20interaction/UX-04.md)).
- Voice selection maps a spoken duration to the same field through a deterministic grammar after speech-to-text; mechanism **Decision required** ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- AI proposals use the default duration unless a member selects otherwise (**Proposed**).

### Happy-path sequence

Proposer picks Free Control and 60 seconds by button or voice; backend fixes the deadline.

```mermaid
sequenceDiagram
    actor P as Proposer
    participant PA as Proposer app
    participant SR as Speech recognizer (TBD)
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    alt on-screen
        P->>PA: tap Free Control, tap 60 s
    else voice
        P->>PA: say "sixty seconds"
        PA->>SR: audio
        SR-->>PA: transcript, grammar maps to 60
    end
    PA->>Fn: startVote(change, mode free, durationSec 60)
    alt 15 to 120 seconds
        Fn->>DB: round openedAt now, expiresAt now plus 60 s
        Fn->>TQ: enqueue finalizeVote at expiresAt
        Fn-->>PA: roundId, expiresAt
        PA->>PA: countdown from expiresAt with server offset
    else out of range
        Fn-->>PA: invalid-argument INVALID_DURATION
    end
```

### Requirement-focused system architecture

Duration is chosen on the device, validated and fixed in the backend, enforced by server time.

```mermaid
flowchart LR
    subgraph Device["Proposer device"]
        Sheet["Propose sheet: mode and duration buttons"]
        Voice["Voice input (optional, TBD)"]
        Count["Countdown display"]
    end
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Meta[("RTDB: rounds/id/meta: mode, durationSec, expiresAt")]
        TQ["Cloud Tasks: vote-finalize queue"]
    end
    Voice -->|"parsed duration"| Sheet
    Sheet -->|"startVote(mode, durationSec)"| Start
    Start -->|"server openedAt, expiresAt"| Meta
    Start -->|"task at expiresAt"| TQ
    Meta -->|"expiresAt"| Count
```

### State and data

- ROUND fields `mode`, `durationSec`, `openedAt`, `expiresAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Client clock changed | No effect; countdown uses server offset; votes judged by server |
| Task late or never runs | Lazy finalization; votes after `expiresAt` rejected regardless (S5) |
| Voice not recognized | Buttons remain; no default change without confirmation |
| Duration omitted | 30 s |

### Interfaces and contracts

- `startVote(mode, durationSec)`; `finalizeVote` task ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-10** (direct): default closes after 30 s; custom 15-120 retained; outside bounds rejected; Free Control expires without DONE VOTE; tested with clients disconnected and a changed client clock.
- Unit: bounds 14/15/120/121; default.
- Emulator/S5: delay distribution; vote at `expiresAt + ε` rejected before task runs.

### Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice path; S5.

---

## VOTE-06 — Timed closure and Free Control with host-only early close


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-06 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 7 in §5.1 |
| Requirement text | "Support timed closure and Free Control. In Free Control, only the host may close early using DONE VOTE or End Voting. The configured deadline still closes the round if the host does nothing." |
| Status | **Confirmed.** **Feasibility gate S5** for deadline backstop. |

### Purpose and scope

- **User need:** the host can end a discussion once everyone has voted, without waiting.
- **Actors:** host, members, Cloud Functions, Cloud Tasks.
- **Trigger:** host taps DONE VOTE / End Voting (or voice command), or the deadline passes.
- **Preconditions:** round open; for early close, `mode == free`.
- **Postconditions:** round closed once with `closedBy` = `host` or `deadline`.
- **Out of scope:** early close of Timed rounds; member early close.

### Rules and authorization

- `endVote` requires `requireHost`, `mode == free`, status open, and server time before `expiresAt`. Timed rounds -> `INVALID_MODE`; non-host -> `NOT_HOST`.
- Finalization logic is shared with the deadline path ([VOTE-07](#vote-07--most-votes-wins-tally)); closure is idempotent.
- Host voice command "DONE VOTE" uses the same command after speech recognition ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); a member's identical voice command is rejected the same way (AT-11).
- End Voting button: large single tap ([UX-04](../Non-voice%20interaction/UX-04.md)); shown only to the host.

### Happy-path sequence

Host closes Free Control early; a member's attempt fails; otherwise the deadline closes it.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant MA as Member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    MA->>Fn: endVote(roundId)
    Fn-->>MA: permission-denied NOT_HOST
    alt host closes early
        H->>HA: DONE VOTE
        HA->>Fn: endVote(roundId)
        Fn->>Fn: requireHost, mode free, open, before expiresAt
        Fn->>DB: Txn open to outcome, closedBy host
        Fn-->>HA: outcome
    else host does nothing
        TQ->>Fn: finalizeVote at expiresAt
        Fn->>DB: Txn open to outcome, closedBy deadline
    end
    opt task arrives after host close
        TQ->>Fn: finalizeVote
        Fn->>Fn: status not open, no-op
    end
```

### Requirement-focused system architecture

Two closure triggers converge on one idempotent finalizer.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        HA["Host app: End Voting button"]
        MA["Member app: no button"]
    end
    subgraph GCP["Trusted backend"]
        EndCmd["Cloud Functions: endVote (host, free mode)"]
        TQ["Cloud Tasks: finalizeVote"]
        Fin["Finalizer: shared txn"]
        Meta[("RTDB: rounds/id/meta")]
    end
    HA -->|"endVote"| EndCmd
    MA -.->|"endVote rejected NOT_HOST"| EndCmd
    EndCmd -->|"close now"| Fin
    TQ -->|"close at deadline"| Fin
    Fin -->|"status, closedBy, tally"| Meta
```

### State and data

- ROUND `mode`, `status`, `closedBy`, `closedAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| `endVote` retried | After closure returns `ROUND_CLOSED` with outcome |
| Host offline in Free Control | Deadline closes it ([ROOM-09](../Convoy%20room%20entry%20and%20membership/ROOM-09.md)) |
| `endVote` races deadline | Whichever transaction commits first closes; the other is a no-op |
| Task duplicated | No-op |

### Interfaces and contracts

- `endVote`, `finalizeVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-10** (direct): Free Control expires without DONE VOTE.
- **AT-11** (direct): only the host can close Free Control early through voice or button; a member's identical command is rejected.
- Emulator: `endVote` on Timed round -> `INVALID_MODE`; concurrent `endVote` + task -> single closure.

### Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice command; S5.

---

## VOTE-07 — Most-votes-wins tally


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-07 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 6 in §5.1; Stack §7 |
| Requirement text | "At closure, compare valid Accept and Reject totals. Accept greater than Reject approves; Reject greater than Accept rejects. Abstentions and missing responses add to neither total. No minimum turnout or absolute-majority quota has been specified." |
| Status | **Confirmed.** Must not be replaced by a majority-of-all-members rule (Stack §7). |

### Purpose and scope

- **User need:** an understandable result: the side with more votes wins.
- **Actors:** finalizer in Cloud Functions.
- **Trigger:** deadline (task or lazy) or host early close in Free Control.
- **Preconditions:** round open.
- **Postconditions:** `tally {accept, reject}` and status `approved`, `rejected`, or `awaitingHost` recorded once.
- **Out of scope:** quorum, weighting, ranked choices.

### Rules and authorization

- Pure function `lib/tally.ts`: input = votes of uids in `eligibleVoters`; output = outcome.
- Accept > Reject -> approved. Reject > Accept -> rejected. Equal (including 0-0, possible only for AI proposals with no votes) -> awaitingHost ([VOTE-08](#vote-08--host-fallback-for-tied-or-inconclusive-results)).
- Missing votes count for neither side; no turnout threshold.
- Example (required): 8 eligible, 3 Accept, 2 Reject, 3 absent -> **approved**. 2 Accept, 3 Reject -> **rejected**.
- Authoritative only in the backend; clients display `tally` and never compute outcomes.

### Happy-path sequence

The finalizer tallies inside the round transaction and routes the outcome.

```mermaid
sequenceDiagram
    participant Trig as Cloud Tasks or lazy trigger
    participant Fn as Cloud Functions
    participant DB as RTDB
    Trig->>Fn: finalizeVote(roomId, roundId)
    Fn->>DB: Txn begin on rounds/id
    DB-->>Fn: status open, eligibleVoters (8), votes (3 accept, 2 reject)
    Fn->>Fn: tally: accept 3, reject 2, absent 3
    alt accept greater than reject
        Fn->>DB: status approved, tally, closedAt
        Fn->>Fn: start route application (VOTE-09)
    else reject greater than accept
        Fn->>DB: status rejected, tally, release activeRoundId
    else equal
        Fn->>DB: status awaitingHost, awaitingHostExpiresAt
    end
    DB-->>Fn: Txn commit
```

### Requirement-focused system architecture

Tally is a pure library inside the trusted finalizer.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Trig["Triggers: Cloud Tasks, lazy, endVote"]
        Fin["Finalizer txn"]
        Tally["lib/tally: pure function"]
        Round[("RTDB: rounds/id: votes, eligibleVoters, meta")]
        Next["Next step: apply, release slot, or host fallback"]
    end
    subgraph Device["Member devices"]
        View["Result card"]
    end
    Trig -->|"finalize request"| Fin
    Round -->|"votes, eligible list"| Fin
    Fin -->|"counts"| Tally
    Tally -->|"approved, rejected, or tie"| Fin
    Fin -->|"status, tally"| Round
    Fin -->|"outcome routing"| Next
    Round -->|"readable outcome"| View
```

### State and data

- ROUND: Open -> Approved | Rejected | AwaitingHost; `tally` stored ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Finalizer repeated | Status not open -> no-op |
| Votes from outside list | Cannot exist (rejected at cast); tally still filters by list defensively |
| Crash after approved before apply | Apply is re-driven by a retry task or host retry (Proposed; [VOTE-13](#vote-13--applying-applied-and-apply-failed-with-retry)) |

### Interfaces and contracts

- `finalizeVote` task and lazy path ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-07** (direct): 8 eligible, 3 Accept, 2 Reject, 3 absent -> approve; 2 Accept, 3 Reject -> reject and keep route.
- Unit (`node:test`): table of tallies incl. 0-0, 1-1, 1-0, 0-1, 3-2-absent-3.
- Emulator: outcome written once under duplicate finalization.

### Open questions and feasibility gates

None identified from the source documents.

---

## VOTE-08 — Host fallback for tied or inconclusive results


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-08 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 8 in §5.1 |
| Requirement text | "A tied or otherwise inconclusive result allows the host to approve the proposed change or retain the route. Until a decision is applied, retain the current route." |
| Status | **Confirmed.** Expiry after 2 minutes per [VOTE-12](#vote-12--awaiting-host-expires-to-kept-after-2-minutes). |

### Purpose and scope

- **User need:** ties do not stall the convoy; the host breaks them.
- **Actors:** host, Cloud Functions, Cloud Tasks.
- **Trigger:** finalizer records `awaitingHost`.
- **Preconditions:** round status `awaitingHost`, server time before `awaitingHostExpiresAt`.
- **Postconditions:** approve -> Approved -> route application; keep -> Kept, slot released. Current route unchanged until an applied decision.
- **Out of scope:** overturning a clear rejection ([VOTE-09](#vote-09--approval-updates-the-shared-route-rejection-keeps-it)); fallback by anyone but the host.

### Rules and authorization

- "Inconclusive" = Accept equals Reject at closure (including 0-0). No other inconclusive condition is defined in the sources.
- `resolveInconclusiveVote(decision)` requires `requireHost` and status `awaitingHost` before expiry; otherwise `NOT_AWAITING_HOST`.
- Decision recorded as `hostDecision {decision, decidedAt, decidedBy}`.
- Approve and Keep are large single-tap buttons ([UX-04](../Non-voice%20interaction/UX-04.md)).

### Happy-path sequence

A tie goes to the host, who approves or keeps; a clear rejection is not eligible.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    Fn->>DB: finalize: accept equals reject, status awaitingHost, awaitingHostExpiresAt
    Fn->>TQ: enqueue expireAwaitingHost
    DB-->>HA: show Approve change / Keep route
    alt host approves
        H->>HA: Approve
        HA->>Fn: resolveInconclusiveVote(roundId, approve)
        Fn->>DB: Txn awaitingHost to approved, hostDecision
        Fn->>Fn: route application (VOTE-13)
    else host keeps
        H->>HA: Keep route
        HA->>Fn: resolveInconclusiveVote(roundId, keep)
        Fn->>DB: Txn awaitingHost to kept, release activeRoundId
    else round was a clear rejection or expired
        HA->>Fn: resolveInconclusiveVote(roundId, approve)
        Fn-->>HA: failed-precondition NOT_AWAITING_HOST
    end
```

### Requirement-focused system architecture

Host decision path gated by round status and role.

```mermaid
flowchart LR
    subgraph Device["Host device"]
        HA["Fallback card: Approve, Keep"]
    end
    subgraph GCP["Trusted backend"]
        Res["Cloud Functions: resolveInconclusiveVote"]
        Guard["requireHost, status awaitingHost, before expiry"]
        Meta[("RTDB: rounds/id/meta, hostDecision")]
        Apply["Route application core"]
        Slot[("RTDB: meta/activeRoundId")]
    end
    Meta -->|"awaitingHost state"| HA
    HA -->|"decision"| Res
    Res -->|"checks"| Guard
    Res -->|"approved or kept"| Meta
    Res -->|"approve"| Apply
    Res -->|"keep: release"| Slot
```

### State and data

- ROUND: AwaitingHost -> Approved (host approves) | Kept (host keeps or expiry). HOST_DECISION stored on the round ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Host offline | Expiry to Kept after 2 min ([VOTE-12](#vote-12--awaiting-host-expires-to-kept-after-2-minutes)) |
| Decision retried | Same decision after commit -> returns current status |
| Decision and expiry race | Transactions serialize; first wins |
| Approved but route calc fails | Apply Failed, previous route kept ([VOTE-13](#vote-13--applying-applied-and-apply-failed-with-retry)) |

### Interfaces and contracts

- `resolveInconclusiveVote`, `expireAwaitingHost` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-12** (direct): tied result lets the host approve or keep; a clear Reject win is not turned into host fallback.
- Emulator: non-host call -> `NOT_HOST`; call on rejected round -> `NOT_AWAITING_HOST`.

### Open questions and feasibility gates

None identified from the source documents.

---

## VOTE-09 — Approval updates the shared route; rejection keeps it


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-09 |
| Category | Proposals and voting |
| PRD source | §6.4; rules 3, 8 in §5.1 |
| Requirement text | "An approved proposal updates the shared destination/stops, route, and ETA. An ordinary rejection leaves the current route unchanged. A clearly rejected proposal is not eligible for inconclusive-result override." |
| Status | **Confirmed.** Route calculation depends on **Feasibility gate S1** (Routes API behaviour). |

### Purpose and scope

- **User need:** decisions take effect exactly once and visibly.
- **Actors:** Cloud Functions (apply core), Routes API, members.
- **Trigger:** round reaches Approved (by tally or host fallback); or Rejected.
- **Preconditions:** Approved round with `baseRouteVersion`.
- **Postconditions:** approved -> new route version with updated destination/stops, polyline, ETA; rejected -> no route change, slot released.
- **Out of scope:** applying rejected proposals; host override of clear rejections.

### Rules and authorization

- New waypoint list derived from the current route plus `change`: `setDestination` replaces destination; `addStop` inserts at `stopIndex` if given, else appends before the destination; `removeStop` removes it (**Proposed**, [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Publication is a transaction on `rooms/{r}/route`: write only if `version == baseRouteVersion`, then increment ([ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) style single-node transaction). A repeated apply for the same round is a no-op.
- Rejected rounds never call the apply core; `resolveInconclusiveVote` refuses them (`NOT_AWAITING_HOST`).
- Origin and token per [NAV-05](../Navigation/NAV-05.md).

### Happy-path sequence

Approved round becomes one new route version; a rejected round changes nothing.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant MA as Member apps
    alt round approved
        Fn->>DB: applyStatus applying
        Fn->>DB: read route (version base), host fix
        Fn->>Fn: derive new destination and stops from change
        Fn->>RA: computeRoutes(origin, stops, destination, mode)
        RA-->>Fn: polyline, etaSec, token
        Fn->>DB: Txn route: version equals base, write version base+1
        Fn->>DB: applyStatus applied, appliedRouteVersion, release activeRoundId
        DB-->>MA: new route version (NAV-02)
    else round rejected
        Fn->>DB: status rejected, release activeRoundId
        DB-->>MA: outcome rejected, route unchanged
    end
```

### Requirement-focused system architecture

Approval feeds the apply core; rejection short-circuits.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fin["Finalizer or host fallback"]
        Apply["Apply core: derive waypoints"]
        Route[("RTDB: rooms/r/route (versioned)")]
        Meta[("RTDB: rounds/id/meta")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Member devices"]
        Map["Convoy map"]
    end
    Fin -->|"approved"| Apply
    Fin -->|"rejected: release slot"| Meta
    Apply -->|"computeRoutes"| Routes
    Routes -->|"polyline, ETA"| Apply
    Apply -->|"version-checked write"| Route
    Apply -->|"applied"| Meta
    Route -->|"new version"| Map
```

### State and data

- SHARED_ROUTE version n -> n+1; ROUND `applyStatus` and `appliedRouteVersion` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API fails | Apply Failed; previous route stays ([VOTE-13](#vote-13--applying-applied-and-apply-failed-with-retry)) |
| Route changed since approval | `ROUTE_OBSOLETE`; no overwrite |
| Apply invoked twice | Second sees version moved -> no-op |
| Removing a stop that no longer exists | `INVALID_CHANGE` at apply; Apply Failed with reason (Proposed) |

### Interfaces and contracts

- `applyApprovedRoute` (internal), `retryRouteApply` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)); Routes API.

### Acceptance and test traceability

- **AT-07** (direct): 2 Accept / 3 Reject keeps the current route.
- **AT-12** (direct): clear Reject win not turned into host fallback.
- **AT-13** (direct): approved update appears once across devices.
- *AT-27* (supporting): direct client route write rejected.
- Unit: waypoint derivation per change type. Emulator: double apply -> one version.

### Open questions and feasibility gates

- [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns) change types and stop insertion; S1.

---

## VOTE-10 — Host sets the initial route without a vote


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-10 |
| Category | Proposals and voting |
| PRD source | §6.4; journey §7.2 step 6; §16 D-04 |
| Requirement text | "The host sets the room's first destination and stops directly, without a vote. All later changes use proposals." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** the convoy can start moving without a vote on the first plan.
- **Actors:** host, Cloud Functions, Routes API.
- **Trigger:** host sets destination and stops in a room with no route.
- **Preconditions:** room Active, `rooms/{r}/route` absent, host fix stored.
- **Postconditions:** route version 1 published; later changes only via [VOTE-01](#vote-01--any-member-proposes-proposers-acceptance-is-their-vote).
- **Out of scope:** host editing after version 1 without a vote.

### Rules and authorization

- `setInitialRoute` requires `requireHost` and route absent; enforced by a create-if-absent transaction so concurrent calls publish once.
- Travel mode chosen here (**Proposed**, [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Destination and stops must resolve to place IDs.
- After version 1 exists the command returns `ROUTE_ALREADY_SET`.

### Happy-path sequence

Host publishes version 1; a second attempt is refused.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    H->>HA: set destination, stops, mode
    HA->>Fn: setInitialRoute(roomId, destination, stops, travelMode)
    Fn->>Fn: requireHost
    Fn->>DB: read route (absent), locations/hostUid
    Fn->>RA: computeRoutes(origin, stops, destination, mode, token)
    alt computed
        RA-->>Fn: polyline, etaSec, token
        Fn->>DB: Txn create route version 1 only if absent
        DB-->>HA: route version 1
    else provider error
        Fn-->>HA: unavailable PROVIDER_UNAVAILABLE, retry
    end
    HA->>Fn: setInitialRoute(...) again
    Fn-->>HA: failed-precondition ROUTE_ALREADY_SET
```

### Requirement-focused system architecture

Host-only one-time path into the versioned route.

```mermaid
flowchart LR
    subgraph Device["Host device"]
        Plan["Initial route screen"]
    end
    subgraph GCP["Trusted backend"]
        Init["Cloud Functions: setInitialRoute"]
        Guard["requireHost, route absent"]
        HostFix[("RTDB: locations/hostUid")]
        Route[("RTDB: rooms/r/route")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    Plan -->|"destination, stops, mode"| Init
    Init -->|"checks"| Guard
    HostFix -->|"origin"| Init
    Init -->|"computeRoutes"| Routes
    Routes -->|"polyline, ETA, token"| Init
    Init -->|"create version 1"| Route
```

### State and data

- SHARED_ROUTE: absent -> version 1 ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). No ROUND or PROPOSAL created.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API fails | Nothing written; host retries |
| Host fix missing | `HOST_LOCATION_UNAVAILABLE` |
| Concurrent calls | Transaction creates once; other gets `ROUTE_ALREADY_SET` |
| Member calls | `NOT_HOST` |
| Proposal before any route | `startVote` refused until a route exists (Proposed, `failed-precondition`) |

### Interfaces and contracts

- `setInitialRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).

### Acceptance and test traceability

- **AT-34** (direct): the host sets the initial route without a vote.
- Emulator: member call rejected; second call `ROUTE_ALREADY_SET`; concurrent calls one version.

### Open questions and feasibility gates

- [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns) travel mode; S1.

---

## VOTE-11 — At most one active round per room


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-11 |
| Category | Proposals and voting |
| PRD source | §6.4; §13; §16 D-04 |
| Requirement text | "Each room has at most one active round. A round counts as active while Open or Awaiting Host. A new proposal during an active round receives a busy response that identifies the current round." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** the group decides one thing at a time.
- **Actors:** proposers (members or assistant core), Cloud Functions.
- **Trigger:** `startVote` while a round is Open or Awaiting Host.
- **Preconditions:** room Active.
- **Postconditions:** exactly one active round; others receive `ROUND_BUSY` with `currentRoundId`.
- **Out of scope:** queuing proposals.

### Rules and authorization

- `meta/activeRoundId` is the single slot, changed only by transactions: null -> roundId on claim; roundId -> null on release (only if equal).
- Released when the round reaches Rejected, Kept, Applied, or Apply Failed (Stack §7). Held during Approved/Applying.
- Creation order (**Proposed**, [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)): write the round record, then claim; a failed claim deletes the unclaimed record. An orphan record left by a crash is never referenced by `activeRoundId` and is harmless.
- Before claiming, `startVote` lazily finalizes an expired active round (and expires an overdue Awaiting Host) so the slot is not held past deadlines.

### Happy-path sequence

Second proposal is busy while the first is active; it succeeds after release.

```mermaid
sequenceDiagram
    participant A as Member A app
    participant B as Member B app
    participant Fn as Cloud Functions
    participant DB as RTDB
    A->>Fn: startVote(change A)
    Fn->>DB: write round R1, Txn activeRoundId null to R1
    Fn-->>A: R1 open
    B->>Fn: startVote(change B)
    Fn->>DB: read activeRoundId R1, lazy finalize if expired
    Fn->>DB: write round R2, Txn claim
    alt R1 still open or awaitingHost
        DB-->>Fn: claim fails (R1)
        Fn->>DB: delete R2 record
        Fn-->>B: failed-precondition ROUND_BUSY currentRoundId R1
    else R1 reached rejected, kept, applied, or applyFailed
        DB-->>Fn: claim succeeds
        Fn-->>B: R2 open
    end
```

### Requirement-focused system architecture

A single transactional slot guards round creation.

```mermaid
flowchart LR
    subgraph Device["Member devices"]
        PA["Propose screen"]
    end
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Slot[("RTDB: meta/activeRoundId")]
        Rounds[("RTDB: rounds")]
        Fin["Finalizer and expiry handlers"]
    end
    PA -->|"startVote"| Start
    Start -->|"write round record"| Rounds
    Start -->|"claim txn"| Slot
    Slot -->|"busy with current id"| Start
    Start -->|"ROUND_BUSY or round id"| PA
    Fin -->|"release txn on terminal state"| Slot
```

### State and data

- ROOM `activeRoundId` ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)); ROUND records ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Concurrent proposals | One claim wins; others busy |
| Late duplicate release | Release only if slot equals that round |
| Slot held by expired open round | Lazy finalization on next `startVote` |
| AI recommendation while busy | Stored; proposed after release (Proposed, [AI-05](../AI%20destination%20assistant/AI-05.md)) |

### Interfaces and contracts

- `startVote` -> `ROUND_BUSY {currentRoundId}` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-34** (direct): a proposal during an Open or Awaiting Host round gets a busy response.
- Emulator: parallel `startVote` calls -> one round; release-on-terminal-state for each terminal status.

### Open questions and feasibility gates

- [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).

---

## VOTE-12 — Awaiting Host expires to Kept after 2 minutes


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-12 |
| Category | Proposals and voting |
| PRD source | §6.4; §13; §16 D-05 |
| Requirement text | "A round Awaiting Host expires after 2 minutes without a host decision. Its outcome is recorded as Kept: the current route is retained, and the room can accept new proposals." |
| Status | **Adopted default.** **Feasibility gate S5** for task timing. |

### Purpose and scope

- **User need:** an absent host cannot block decisions indefinitely.
- **Actors:** Cloud Tasks, Cloud Functions, host.
- **Trigger:** 2 minutes elapse after entering Awaiting Host.
- **Preconditions:** status `awaitingHost`, no host decision.
- **Postconditions:** status `kept`; route unchanged; `activeRoundId` released.
- **Out of scope:** extending the window.

### Rules and authorization

- On entering Awaiting Host the finalizer sets `awaitingHostExpiresAt = now + 120 s` and enqueues `expireAwaitingHost` at that time.
- The expiry handler and any lazy check transition only if status is still `awaitingHost` and server time ≥ `awaitingHostExpiresAt`.
- Host decisions after the expiry time are refused (`NOT_AWAITING_HOST`), even if the task has not run yet.

### Happy-path sequence

No host decision arrives; expiry records Kept.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    participant HA as Host app
    participant MA as Member app
    Fn->>DB: status awaitingHost, awaitingHostExpiresAt now plus 2 min
    Fn->>TQ: enqueue expireAwaitingHost at expiry
    Note over HA: host offline or undecided
    alt task fires
        TQ->>Fn: expireAwaitingHost(roundId)
    else member command after expiry
        MA->>Fn: startVote(...)
        Note over Fn: lazy expiry check
    end
    Fn->>DB: Txn: still awaitingHost and past expiry, set kept, release activeRoundId
    DB-->>MA: outcome Kept, route unchanged, proposals allowed
    HA->>Fn: resolveInconclusiveVote(approve) late
    Fn-->>HA: failed-precondition NOT_AWAITING_HOST
```

### Requirement-focused system architecture

Timer-driven and lazy paths both enforce the server-side expiry.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fin["Finalizer: enter awaitingHost"]
        TQ["Cloud Tasks: awaiting-host queue"]
        Exp["Cloud Functions: expireAwaitingHost"]
        Lazy["Lazy check in room commands"]
        Meta[("RTDB: rounds/id/meta")]
        Slot[("RTDB: meta/activeRoundId")]
    end
    Fin -->|"awaitingHostExpiresAt"| Meta
    Fin -->|"enqueue at expiry"| TQ
    TQ -->|"dispatch"| Exp
    Exp -->|"kept if still awaiting"| Meta
    Lazy -->|"kept if past expiry"| Meta
    Exp -->|"release"| Slot
```

### State and data

- ROUND: AwaitingHost -> Kept; `awaitingHostExpiresAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Task late | Lazy check and refusal of late host decisions preserve the 2-minute rule |
| Task duplicated | No-op |
| Host decided first | Task no-op |

### Interfaces and contracts

- `expireAwaitingHost` task; `resolveInconclusiveVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-34** (direct): an Awaiting Host round becomes Kept after 2 minutes.
- Emulator: injected clock past expiry -> Kept; late host decision refused; duplicate task no-op.
- S5: dispatch delay recorded for the awaiting-host queue.

### Open questions and feasibility gates

- S5 task timing.

---

## VOTE-13 — Applying, Applied, and Apply Failed with retry


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-13 |
| Category | Proposals and voting |
| PRD source | §6.4; §8 route application; §13; §16 D-05 |
| Requirement text | "An approved decision moves to Applying. A successful route calculation publishes a new route version and marks the decision Applied. A calculation failure marks it Apply Failed: the previous route stays active, the backend retries automatically, and the host may trigger a manual retry. A retry reuses the approved decision and never opens a new vote." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** provider failures never leave devices disagreeing or force a re-vote.
- **Actors:** Cloud Functions, Cloud Tasks, Routes API, host.
- **Trigger:** round Approved; route calculation fails; retry timer or host Retry.
- **Preconditions:** approved round with `baseRouteVersion`.
- **Postconditions:** success -> one new route version and `applied`; failure -> `applyFailed`, previous route active, slot released, retries scheduled.
- **Out of scope:** opening a new vote on failure.

### Rules and authorization

- `applyStatus`: `applying` -> `applied` | `applyFailed`; `applyFailed` -> `applying` on retry.
- Apply Failed releases `activeRoundId` (PRD D-05).
- Every retry checks `route.version == baseRouteVersion`; if not, the retry is refused as obsolete (`ROUTE_OBSOLETE`) and automatic retries stop.
- Manual retry: `retryRouteApply` by host only (single tap, [UX-04](../Non-voice%20interaction/UX-04.md)).
- Automatic retry count and backoff: **TBD**.

### Happy-path sequence

First calculation fails; automatic retry succeeds; an obsolete retry is refused.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant TQ as Cloud Tasks
    participant HA as Host app
    Fn->>DB: applyStatus applying
    Fn->>RA: computeRoutes(...)
    RA-->>Fn: error
    Fn->>DB: applyStatus applyFailed, release activeRoundId (route version base kept)
    Fn->>TQ: enqueue route-apply retry
    DB-->>HA: Apply Failed banner with Retry
    alt automatic retry
        TQ->>Fn: retry(roundId)
    else host taps Retry
        HA->>Fn: retryRouteApply(roomId, roundId)
    end
    Fn->>DB: check route version equals base
    alt version unchanged
        Fn->>RA: computeRoutes(...)
        RA-->>Fn: polyline, etaSec
        Fn->>DB: Txn route base to base+1, applyStatus applied
    else version changed since approval
        Fn-->>HA: failed-precondition ROUTE_OBSOLETE
    end
```

### Requirement-focused system architecture

Application status machine with two retry triggers and a version guard.

```mermaid
flowchart LR
    subgraph Device["Host device"]
        HA["Apply Failed banner: Retry"]
    end
    subgraph GCP["Trusted backend"]
        Apply["Apply core"]
        TQ["Cloud Tasks: route-apply queue"]
        Retry["Cloud Functions: retryRouteApply"]
        Meta[("RTDB: rounds/id/applyStatus")]
        Route[("RTDB: route version")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    Apply -->|"computeRoutes"| Routes
    Apply -->|"applying, applied, applyFailed"| Meta
    Apply -->|"schedule retry"| TQ
    TQ -->|"retry"| Apply
    HA -->|"retryRouteApply"| Retry
    Retry -->|"re-run with same decision"| Apply
    Route -->|"version guard"| Apply
```

### State and data

- ROUND `applyStatus`, `applyAttempts`, `appliedRouteVersion`; SHARED_ROUTE unchanged until success ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Repeated failures | Remain `applyFailed`; previous route authoritative; host informed |
| New round applied meanwhile | Old retry obsolete; stops |
| Duplicate retry tasks | Version guard and status check make them no-ops |
| Host offline | Automatic retries continue |

### Interfaces and contracts

- `applyApprovedRoute`, `retryRouteApply` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)); errors `ROUTE_OBSOLETE`, `PROVIDER_UNAVAILABLE`, `NOT_HOST`.

### Acceptance and test traceability

- **AT-35** (direct): forced route-calculation failure keeps the previous version, shows Apply Failed; a retry applies exactly once without a new vote.
- Emulator with a stubbed Routes client: fail then succeed; obsolete after another applied round; no new round created.

### Open questions and feasibility gates

- Retry count/backoff **TBD**; S5 for task timing.

---

## Appendix A — Status labels

| Label | Meaning |
| --- | --- |
| **Confirmed** | Owner-confirmed product rule or requirement from the PRD. |
| **Adopted default** | PRD working default for a formerly open decision; changeable without reopening owner rules. |
| **Proposed** | Design choice made in this package or recommended by the Stack; not owner-approved. |
| **Assumption** | Taken as true to proceed; must be checked. |
| **Feasibility gate** | Depends on an unproven provider or device capability (Stack spikes S1-S5 and related checks). |
| **Decision required** | Cannot be completed correctly until someone decides. Tracked by ID in the decision register. |
| **TBD** | Value not given by the sources; do not invent it in code. |

## Appendix B — Decisions referenced in this domain

Copied from `09-decisions-and-open-questions.md`. That register is authoritative if it changes.

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-02 | Voice command recognition for voting, duration selection, and host End Voting | VOTE-05 ("through voice"), AT-11, UX-01 | Decision required | Voice paths for voting cannot be built; buttons still work | Deterministic command grammar (accept, reject, duration N seconds, end voting) over STT: ILMU STT via backend (S2) or Android on-device recognizer; buttons always present | S2 results; latency on device | Owner + Eng | M2 |
| U-06 | Can a frozen-list voter with Left participation vote without rejoining? | VOTE-03 vs ROOM-12 | Proposed | Ambiguous authorization for `castVote` | Backend checks frozen list + verified membership; client must rejoin to read the round, so in practice rejoins first | Owner confirmation | Owner | M2 |
| U-07 | Visibility of individual votes | Stack §6 rules (votes readable by active members); PRD silent | Decision required | Privacy expectation unclear | Follow Stack (readable) for v1, or restrict reads to tally only | Owner preference | Owner | M2 |
| U-12 | Proposal change types | VOTE-01 ("destination or stop change") | Proposed | Contract for `change` incomplete | `setDestination`, `addStop`, `removeStop`; reorder **TBD** | Owner confirmation | Owner | M2 |
| U-25 | Where convoy travel mode (car or two-wheeler) is chosen and whether it can change | NAV-05 | Proposed | Route builder lacks an authoritative mode | Host chooses at `setInitialRoute`; fixed for the room in v1 | Owner confirmation | Owner | M1 |

### Proposed architecture decisions

| ID | Decision | Rationale | Affected |
| --- | --- | --- | --- |
| ADR-10 | `castVote` and finalization both transact on `rooms/{r}/rounds/{roundId}` | Serializes votes against closure without cross-path transactions | VOTE-02, VOTE-03, VOTE-07 |
| ADR-11 | `startVote` writes the round record first, then claims `meta/activeRoundId`; a failed claim deletes the unclaimed record | A crash can never leave `activeRoundId` pointing at a missing round; orphan records are unreferenced and harmless | VOTE-01, VOTE-11 |

## Appendix C — Error categories

Copied from `04-interfaces-and-command-contracts.md` (Proposed). Commands return an HttpsError code plus a stable `reason`.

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
