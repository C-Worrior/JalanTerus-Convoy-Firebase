# NAV-05 — Canonical convoy route definition

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-05 |
| Category | Navigation |
| PRD source | §6.1 Navigation; §10 navigation gate; §16 D-02 |
| Requirement text (summary) | The canonical convoy route consists of a route ID and version, destination, ordered stops, origin (the host's latest valid location when applied), a display polyline, and ETA. Every member navigates to the same destination and stops. Identical turn-by-turn paths are not guaranteed. Supported modes are car and motorcycle (two-wheeler), subject to provider support in Malaysia. |
| Status | **Adopted default.** **Feasibility gate S1.** Deviation acceptance **Decision required** ([DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** one agreed route definition that every device can follow, honest about path differences.
- **Actors:** Cloud Functions (builder), Routes API, member devices.
- **Trigger:** `setInitialRoute` or route application after an approved round.
- **Preconditions:** destination and stops resolved to place IDs; host has a stored location fix.
- **Postconditions:** `rooms/{r}/route` holds a complete versioned definition; devices navigate to the same destination and stops.
- **Out of scope:** guaranteeing identical turn-by-turn paths.

## Rules and authorization

- Built only by Cloud Functions; travel mode `DRIVE` or `TWO_WHEELER`.
- **Origin:** the host's latest stored fix from `locations/{hostUid}`. When the host has no recent fix (for example, host offline per ROOM-09), this design uses the most recent stored fix and records its age (**Proposed**, [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns)), because the origin only shapes the display polyline and ETA.
- Travel mode is chosen by the host at `setInitialRoute` and kept for the room (**Proposed**, [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- **Route token:** requested where supported. A device uses it only when near the route origin; otherwise it navigates to the same waypoints without the token (Stack §8). The PRD wording differs ([C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources)); S1 decides. "Near origin" distance **TBD** from S1.

## Happy-path sequence

The backend builds the canonical route; devices choose token or waypoint navigation.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant A as Member app near origin
    participant B as Member app far from origin
    participant NS as Navigation SDK
    Fn->>DB: read locations/hostUid (origin)
    Fn->>RA: computeRoutes(origin, ordered stops, destination, travelMode, request token)
    alt route computed
        RA-->>Fn: polyline, duration, distance, routeToken?
        Fn->>DB: Txn route version+1 (routeId, destination, stops, origin, polyline, etaSec, token)
        DB-->>A: route snapshot
        DB-->>B: route snapshot
        A->>NS: set destinations with route token
        B->>NS: set destinations(stops, destination) without token
        Note over A,B: paths may differ, deviations recorded for AT-40
    else provider error
        RA-->>Fn: error
        Fn->>DB: keep previous version, applyStatus applyFailed
    end
```

## Requirement-focused system architecture

Route builder in the backend; per-device token decision at the edge.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Builder["Cloud Functions: route builder"]
        Loc[("RTDB: locations/hostUid")]
        Route[("RTDB: rooms/r/route")]
        Sec["Secret Manager: Maps server key"]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Member device"]
        Decide["Token decision: near origin?"]
        NSDK["Navigation SDK"]
    end
    Loc -->|"host fix as origin"| Builder
    Sec -->|"server key"| Builder
    Builder -->|"computeRoutes request"| Routes
    Routes -->|"polyline, ETA, token"| Builder
    Builder -->|"versioned route"| Route
    Route -->|"route snapshot"| Decide
    Decide -->|"token or plain waypoints"| NSDK
```

## State and data

- SHARED_ROUTE fields per [03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions). Canonical; deleted at room end.
- Route token lifetime and constraints (routing preference, waypoint support) must be verified in official docs during S1.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API failure | No new version; Apply Failed and retry ([VOTE-13](../Proposals%20and%20voting/VOTE-13.md)) |
| Two-wheeler unsupported for a route | Error surfaced; mode support recorded in S1 (I-02) |
| Token rejected or expired on device | Navigate to waypoints without token |
| Host fix missing entirely | `HOST_LOCATION_UNAVAILABLE`; initial route cannot be set |

## Interfaces and contracts

- `setInitialRoute`, `applyApprovedRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).
- Routes API `computeRoutes` with route token where supported; Navigation SDK planned-route APIs ([08](../../08-integrations-and-feasibility-gates.md), I-01, I-02).

## Acceptance and test traceability

- **AT-40** (direct, with UX-04): members navigate to the canonical destination and stops; deviations are recorded.
- Unit: route record builder fills all NAV-05 fields; version increments by one.
- Device (S1): device A follows token polyline; device B starts about 300 m away; deviation and rerouting recorded.

## Open questions and feasibility gates

- S1; [C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources); [DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
