# ROOM-07 — Backend-only nearby discovery

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-07 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §16 D-03 |
| Requirement text | "Nearby discovery runs only through trusted backend lookup. It returns room name, room code, and host display name for Active rooms whose host is within about 200 metres of the requester's valid location. It never returns host coordinates. The discovery index is unreadable by clients." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** find the convoy at the meeting point without typing a code.
- **Actors:** requester, host (index location source), Cloud Functions.
- **Trigger:** requester opens Nearby Rooms.
- **Preconditions:** requester signed in with a valid fix (fresh, accurate, not mock).
- **Postconditions:** list of `{roomId, name, code, hostDisplayName}`; nothing written. Joining still requires [ROOM-02](ROOM-02.md).
- **Out of scope:** coordinates or distances in the response; discovery of Ended rooms.

## Rules and authorization

- `discoveryIndex` has `.read: false` and `.write: false` for clients; only Cloud Functions use it.
- Query: geofire-common geohash ranges around the requester, then true-distance filter ≤ `DISCOVERY_RADIUS_M` (200).
- Candidates are re-checked against the host's live fix in `locations/{hostUid}`; rooms whose host fix is stale or inaccurate are excluded (**Proposed**, [U-13](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Index written at `createRoom`, rewritten by host `updateRoomSettings` with a fix, deleted at room end. No function runs per location write (Stack §6).

## Happy-path sequence

Requester discovers a room; a direct index read is denied.

```mermaid
sequenceDiagram
    actor R as Requester
    participant RA as Requester app
    participant Fn as Cloud Functions
    participant DB as RTDB
    R->>RA: Nearby Rooms
    RA->>Fn: findNearbyRooms(fix)
    Fn->>Fn: validate fix (age, accuracy, mock)
    Fn->>Fn: geohash query bounds for 200 m
    loop each bound
        Fn->>DB: discoveryIndex orderBy geohash in range
    end
    Fn->>Fn: filter by true distance at most 200 m
    Fn->>DB: read meta/status and locations/hostUid for candidates
    Fn->>Fn: keep Active rooms with fresh host fix within about 200 m
    Fn-->>RA: name, code, host display name (no coordinates)
    alt client reads index directly
        RA->>DB: read discoveryIndex
        DB-->>RA: PERMISSION_DENIED
    end
```

## Requirement-focused system architecture

Index and coordinates stay inside the trusted boundary.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        RA["Requester app"]
        HA["Host app"]
    end
    subgraph GCP["Trusted backend"]
        Disc["Cloud Functions: findNearbyRooms"]
        Geo["geofire-common, lib/geo"]
        Idx[("RTDB: discoveryIndex (deny all clients)")]
        Live[("RTDB: meta, locations/hostUid")]
        Set["Cloud Functions: createRoom, updateRoomSettings"]
    end
    HA -->|"fix at create or settings update"| Set
    Set -->|"geohash, lat, lng"| Idx
    RA -->|"findNearbyRooms(fix)"| Disc
    Disc -->|"range bounds"| Geo
    Idx -->|"candidates"| Disc
    Live -->|"status, host live fix"| Disc
    Disc -->|"name, code, host name only"| RA
```

## State and data

- DISCOVERY_ENTRY: `geohash`, `lat`, `lng`, `updatedAt`; backend-only; deleted at room end ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)). Index on `geohash` (Proposed).
- Response data is derived and not stored.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Requester fix invalid | `LOCATION_*` retry state |
| No rooms found | Empty list; offer code entry |
| Host moved from index location | Live-fix re-check excludes; host can re-index via settings |
| Scanning abuse | Rate limits **Decision required** ([DR-05](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) |

## Interfaces and contracts

- `findNearbyRooms(fix)` -> list ([04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)); `updateRoomSettings(fix)` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)).

## Acceptance and test traceability

- **AT-28** (direct): only Active rooms within about 200 m returned, with no coordinates; direct client read of the index denied.
- Unit: geohash bounds and distance filter with fixed coordinates.
- Rules: deny read/write on `discoveryIndex`.
- Emulator: ended room absent; host with stale fix excluded.

## Open questions and feasibility gates

- [U-13](../../09-decisions-and-open-questions.md#newly-identified-unknowns), [DR-05](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); geofire-common version (I-21).
