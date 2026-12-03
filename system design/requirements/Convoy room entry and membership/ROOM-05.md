# ROOM-05 — Persistent room-specific verification

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-05 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; rule 2 in §5.1 |
| Requirement text | "Persist verified membership for that room. Returning members do not repeat proximity validation or approval." |
| Status | **Confirmed.** Host removal of verified members **Decision required** ([DR-01](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** a member who left, lost signal, or drove far ahead can return to the same room without re-verification.
- **Actors:** returning verified member, Cloud Functions.
- **Trigger:** member taps the room in the restore list, or enters its code/link again.
- **Preconditions:** `verifiedMembers/{uid}` exists for that room; room Active.
- **Postconditions:** participation Active; listeners resume.
- **Out of scope:** first entry into other rooms ([ROOM-06](ROOM-06.md)).

## Rules and authorization

- Verified membership survives leaving, distance changes, and disconnection; it is deleted only when the room ends ([ROOM-08](ROOM-08.md)) or by a future removal policy (DR-01).
- `rejoinRoom` requires `verifiedMembers/{uid}` and nothing else: no proximity, no approval, entry setting ignored.
- `requestJoin` by an already verified user short-circuits to `alreadyVerified` and reactivates participation.
- Verification is stored separately from participation and presence (PRD §8).

## Happy-path sequence

A verified member far from the host rejoins after leaving.

```mermaid
sequenceDiagram
    actor M as Returning member
    participant MA as Member app
    participant DB as RTDB
    participant Fn as Cloud Functions
    MA->>DB: read userRooms/uid
    DB-->>MA: roomId, name
    M->>MA: Rejoin room (5 km from host)
    MA->>Fn: rejoinRoom(roomId)
    Fn->>DB: read verifiedMembers/uid, meta/status
    alt verified and room active
        Fn->>DB: participants/uid status active
        Fn-->>MA: room summary
        DB-->>MA: meta, route, active round, sos listeners resume
    else not verified
        Fn-->>MA: permission-denied NOT_VERIFIED
        MA-->>M: Join requires being near the host
    else room ended
        Fn-->>MA: not-found ROOM_NOT_FOUND
    end
```

## Requirement-focused system architecture

Restore list plus a check-free rejoin command.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Home["Home: my rooms"]
        Repo["RoomRepository"]
    end
    subgraph GCP["Trusted backend"]
        Rejoin["Cloud Functions: rejoinRoom"]
        UR[("RTDB: userRooms/uid")]
        VM[("RTDB: verifiedMembers/uid")]
        Part[("RTDB: participants/uid")]
    end
    UR -->|"rooms to restore (owner read)"| Home
    Home -->|"rejoin request"| Repo
    Repo -->|"rejoinRoom(roomId)"| Rejoin
    VM -->|"verification exists"| Rejoin
    Rejoin -->|"status active"| Part
    Part -->|"read access regained"| Repo
```

## State and data

- VERIFIED_MEMBER (persistent until room end), PARTICIPATION (Left -> Active), USER_ROOM (restore list) ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Rejoin retried | Idempotent |
| Room ended | `ROOM_NOT_FOUND`; restore entry already deleted at end |
| Reinstall | Same Google account keeps UID and verification ([ROOM-11](ROOM-11.md)) |
| Lost Google account | Verification lost; **Decision required** ([DR-02](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) |

## Interfaces and contracts

- `rejoinRoom`, `requestJoin` short-circuit ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle), [04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)).

## Acceptance and test traceability

- **AT-04** (direct): verified member leaves and rejoins more than 100 m away without renewed approval.
- Emulator: rejoin with Approval Required and links disabled still succeeds; unverified user gets `NOT_VERIFIED`.
- Device: rejoin from a distant location.

## Open questions and feasibility gates

- [DR-01](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) removal; [DR-02](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) identity recovery.
