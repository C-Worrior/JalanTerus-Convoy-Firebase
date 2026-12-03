# ROOM-09 — No host transfer; room continues while host is offline

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-09 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §13 host rows |
| Requirement text | "Version 1 has no host transfer. If the host leaves or disconnects, the room continues; timed rounds still close, and host-only actions stay unavailable until the host returns. The UI shows that the host is offline. Only End Room ends the room." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** the convoy keeps working if the host loses signal.
- **Actors:** host, members, Cloud Functions, Cloud Tasks.
- **Trigger:** host presence becomes disconnected, or host calls `leaveRoom`.
- **Preconditions:** room Active.
- **Postconditions:** room stays Active; rounds close at deadlines; Awaiting Host rounds become Kept after 2 minutes; members see host offline.
- **Out of scope:** host transfer; members ending the room (24 h expiry still applies, [ROOM-08](ROOM-08.md)).

## Rules and authorization

- `meta.hostUid` never changes.
- Host offline indicator = host `presence.state == disconnected` or host participation Left (Proposed display rule).
- Host-only commands (`approveJoin`, `acceptAll`, `endVote`, `resolveInconclusiveVote`, `retryRouteApply`, `updateRoomSettings`, `endRoom`, host SOS end, music) remain `requireHost`; the UI disables them for others and shows why.
- Deadlines are server-side; no host device is needed for closure (Stack §7).

## Happy-path sequence

Host disconnects during a timed round that ends in a tie.

```mermaid
sequenceDiagram
    participant HA as Host app
    participant DB as RTDB
    participant MA as Member app
    participant TQ as Cloud Tasks
    participant Fn as Cloud Functions
    HA--xDB: connection lost
    DB->>DB: onDisconnect sets presence/hostUid disconnected
    DB-->>MA: host presence disconnected
    MA-->>MA: show Host offline, disable host-only actions
    TQ->>Fn: finalizeVote(roundId) at expiresAt
    Fn->>DB: Txn open to awaitingHost (tie), awaitingHostExpiresAt
    Fn->>TQ: enqueue expireAwaitingHost in 2 min
    TQ->>Fn: expireAwaitingHost(roundId)
    alt still awaitingHost
        Fn->>DB: status kept, release activeRoundId
    else host returned and decided
        Fn->>Fn: no-op
    end
    DB-->>MA: outcome Kept, route unchanged
```

## Requirement-focused system architecture

Presence drives the indicator; server tasks keep rounds moving without the host.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        HA["Host app: presence writer"]
        MA["Member apps: host offline banner"]
    end
    subgraph GCP["Trusted backend"]
        Pres[("RTDB: presence/hostUid")]
        Rounds[("RTDB: rounds")]
        TQ["Cloud Tasks"]
        Fn["Cloud Functions: voting"]
    end
    HA -->|"connected, onDisconnect"| Pres
    Pres -->|"host state"| MA
    TQ -->|"finalizeVote, expireAwaitingHost"| Fn
    Fn -->|"close round, Kept after 2 min"| Rounds
    Rounds -->|"outcome"| MA
    MA -.->|"host-only command rejected NOT_HOST"| Fn
```

## State and data

- PRESENCE (ephemeral) for host; ROUND transitions per [VOTE-12](../Proposals%20and%20voting/VOTE-12.md); ROOM `hostUid` constant.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Host returns | Presence connected; host actions available again |
| Pending join requests | Remain pending ([ROOM-03](ROOM-03.md)) |
| Apply Failed while host offline | Automatic backend retry continues; manual retry waits for host ([VOTE-13](../Proposals%20and%20voting/VOTE-13.md)) |
| Approved route needs origin | Host's most recent stored fix used ([U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Host never returns | Room ends after 24 h without any member activity, or continues while members are active |

## Interfaces and contracts

- Presence write ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)); `finalizeVote`, `expireAwaitingHost` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-30** (direct): with the host offline, the room continues, timed rounds close, and host-only actions are unavailable.
- Emulator: host client disconnected; finalize via task; member `endVote` rejected.
- Device: host phone in airplane mode during a round.

## Open questions and feasibility gates

- Route origin when host offline [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns); Cloud Tasks timing S5.
