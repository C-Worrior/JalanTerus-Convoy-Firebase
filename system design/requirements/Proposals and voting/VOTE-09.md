# VOTE-09 — Approval updates the shared route; rejection keeps it

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-09 |
| Category | Proposals and voting |
| PRD source | §6.4; rules 3, 8 in §5.1 |
| Requirement text | "An approved proposal updates the shared destination/stops, route, and ETA. An ordinary rejection leaves the current route unchanged. A clearly rejected proposal is not eligible for inconclusive-result override." |
| Status | **Confirmed.** Route calculation depends on **Feasibility gate S1** (Routes API behaviour). |

## Purpose and scope

- **User need:** decisions take effect exactly once and visibly.
- **Actors:** Cloud Functions (apply core), Routes API, members.
- **Trigger:** round reaches Approved (by tally or host fallback); or Rejected.
- **Preconditions:** Approved round with `baseRouteVersion`.
- **Postconditions:** approved -> new route version with updated destination/stops, polyline, ETA; rejected -> no route change, slot released.
- **Out of scope:** applying rejected proposals; host override of clear rejections.

## Rules and authorization

- New waypoint list derived from the current route plus `change`: `setDestination` replaces destination; `addStop` inserts at `stopIndex` if given, else appends before the destination; `removeStop` removes it (**Proposed**, [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Publication is a transaction on `rooms/{r}/route`: write only if `version == baseRouteVersion`, then increment ([ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) style single-node transaction). A repeated apply for the same round is a no-op.
- Rejected rounds never call the apply core; `resolveInconclusiveVote` refuses them (`NOT_AWAITING_HOST`).
- Origin and token per [NAV-05](../Navigation/NAV-05.md).

## Happy-path sequence

Approved round becomes one new route version; a rejected round changes nothing.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant MA as Member apps
    alt round approved
        Fn->>DB: applyStatus applying
        Fn->>DB: read route (version base), host fix
        Fn->>Fn: derive new destination and stops from change
        Fn->>RA: computeRoutes(origin, stops, destination, mode)
        RA-->>Fn: polyline, etaSec, token
        Fn->>DB: Txn route: version equals base, write version base+1
        Fn->>DB: applyStatus applied, appliedRouteVersion, release activeRoundId
        DB-->>MA: new route version (NAV-02)
    else round rejected
        Fn->>DB: status rejected, release activeRoundId
        DB-->>MA: outcome rejected, route unchanged
    end
```

## Requirement-focused system architecture

Approval feeds the apply core; rejection short-circuits.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fin["Finalizer or host fallback"]
        Apply["Apply core: derive waypoints"]
        Route[("RTDB: rooms/r/route (versioned)")]
        Meta[("RTDB: rounds/id/meta")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Member devices"]
        Map["Convoy map"]
    end
    Fin -->|"approved"| Apply
    Fin -->|"rejected: release slot"| Meta
    Apply -->|"computeRoutes"| Routes
    Routes -->|"polyline, ETA"| Apply
    Apply -->|"version-checked write"| Route
    Apply -->|"applied"| Meta
    Route -->|"new version"| Map
```

## State and data

- SHARED_ROUTE version n -> n+1; ROUND `applyStatus` and `appliedRouteVersion` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API fails | Apply Failed; previous route stays ([VOTE-13](VOTE-13.md)) |
| Route changed since approval | `ROUTE_OBSOLETE`; no overwrite |
| Apply invoked twice | Second sees version moved -> no-op |
| Removing a stop that no longer exists | `INVALID_CHANGE` at apply; Apply Failed with reason (Proposed) |

## Interfaces and contracts

- `applyApprovedRoute` (internal), `retryRouteApply` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)); Routes API.

## Acceptance and test traceability

- **AT-07** (direct): 2 Accept / 3 Reject keeps the current route.
- **AT-12** (direct): clear Reject win not turned into host fallback.
- **AT-13** (direct): approved update appears once across devices.
- *AT-27* (supporting): direct client route write rejected.
- Unit: waypoint derivation per change type. Emulator: double apply -> one version.

## Open questions and feasibility gates

- [U-12](../../09-decisions-and-open-questions.md#newly-identified-unknowns) change types and stop insertion; S1.
