# VOTE-08 — Host fallback for tied or inconclusive results

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-08 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 8 in §5.1 |
| Requirement text | "A tied or otherwise inconclusive result allows the host to approve the proposed change or retain the route. Until a decision is applied, retain the current route." |
| Status | **Confirmed.** Expiry after 2 minutes per [VOTE-12](VOTE-12.md). |

## Purpose and scope

- **User need:** ties do not stall the convoy; the host breaks them.
- **Actors:** host, Cloud Functions, Cloud Tasks.
- **Trigger:** finalizer records `awaitingHost`.
- **Preconditions:** round status `awaitingHost`, server time before `awaitingHostExpiresAt`.
- **Postconditions:** approve -> Approved -> route application; keep -> Kept, slot released. Current route unchanged until an applied decision.
- **Out of scope:** overturning a clear rejection ([VOTE-09](VOTE-09.md)); fallback by anyone but the host.

## Rules and authorization

- "Inconclusive" = Accept equals Reject at closure (including 0-0). No other inconclusive condition is defined in the sources.
- `resolveInconclusiveVote(decision)` requires `requireHost` and status `awaitingHost` before expiry; otherwise `NOT_AWAITING_HOST`.
- Decision recorded as `hostDecision {decision, decidedAt, decidedBy}`.
- Approve and Keep are large single-tap buttons ([UX-04](../Non-voice%20interaction/UX-04.md)).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- ROUND: AwaitingHost -> Approved (host approves) | Kept (host keeps or expiry). HOST_DECISION stored on the round ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Host offline | Expiry to Kept after 2 min ([VOTE-12](VOTE-12.md)) |
| Decision retried | Same decision after commit -> returns current status |
| Decision and expiry race | Transactions serialize; first wins |
| Approved but route calc fails | Apply Failed, previous route kept ([VOTE-13](VOTE-13.md)) |

## Interfaces and contracts

- `resolveInconclusiveVote`, `expireAwaitingHost` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-12** (direct): tied result lets the host approve or keep; a clear Reject win is not turned into host fallback.
- Emulator: non-host call -> `NOT_HOST`; call on rejected round -> `NOT_AWAITING_HOST`.

## Open questions and feasibility gates

None identified from the source documents.
