# VOTE-01 — Any member proposes; proposer's acceptance is their vote

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-01 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 4 in §5.1; journey §7.3 |
| Requirement text | "Let any member propose a destination or stop change. Record a member-proposer's acceptance as that person's one vote. Do not apply a proposal immediately." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** anyone in the convoy can suggest a stop or new destination; the group decides.
- **Actors:** proposing member (any active member, host included), Cloud Functions.
- **Trigger:** member selects a place and taps Propose.
- **Preconditions:** Active participation; no active round ([VOTE-11](VOTE-11.md)); a canonical route exists ([VOTE-10](VOTE-10.md)).
- **Postconditions:** proposal and Open round recorded; proposer's Accept stored as their one vote; route unchanged.
- **Out of scope:** AI-sourced proposals (no automatic vote, [AI-07](../AI%20destination%20assistant/AI-07.md)); Co-Pilot proposals ([CP-04](../Co-Pilot/CP-04.md)).

## Rules and authorization

- `requireActiveMember`; the proposer is on the frozen list by construction (verified + Active at open).
- Change types (Proposed, [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns)): `setDestination`, `addStop`, `removeStop`; places must resolve to a Places place ID.
- The proposer's vote is written by the backend as `votes/{proposerUid} = accept` in the same round creation; the proposer cannot later change it ([VOTE-03](VOTE-03.md)).
- Nothing is applied until a winning or host-approved decision and successful route calculation ([VOTE-09](VOTE-09.md)).
- Round record is written first, then the slot is claimed; a busy claim deletes the unclaimed record (**Proposed**, [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- PROPOSAL (`source = member`, `proposerUid`), ROUND (open), ELIGIBLE_VOTER, VOTE (proposer accept) ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).
- Round: [*] -> Open.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Retry after timeout | Client request ID returns the same round (Proposed); no second proposal |
| Active round exists | `ROUND_BUSY` naming current round ([VOTE-11](VOTE-11.md)) |
| Place not resolvable | `PLACE_UNRESOLVED` |
| Left member proposes | `NOT_ACTIVE_MEMBER` |
| Crash after claim before task enqueue | Lazy finalization closes the round on the next room command |

## Interfaces and contracts

- `startVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)). Errors: `NOT_ACTIVE_MEMBER`, `ROUND_BUSY`, `INVALID_CHANGE`, `INVALID_DURATION`, `INVALID_MODE`, `PLACE_UNRESOLVED`.

## Acceptance and test traceability

- **AT-06** (direct): ordinary member proposes a stop; acceptance counted once; route unchanged while open.
- *AT-27* (supporting): direct client write to proposals/rounds/votes denied.
- Emulator: proposer vote present exactly once; retry produces no duplicate; route version unchanged.

## Open questions and feasibility gates

- [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns) change types; [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
