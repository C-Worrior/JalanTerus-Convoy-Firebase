# ROOM-06 — Restore room state after reconnection; verification is room-specific

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-06 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; journey §7.6 |
| Requirement text | "Restore current room information after reconnection. Verification for one room must not authorize first entry into another." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** after signal loss or app restart, the member sees the current route, round, and incidents; verification never leaks across rooms.
- **Actors:** member app, RTDB client, Cloud Functions.
- **Trigger:** network reconnect or app launch.
- **Preconditions:** member verified in room A.
- **Postconditions:** current state of room A restored; any attempt to enter room B runs full first-join checks.
- **Out of scope:** offline synchronization between phones (PRD §4.2).

## Rules and authorization

- Disconnection changes only presence; participation stays Active (PRD §8).
- On launch the app reads `userRooms/{uid}`, attaches listeners where participation is Active, and offers rejoin where Left.
- `requestJoin` for room B ignores verification in room A.
- Restored state is authoritative RTDB state; nothing cached locally overrides it.

## Happy-path sequence

Reconnect restores room A; a request for room B gets first-join checks.

```mermaid
sequenceDiagram
    participant MA as Member app
    participant DB as RTDB
    participant Fn as Cloud Functions
    Note over MA,DB: connection lost, presence onDisconnect sets disconnected
    MA->>DB: reconnect
    MA->>DB: presence/uid connected, re-register onDisconnect
    DB-->>MA: current meta, route version, active round, sos, locations
    MA->>MA: show eligibility only if uid in eligibleVoters and before expiresAt
    opt app relaunch
        MA->>DB: read userRooms/uid and participants/uid
        DB-->>MA: room A active
    end
    MA->>Fn: requestJoin(room B code, fix)
    Fn->>Fn: room B verifiedMembers has no uid
    alt within 100 m and fixes valid
        Fn-->>MA: pending or verified per room B setting
    else otherwise
        Fn-->>MA: TOO_FAR or LOCATION_* error
    end
```

## Requirement-focused system architecture

Listener resync for room A; independent check path for room B.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Restore["Launch restore: RoomRepository"]
        Listeners["Room A listeners"]
        Pres["Presence writer"]
    end
    subgraph GCP["Trusted backend"]
        UR[("RTDB: userRooms/uid")]
        RoomA[("RTDB: rooms/A subtrees")]
        Join["Cloud Functions: requestJoin"]
        RoomB[("RTDB: rooms/B/verifiedMembers")]
    end
    UR -->|"restore list"| Restore
    Restore -->|"attach"| Listeners
    RoomA -->|"current state after reconnect"| Listeners
    Pres -->|"connected and onDisconnect"| RoomA
    Restore -->|"requestJoin room B"| Join
    RoomB -->|"no verification found"| Join
```

## State and data

- PRESENCE changes; PARTICIPATION unchanged on disconnect; USER_ROOM used for restore. All restored data is **canonical** RTDB state.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Reconnect during an open round | Vote allowed only if on frozen list and before `expiresAt` ([VOTE-03](../Proposals%20and%20voting/VOTE-03.md)) |
| Reconnect after room ended | Data gone; "room ended or not available" ([U-14](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Reconnect after leaving | Left participation: rejoin offered ([ROOM-12](ROOM-12.md)) |
| Active SOS while offline | Incident shown on reconnect regardless of notification ([SOS-07](../Emergency%20SOS/SOS-07.md)) |

## Interfaces and contracts

- Listeners on room subtrees; `rejoinRoom`; `requestJoin` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle), [04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)).

## Acceptance and test traceability

- **AT-04** (direct): verification for room A does not authorize entry into room B.
- Emulator: client offline/online restores current route version; room B request runs proximity checks.
- Device: airplane-mode toggle during a trip; restore time recorded (target **TBD**, PRD §12).

## Open questions and feasibility gates

- [U-14](../../09-decisions-and-open-questions.md#newly-identified-unknowns) room-ended UX.
