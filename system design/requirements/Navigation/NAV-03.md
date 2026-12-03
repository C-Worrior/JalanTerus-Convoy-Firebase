# NAV-03 — Recovery options for a separated member

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-03 |
| Category | Navigation |
| PRD source | §6.1 Navigation; journey §7.6 |
| Requirement text | "Offer Return to Convoy Route and Use My Own Route to a separated member. The second option leads to the convoy destination through a suitable individual route." |
| Status | **Confirmed.** Guidance quality is subject to **Feasibility gate S1**. |

## Purpose and scope

- **User need:** a member who fell behind or took a wrong turn can reconnect without changing the group's route.
- **Actors:** separated member (any active member).
- **Trigger:** the member opens recovery options (PRD §7.6 step 1). Automatic separation detection is not specified; this design is member-initiated (**Assumption**).
- **Preconditions:** Active participation; a canonical route has been received at least once.
- **Postconditions:** only that member's Navigation SDK session changes; the canonical route and other members are unaffected.
- **Out of scope:** publishing the member's path; voting; changing stops for others.

## Rules and authorization

- Device-only decision; reads `rooms/{r}/route`, never writes it (Rules deny; [NAV-04](NAV-04.md)).
- **Return to Convoy Route (Proposed mechanism):** the app computes a rejoin point on the canonical polyline ahead of the member and sets destinations = rejoin point, remaining stops, destination.
- **Use My Own Route:** destinations = convoy destination via the Navigation SDK's own route. Whether remaining shared stops are included is **Decision required** ([U-23](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); this design routes to the destination only, per the PRD wording.
- Location sharing continues, so the group still sees the member (LOC-01).

## Happy-path sequence

Separated member chooses one recovery option; nothing shared is written.

```mermaid
sequenceDiagram
    actor M as Separated member
    participant App as Member app
    participant DB as RTDB
    participant NS as Navigation SDK
    DB-->>App: route listener: current version (cached)
    M->>App: open recovery options
    App-->>M: Return to Convoy Route / Use My Own Route
    alt Return to Convoy Route
        App->>App: compute rejoin point on canonical polyline ahead
        App->>NS: set destinations(rejoin point, remaining stops, destination)
    else Use My Own Route
        App->>NS: set destinations(convoy destination)
    end
    NS-->>App: personal guidance started
    Note over App,DB: no write to rooms/r/route
    opt canonical route changes during recovery
        DB-->>App: route version n+1
        App-->>M: prompt to update personal guidance
    end
```

## Requirement-focused system architecture

The recovery screen reads the canonical route and drives only the personal navigation session.

```mermaid
flowchart LR
    subgraph Device["Separated member device"]
        Rec["Recovery screen + ViewModel"]
        Repo["RoomRepository route flow"]
        NavWrap["Navigation SDK wrapper: personal session"]
        LocSvc["TripLocationService"]
    end
    subgraph GCP["Trusted backend"]
        DB[("RTDB")]
        Rules["Security Rules"]
    end
    DB -->|"canonical route (read)"| Repo
    Repo -->|"polyline, stops, destination"| Rec
    Rec -->|"rejoin or own-route waypoints"| NavWrap
    LocSvc -->|"own location write"| Rules
    Rules -->|"allowed own location"| DB
    NavWrap -.->|"no route write permitted"| Rules
```

## State and data

- Reads SHARED_ROUTE (canonical). Personal recovery route is **device-local** in the Navigation SDK session; not stored.
- Own LATEST_LOCATION continues to be written (ephemeral).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Offline, route cached in memory | Use last received route with "may be outdated" label; refresh on reconnect |
| No route received yet | Option disabled with explanation |
| Rejoin point unreachable / SDK error | Offer Use My Own Route; retry |
| Canonical route updated meanwhile | Prompt to re-plan to the new destination and stops |
| Reconnect after disconnection | Room state restored without proximity or approval ([ROOM-06](../Convoy%20room%20entry%20and%20membership/ROOM-06.md)) |

## Interfaces and contracts

- Read: `rooms/{r}/route` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Device: Navigation SDK destination APIs. No callable command.

## Acceptance and test traceability

- **AT-13** (direct): an individual recovery route does not overwrite the canonical route.
- Rules test: client write to `rooms/{r}/route` is denied.
- Unit: rejoin-point selection from a polyline and current position.
- Device: one phone deviates, uses each option; other phones' route version unchanged.

## Open questions and feasibility gates

- Own-route stops [U-23](../../09-decisions-and-open-questions.md#newly-identified-unknowns); separation detection not specified.
- S1 guidance quality.
