# VOTE-06 — Timed closure and Free Control with host-only early close

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-06 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 7 in §5.1 |
| Requirement text | "Support timed closure and Free Control. In Free Control, only the host may close early using DONE VOTE or End Voting. The configured deadline still closes the round if the host does nothing." |
| Status | **Confirmed.** **Feasibility gate S5** for deadline backstop. |

## Purpose and scope

- **User need:** the host can end a discussion once everyone has voted, without waiting.
- **Actors:** host, members, Cloud Functions, Cloud Tasks.
- **Trigger:** host taps DONE VOTE / End Voting (or voice command), or the deadline passes.
- **Preconditions:** round open; for early close, `mode == free`.
- **Postconditions:** round closed once with `closedBy` = `host` or `deadline`.
- **Out of scope:** early close of Timed rounds; member early close.

## Rules and authorization

- `endVote` requires `requireHost`, `mode == free`, status open, and server time before `expiresAt`. Timed rounds -> `INVALID_MODE`; non-host -> `NOT_HOST`.
- Finalization logic is shared with the deadline path ([VOTE-07](VOTE-07.md)); closure is idempotent.
- Host voice command "DONE VOTE" uses the same command after speech recognition ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); a member's identical voice command is rejected the same way (AT-11).
- End Voting button: large single tap ([UX-04](../Non-voice%20interaction/UX-04.md)); shown only to the host.

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- ROUND `mode`, `status`, `closedBy`, `closedAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| `endVote` retried | After closure returns `ROUND_CLOSED` with outcome |
| Host offline in Free Control | Deadline closes it ([ROOM-09](../Convoy%20room%20entry%20and%20membership/ROOM-09.md)) |
| `endVote` races deadline | Whichever transaction commits first closes; the other is a no-op |
| Task duplicated | No-op |

## Interfaces and contracts

- `endVote`, `finalizeVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-10** (direct): Free Control expires without DONE VOTE.
- **AT-11** (direct): only the host can close Free Control early through voice or button; a member's identical command is rejected.
- Emulator: `endVote` on Timed round -> `INVALID_MODE`; concurrent `endVote` + task -> single closure.

## Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice command; S5.
