# VOTE-11 — At most one active round per room

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-11 |
| Category | Proposals and voting |
| PRD source | §6.4; §13; §16 D-04 |
| Requirement text | "Each room has at most one active round. A round counts as active while Open or Awaiting Host. A new proposal during an active round receives a busy response that identifies the current round." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** the group decides one thing at a time.
- **Actors:** proposers (members or assistant core), Cloud Functions.
- **Trigger:** `startVote` while a round is Open or Awaiting Host.
- **Preconditions:** room Active.
- **Postconditions:** exactly one active round; others receive `ROUND_BUSY` with `currentRoundId`.
- **Out of scope:** queuing proposals.

## Rules and authorization

- `meta/activeRoundId` is the single slot, changed only by transactions: null -> roundId on claim; roundId -> null on release (only if equal).
- Released when the round reaches Rejected, Kept, Applied, or Apply Failed (Stack §7). Held during Approved/Applying.
- Creation order (**Proposed**, [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)): write the round record, then claim; a failed claim deletes the unclaimed record. An orphan record left by a crash is never referenced by `activeRoundId` and is harmless.
- Before claiming, `startVote` lazily finalizes an expired active round (and expires an overdue Awaiting Host) so the slot is not held past deadlines.

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- ROOM `activeRoundId` ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)); ROUND records ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Concurrent proposals | One claim wins; others busy |
| Late duplicate release | Release only if slot equals that round |
| Slot held by expired open round | Lazy finalization on next `startVote` |
| AI recommendation while busy | Stored; proposed after release (Proposed, [AI-05](../AI%20destination%20assistant/AI-05.md)) |

## Interfaces and contracts

- `startVote` -> `ROUND_BUSY {currentRoundId}` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-34** (direct): a proposal during an Open or Awaiting Host round gets a busy response.
- Emulator: parallel `startVote` calls -> one round; release-on-terminal-state for each terminal status.

## Open questions and feasibility gates

- [ADR-11](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
