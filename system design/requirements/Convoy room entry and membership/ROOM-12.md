# ROOM-12 — Leaving removes read access; rejoin restores it

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-12 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §11 privacy; §16 D-10 |
| Requirement text | "A member who leaves a room has Left participation status. Until they rejoin, they cannot read the room's live locations, route, rounds, or SOS records. Rejoining uses their verified membership and needs no proximity check or approval." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** people who leave stop seeing the group's live data; returning is easy.
- **Actors:** member, Cloud Functions, Security Rules.
- **Trigger:** member taps Leave Room; later taps Rejoin.
- **Preconditions:** member is verified and Active.
- **Postconditions:** Left -> reads denied; Rejoin -> Active and reads allowed.
- **Out of scope:** removing verification (DR-01); deleting the member's votes or SOS incidents.

## Rules and authorization

- Read rules for `meta`, `locations`, `presence`, `route`, `proposals`, `rounds`, `sos`, `sosResponses`, `music`, `voice`, `aiSessions` require `participants/{auth.uid}/status == 'active'`.
- A Left member can still read own `participants/{uid}`, `verifiedMembers/{uid}`, own `joinRequests/{uid}`, and `userRooms/{uid}`.
- `leaveRoom` deletes the leaver's `locations/{uid}` and `presence/{uid}` (**Proposed**, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Leaving never changes verification, frozen eligibility, submitted votes, or the member's SOS incidents (VOTE-03, SOS-10).
- The app detaches its listeners on leave; whether the server revokes already-open listeners when rules change must be verified in the emulator.

## Happy-path sequence

Member leaves, is denied reads, then rejoins without checks.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant Fn as Cloud Functions
    participant DB as RTDB with Rules
    M->>MA: Leave Room
    MA->>Fn: leaveRoom(roomId)
    Fn->>DB: participants/uid left, delete locations/uid and presence/uid
    MA->>MA: detach room listeners
    MA->>DB: read rooms/r/locations
    DB-->>MA: PERMISSION_DENIED
    MA-->>M: You left this room. Rejoin?
    M->>MA: Rejoin
    MA->>Fn: rejoinRoom(roomId)
    Fn->>DB: verifiedMembers/uid exists, participants/uid active
    MA->>DB: read rooms/r/locations
    DB-->>MA: current locations
```

## Requirement-focused system architecture

Participation status is the switch evaluated by every read rule.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        MA["Room screen"]
        Repo["RoomRepository"]
    end
    subgraph GCP["Trusted backend"]
        Fn["Cloud Functions: leaveRoom, rejoinRoom"]
        Part[("RTDB: participants/uid")]
        Rules["Security Rules: status equals active"]
        Live[("RTDB: locations, route, rounds, sos")]
    end
    MA -->|"leave or rejoin"| Repo
    Repo -->|"command"| Fn
    Fn -->|"left or active"| Part
    Part -->|"status checked"| Rules
    Repo -->|"read request"| Rules
    Rules -->|"allowed only when active"| Live
```

## State and data

- PARTICIPATION: Active <-> Left ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)). LATEST_LOCATION and PRESENCE removed on leave (Proposed).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Leave retried | Idempotent |
| Leaver on an open round's frozen list | Still eligible; must rejoin to see the round ([U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Leaver has an active SOS | Incident stays active ([SOS-10](../Emergency%20SOS/SOS-10.md)); resolution path [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns) |
| Host leaves | Room continues ([ROOM-09](ROOM-09.md)) |
| Rejoin after room ended | `ROOM_NOT_FOUND` |

## Interfaces and contracts

- `leaveRoom`, `rejoinRoom` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)); Rules table ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-33** (direct): a member who leaves loses read access to live room data and regains it on rejoin without proximity or approval.
- Rules tests: each protected subtree denied for Left, allowed for Active.
- Emulator: listener behaviour after leave; location record removed.

## Open questions and feasibility gates

- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns), [U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns), [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
