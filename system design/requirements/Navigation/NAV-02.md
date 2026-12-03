# NAV-02 — Same active convoy route on all members' devices

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-02 |
| Category | Navigation |
| PRD source | §6.1 Navigation |
| Requirement text | "Display the same active convoy route, destination, stops, and shared ETA information across room members' devices after an approved update." |
| Status | **Confirmed.** **Feasibility gate S1** for device guidance conformity. |

## Purpose and scope

- **User need:** everyone in the convoy understands the active route and agreed stops (PRD §3).
- **Actors:** active members (readers); Cloud Functions (sole writer).
- **Trigger:** a new route version is published by `setInitialRoute` ([VOTE-10](../Proposals%20and%20voting/VOTE-10.md)) or by route application after an approved round ([VOTE-09](../Proposals%20and%20voting/VOTE-09.md)).
- **Preconditions:** member has Active participation; `rooms/{r}/route` exists.
- **Postconditions:** each connected device renders the same `version`, destination, ordered stops, polyline, and shared ETA, and configures its Navigation SDK with the same destination and stops.
- **Out of scope:** identical turn-by-turn paths (NAV-05); individual recovery routes ([NAV-03](NAV-03.md)).

## Rules and authorization

- Only Cloud Functions write `rooms/{r}/route` (Rules `.write: false`).
- Clients render the route from the listener; they never compute or merge route versions.
- "Shared ETA" = `etaSec` computed by Routes API at apply time. Each device may additionally show its own Navigation SDK ETA, clearly labelled (Proposed, [U-18](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- A pending or failed application never changes what members see as the active route (VOTE-13).

## Happy-path sequence

An approved update reaches two members; each applies destination and stops to its own guidance.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant A as Member app A
    participant B as Member app B
    participant NS as Navigation SDK
    Fn->>DB: Txn route version n to n+1 (destination, stops, polyline, etaSec)
    DB-->>A: route listener: version n+1
    DB-->>B: route listener: version n+1
    A->>A: render polyline, stops, shared ETA
    B->>B: render polyline, stops, shared ETA
    alt device near route origin and routeToken present
        B->>NS: set destinations with route token
    else otherwise
        B->>NS: set destinations(stops, destination) without token
    end
    NS-->>B: guidance updated
    opt device offline during update
        DB-->>A: on reconnect, current version only
    end
```

## Requirement-focused system architecture

One backend writer, many read-only renderers; each device feeds its own Navigation SDK.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fn["Cloud Functions: voting"]
        DB[("RTDB: rooms/r/route")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Each member device"]
        Repo["RoomRepository route flow"]
        Map["Convoy map screen"]
        NavWrap["Navigation SDK wrapper"]
    end
    Fn -->|"computeRoutes"| Routes
    Routes -->|"polyline, duration, token"| Fn
    Fn -->|"versioned route write"| DB
    DB -->|"route snapshot"| Repo
    Repo -->|"version, stops, ETA"| Map
    Repo -->|"destination, stops, token"| NavWrap
```

## State and data

- Entity: SHARED_ROUTE ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)): `version`, `destination`, `stops[]`, `origin`, `polyline`, `etaSec`, `travelMode`, `routeToken?`.
- **Canonical** in RTDB; device copies are **cached** renderings. Retained until room end (ROOM-08).
- Readable by active members only.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Device offline at publish | Listener delivers the current version on reconnect; intermediate versions are skipped |
| Navigation SDK rejects route token | Fall back to destination + stops without token; record in S1 |
| Route calculation fails | No new version; previous route remains authoritative ([VOTE-13](../Proposals%20and%20voting/VOTE-13.md)) |
| Member left the room | Read denied (ROOM-12); app stops rendering |
| Stale render | Version number shown in UI (Proposed) so testers can compare devices |

## Interfaces and contracts

- Read: `rooms/{r}/route` listener ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Write: `applyApprovedRoute`, `setInitialRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).
- Provider: Routes API `computeRoutes` (backend).

## Acceptance and test traceability

- **AT-13** (direct): an approved update appears once across devices; recovery or SOS navigation does not overwrite it.
- Emulator: two clients observe the same version after one apply; repeated apply produces no second version.
- Device: two or more phones show identical destination, stops, and version; route-update latency recorded (target **TBD**, PRD §12).

## Open questions and feasibility gates

- S1 route-token behaviour and [C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources).
- Shared ETA refresh [U-18](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
- Deviation acceptance [DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
