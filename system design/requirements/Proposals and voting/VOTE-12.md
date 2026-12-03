# VOTE-12 — Awaiting Host expires to Kept after 2 minutes

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-12 |
| Category | Proposals and voting |
| PRD source | §6.4; §13; §16 D-05 |
| Requirement text | "A round Awaiting Host expires after 2 minutes without a host decision. Its outcome is recorded as Kept: the current route is retained, and the room can accept new proposals." |
| Status | **Adopted default.** **Feasibility gate S5** for task timing. |

## Purpose and scope

- **User need:** an absent host cannot block decisions indefinitely.
- **Actors:** Cloud Tasks, Cloud Functions, host.
- **Trigger:** 2 minutes elapse after entering Awaiting Host.
- **Preconditions:** status `awaitingHost`, no host decision.
- **Postconditions:** status `kept`; route unchanged; `activeRoundId` released.
- **Out of scope:** extending the window.

## Rules and authorization

- On entering Awaiting Host the finalizer sets `awaitingHostExpiresAt = now + 120 s` and enqueues `expireAwaitingHost` at that time.
- The expiry handler and any lazy check transition only if status is still `awaitingHost` and server time ≥ `awaitingHostExpiresAt`.
- Host decisions after the expiry time are refused (`NOT_AWAITING_HOST`), even if the task has not run yet.

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- ROUND: AwaitingHost -> Kept; `awaitingHostExpiresAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Task late | Lazy check and refusal of late host decisions preserve the 2-minute rule |
| Task duplicated | No-op |
| Host decided first | Task no-op |

## Interfaces and contracts

- `expireAwaitingHost` task; `resolveInconclusiveVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-34** (direct): an Awaiting Host round becomes Kept after 2 minutes.
- Emulator: injected clock past expiry -> Kept; late host decision refused; duplicate task no-op.
- S5: dispatch delay recorded for the awaiting-host queue.

## Open questions and feasibility gates

- S5 task timing.
