# VOTE-10 — Host sets the initial route without a vote

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-10 |
| Category | Proposals and voting |
| PRD source | §6.4; journey §7.2 step 6; §16 D-04 |
| Requirement text | "The host sets the room's first destination and stops directly, without a vote. All later changes use proposals." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** the convoy can start moving without a vote on the first plan.
- **Actors:** host, Cloud Functions, Routes API.
- **Trigger:** host sets destination and stops in a room with no route.
- **Preconditions:** room Active, `rooms/{r}/route` absent, host fix stored.
- **Postconditions:** route version 1 published; later changes only via [VOTE-01](VOTE-01.md).
- **Out of scope:** host editing after version 1 without a vote.

## Rules and authorization

- `setInitialRoute` requires `requireHost` and route absent; enforced by a create-if-absent transaction so concurrent calls publish once.
- Travel mode chosen here (**Proposed**, [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Destination and stops must resolve to place IDs.
- After version 1 exists the command returns `ROUTE_ALREADY_SET`.

## Happy-path sequence

Host publishes version 1; a second attempt is refused.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    H->>HA: set destination, stops, mode
    HA->>Fn: setInitialRoute(roomId, destination, stops, travelMode)
    Fn->>Fn: requireHost
    Fn->>DB: read route (absent), locations/hostUid
    Fn->>RA: computeRoutes(origin, stops, destination, mode, token)
    alt computed
        RA-->>Fn: polyline, etaSec, token
        Fn->>DB: Txn create route version 1 only if absent
        DB-->>HA: route version 1
    else provider error
        Fn-->>HA: unavailable PROVIDER_UNAVAILABLE, retry
    end
    HA->>Fn: setInitialRoute(...) again
    Fn-->>HA: failed-precondition ROUTE_ALREADY_SET
```

## Requirement-focused system architecture

Host-only one-time path into the versioned route.

```mermaid
flowchart LR
    subgraph Device["Host device"]
        Plan["Initial route screen"]
    end
    subgraph GCP["Trusted backend"]
        Init["Cloud Functions: setInitialRoute"]
        Guard["requireHost, route absent"]
        HostFix[("RTDB: locations/hostUid")]
        Route[("RTDB: rooms/r/route")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    Plan -->|"destination, stops, mode"| Init
    Init -->|"checks"| Guard
    HostFix -->|"origin"| Init
    Init -->|"computeRoutes"| Routes
    Routes -->|"polyline, ETA, token"| Init
    Init -->|"create version 1"| Route
```

## State and data

- SHARED_ROUTE: absent -> version 1 ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). No ROUND or PROPOSAL created.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API fails | Nothing written; host retries |
| Host fix missing | `HOST_LOCATION_UNAVAILABLE` |
| Concurrent calls | Transaction creates once; other gets `ROUTE_ALREADY_SET` |
| Member calls | `NOT_HOST` |
| Proposal before any route | `startVote` refused until a route exists (Proposed, `failed-precondition`) |

## Interfaces and contracts

- `setInitialRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).

## Acceptance and test traceability

- **AT-34** (direct): the host sets the initial route without a vote.
- Emulator: member call rejected; second call `ROUTE_ALREADY_SET`; concurrent calls one version.

## Open questions and feasibility gates

- [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns) travel mode; S1.
