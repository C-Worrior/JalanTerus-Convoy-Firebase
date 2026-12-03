# ROOM-10 — Location fix thresholds for first-join validation

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-10 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §11 location trust; §16 D-03 |
| Requirement text | "First-join proximity validation requires host and entrant location fixes no older than 30 seconds, each with reported accuracy of 50 metres or better, and a distance of at most 100 metres between the reported coordinates. Otherwise the entrant receives a retry state. Both thresholds are configurable constants." |
| Status | **Adopted default.** PRD §13 still calls thresholds undecided ([C-02](../../09-decisions-and-open-questions.md#conflicts-between-sources)). |

## Purpose and scope

- **User need:** proximity decisions use trustworthy-enough fixes and explain clearly when they cannot.
- **Actors:** entrant app, host app (TripLocationService), Cloud Functions.
- **Trigger:** `requestJoin` for a first-time entrant (also reused by `createRoom` and `findNearbyRooms` for the caller's own fix).
- **Preconditions:** location permission; host app sharing location.
- **Postconditions:** both fixes valid -> distance check ([ROOM-02](ROOM-02.md)); otherwise a retry state with the specific reason and no entry.
- **Out of scope:** proving coordinates are genuine ([DR-10](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)).

## Rules and authorization

- Backend constants (Stack §8): `MAX_FIX_AGE_SEC = 30`, `MAX_ACCURACY_M = 50`, `MAX_JOIN_DISTANCE_M = 100`, `DISCOVERY_RADIUS_M = 200`. Configurable on the backend only (Proposed: function parameters).
- **Entrant fix age (Proposed):** the payload carries `ageMs` computed on the device from the monotonic elapsed-realtime clock, not wall-clock time, so device clock changes do not matter. Still client-reported.
- **Host fix age:** `now − ts`, where `ts` is the RTDB server timestamp of the host's write ([ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); TripLocationService writes only freshly obtained fixes.
- Mock: the app rejects mock fixes locally and sends `isMock`; the backend rejects any fix with the mock flag (Stack §8). Host records must carry `mock == false` (Rules).
- Missing, stale, or inaccurate data never authorizes entry (PRD §11).

## Happy-path sequence

Backend evaluates each threshold before distance; each failure returns a specific retry reason.

```mermaid
sequenceDiagram
    participant EA as Entrant app
    participant FLP as Fused Location Provider
    participant Fn as Cloud Functions
    participant DB as RTDB
    EA->>FLP: request current fix
    FLP-->>EA: lat, lng, accuracy, elapsed time, mock flag
    EA->>EA: compute ageMs, reject locally if mock
    EA->>Fn: requestJoin(roomRef, fix with ageMs, isMock)
    Fn->>DB: read locations/hostUid (ts server time, accuracy, mock)
    alt entrant isMock
        Fn-->>EA: LOCATION_MOCK
    else entrant ageMs over 30 s
        Fn-->>EA: LOCATION_STALE
    else entrant accuracy over 50 m
        Fn-->>EA: LOCATION_INACCURATE
    else host fix missing, older than 30 s, over 50 m, or mock
        Fn-->>EA: HOST_LOCATION_UNAVAILABLE
    else both valid
        Fn->>Fn: distance check at most 100 m (ROOM-02)
        Fn-->>EA: continue to entry setting
    end
    EA-->>EA: retry state names the failing condition
```

## Requirement-focused system architecture

Two fix sources with different age evidence feed one validator.

```mermaid
flowchart LR
    subgraph Entrant["Entrant device"]
        FLP["Fused Location Provider"]
        Pre["Join ViewModel: local mock and age precheck"]
    end
    subgraph Host["Host device"]
        HLoc["TripLocationService"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Security Rules: ts equals now, mock false"]
        HostFix[("RTDB: locations/hostUid")]
        Val["Cloud Functions: lib/geo validator"]
        Const["Backend constants: 30 s, 50 m, 100 m"]
    end
    FLP -->|"fix, elapsed time, mock flag"| Pre
    Pre -->|"fix with ageMs, isMock"| Val
    HLoc -->|"fix write"| Rules
    Rules -->|"validated record"| HostFix
    HostFix -->|"host fix, server ts"| Val
    Const -->|"thresholds"| Val
```

## State and data

- Reads LATEST_LOCATION (host); entrant fix stored in JOIN_REQUEST only when the request is accepted as pending ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)).
- Thresholds are configuration, not data.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Indoor poor accuracy | `LOCATION_INACCURATE`: "move to open sky and retry" |
| GPS warming up | `LOCATION_STALE` until a fresh fix arrives |
| Mock app active | `LOCATION_MOCK`: "disable mock location"; aggregate count in telemetry ([U-19](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Host app backgrounded and service stopped by OEM | `HOST_LOCATION_UNAVAILABLE`; host guided to exempt the app (PRD §11) |
| Device clock changed | No effect: ages use monotonic clock and server time |

## Interfaces and contracts

- `requestJoin` fix fields `lat`, `lng`, `accuracy`, `ageMs`, `isMock` ([04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)).
- Location record Rules ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-31** (direct): host or entrant fix older than 30 s, less accurate than 50 m, or marked mock yields a retry state and no entry.
- Unit: boundary values 30 s/30.001 s, 50 m/50.1 m; mock flag.
- Rules: location write with `mock: true` or client `ts` rejected.
- Device: mock-location app on a test phone.

## Open questions and feasibility gates

- [C-02](../../09-decisions-and-open-questions.md#conflicts-between-sources), [DR-10](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14), [U-19](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
