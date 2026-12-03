# SOS-10 — Incident survives the sender leaving

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Leaving or disconnecting does not settle SOS. Keep the active incident and available last-known/activation marker for remaining room members. Preserve the confirmed-host fallback and existing rejoin-first interpretation for departed senders.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-10 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "If the sender leaves the room, the incident remains active and visible. The host can end it with extra confirmation." |
| Status | **Adopted default.** Sender's own resolution after leaving: [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

## Purpose and scope

- **User need:** an emergency is not lost because the sender left or was disconnected from the room.
- **Actors:** sender, host, Cloud Functions.
- **Trigger:** sender calls `leaveRoom` with an active incident.
- **Preconditions:** incident Active.
- **Postconditions:** incident unchanged and visible to active members; host can end it with confirmation.
- **Out of scope:** ending incidents on leave.

## Rules and authorization

- `leaveRoom` touches only participation, own location, and own presence (ROOM-12, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); never `sos`.
- After leaving, the sender cannot read the room ([ROOM-12](../Convoy%20room%20entry%20and%20membership/ROOM-12.md)); to resolve it themselves they rejoin without checks (**Proposed**, [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Host ending uses `endSOS` with `hostConfirmed: true` ([SOS-05](SOS-05.md)).

## Happy-path sequence

Sender leaves; incident persists; host ends it with confirmation.

```mermaid
sequenceDiagram
    participant SA as Sender app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant MA as Member app
    participant HA as Host app
    SA->>Fn: leaveRoom(roomId)
    Fn->>DB: participants/sender left, delete locations/sender
    Note over DB: sos/id status active (untouched)
    DB-->>MA: incident still active, activation pin shown
    alt host ends
        HA->>HA: End SOS, confirm again
        HA->>Fn: endSOS(id, resolved, hostConfirmed true)
        Fn->>DB: Txn active to resolved, endedByRole host
    else sender rejoins and resolves (U-05)
        SA->>Fn: rejoinRoom then endSOS(id, resolved)
        Fn->>DB: Txn active to resolved, endedByRole sender
    end
    DB-->>MA: final status
```

## Requirement-focused system architecture

Leave path and incident path are disjoint.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        SA["Sender app"]
        HA["Host app: End SOS with confirmation"]
        MA["Member apps"]
    end
    subgraph GCP["Trusted backend"]
        Leave["Cloud Functions: leaveRoom"]
        EndCmd["Cloud Functions: endSOS"]
        Part[("RTDB: participants, locations")]
        Sos[("RTDB: sos/id")]
    end
    SA -->|"leave"| Leave
    Leave -->|"left, delete own location"| Part
    Leave -.->|"never touches"| Sos
    HA -->|"endSOS hostConfirmed"| EndCmd
    EndCmd -->|"final status"| Sos
    Sos -->|"visible while active"| MA
```

## State and data

- SOS_INCIDENT unchanged by PARTICIPATION changes ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Host offline | Incident stays active until host returns, sender rejoins and resolves, or room ends |
| Sender rejoins | Can resolve as sender (Proposed) |

## Interfaces and contracts

- `leaveRoom` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)); `endSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-39** (direct): the sender leaving keeps the incident active and the host can end it.
- Emulator: leave with active incident; status unchanged; host end with flag succeeds.

## Open questions and feasibility gates

- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
