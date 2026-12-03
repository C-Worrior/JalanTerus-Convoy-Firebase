# VOTE-07 — Most-votes-wins tally

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-07 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 6 in §5.1; Stack §7 |
| Requirement text | "At closure, compare valid Accept and Reject totals. Accept greater than Reject approves; Reject greater than Accept rejects. Abstentions and missing responses add to neither total. No minimum turnout or absolute-majority quota has been specified." |
| Status | **Confirmed.** Must not be replaced by a majority-of-all-members rule (Stack §7). |

## Purpose and scope

- **User need:** an understandable result: the side with more votes wins.
- **Actors:** finalizer in Cloud Functions.
- **Trigger:** deadline (task or lazy) or host early close in Free Control.
- **Preconditions:** round open.
- **Postconditions:** `tally {accept, reject}` and status `approved`, `rejected`, or `awaitingHost` recorded once.
- **Out of scope:** quorum, weighting, ranked choices.

## Rules and authorization

- Pure function `lib/tally.ts`: input = votes of uids in `eligibleVoters`; output = outcome.
- Accept > Reject -> approved. Reject > Accept -> rejected. Equal (including 0-0, possible only for AI proposals with no votes) -> awaitingHost ([VOTE-08](VOTE-08.md)).
- Missing votes count for neither side; no turnout threshold.
- Example (required): 8 eligible, 3 Accept, 2 Reject, 3 absent -> **approved**. 2 Accept, 3 Reject -> **rejected**.
- Authoritative only in the backend; clients display `tally` and never compute outcomes.

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- ROUND: Open -> Approved | Rejected | AwaitingHost; `tally` stored ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Finalizer repeated | Status not open -> no-op |
| Votes from outside list | Cannot exist (rejected at cast); tally still filters by list defensively |
| Crash after approved before apply | Apply is re-driven by a retry task or host retry (Proposed; [VOTE-13](VOTE-13.md)) |

## Interfaces and contracts

- `finalizeVote` task and lazy path ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-07** (direct): 8 eligible, 3 Accept, 2 Reject, 3 absent -> approve; 2 Accept, 3 Reject -> reject and keep route.
- Unit (`node:test`): table of tallies incl. 0-0, 1-1, 1-0, 0-1, 3-2-absent-3.
- Emulator: outcome written once under duplicate finalization.

## Open questions and feasibility gates

None identified from the source documents.
