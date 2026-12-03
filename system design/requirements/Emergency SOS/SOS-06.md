# SOS-06 — Final status reaches the room; no automatic ending

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Distribute final status to every room member. When an incident is settled, remove its popup and red marker state and restore normal map styling. Other active incidents stay red. Dismissal, navigation, elapsed time and disconnection never resolve an incident. The five-second timeout applies only to the unsent confirmation prompt.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-06 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 6 |
| Requirement text | "Distribute the final status to the room. Do not end SOS automatically because time passes or the sender disconnects." |
| Status | **Confirmed.** Push on resolution not specified ([U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** everyone knows when the emergency is over, and it never silently disappears.
- **Actors:** Cloud Functions (`endSOS`), RTDB listeners, member apps.
- **Trigger:** authorized end ([SOS-05](SOS-05.md)); or elapsed time / disconnect (which must do nothing).
- **Preconditions:** incident exists.
- **Postconditions:** final status visible on every active member's device; active incidents persist across time and disconnects.
- **Out of scope:** room-end deletion, which removes all incidents ([ROOM-08](../Convoy%20room%20entry%20and%20membership/ROOM-08.md)).

## Rules and authorization

- No TTL, scheduled job, presence hook, or `onDisconnect` handler changes `sos/*/status`.
- `sweepExpiredRooms` evaluates whole-room inactivity only; it never ends individual incidents.
- Final status distributed via the `sos` listener; members offline at that moment see it on reconnect or on opening a notification ([SOS-07](SOS-07.md)).
- v1 sends no push for resolution (**Proposed**, [U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

## Happy-path sequence

Sender disconnects and time passes without effect; the eventual resolution reaches all members.

```mermaid
sequenceDiagram
    participant SA as Sender app
    participant DB as RTDB
    participant MA as Member app
    participant HA as Host app
    participant Fn as Cloud Functions
    SA--xDB: sender disconnects
    DB->>DB: presence/senderUid disconnected
    Note over DB: sos status stays active (no TTL, no hook)
    Note over MA: 30 minutes pass, incident still active
    HA->>Fn: endSOS(incidentId, resolved, hostConfirmed true)
    Fn->>DB: Txn active to resolved
    DB-->>MA: final status resolved, endedBy host
    MA->>MA: remove active marker, show resolution note
    opt member offline at the time
        MA->>DB: reconnect
        DB-->>MA: resolved status
    end
```

## Requirement-focused system architecture

Only `endSOS` can change status; distribution is by listener.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        EndCmd["Cloud Functions: endSOS"]
        Sos[("RTDB: sos/incidentId status")]
        Pres[("RTDB: presence")]
        Sweep["sweepExpiredRooms (room-level only)"]
    end
    subgraph Device["Member devices"]
        Apps["SOS banner and history"]
    end
    EndCmd -->|"final status txn"| Sos
    Sos -->|"listener delivers final status"| Apps
    Pres -.->|"no effect on status"| Sos
    Sweep -.->|"never ends single incidents"| Sos
```

## State and data

- SOS_INCIDENT final status kept until room end ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member offline at resolution | Sees resolved on reconnect |
| Notification tapped after resolution | Opens resolved incident ([SOS-07](SOS-07.md)) |
| Sender never returns, host offline | Incident remains active until someone authorized ends it or the room ends |

## Interfaces and contracts

- `endSOS`; `sos` listener ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-24** (direct): waiting or disconnecting the sender does not clear Active; final status reaches the room.
- Emulator: disconnect sender, advance time, status unchanged; code review: no status writes outside `endSOS`.

## Open questions and feasibility gates

- [U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
