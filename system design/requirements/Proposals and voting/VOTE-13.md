# VOTE-13 — Applying, Applied, and Apply Failed with retry

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-13 |
| Category | Proposals and voting |
| PRD source | §6.4; §8 route application; §13; §16 D-05 |
| Requirement text | "An approved decision moves to Applying. A successful route calculation publishes a new route version and marks the decision Applied. A calculation failure marks it Apply Failed: the previous route stays active, the backend retries automatically, and the host may trigger a manual retry. A retry reuses the approved decision and never opens a new vote." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** provider failures never leave devices disagreeing or force a re-vote.
- **Actors:** Cloud Functions, Cloud Tasks, Routes API, host.
- **Trigger:** round Approved; route calculation fails; retry timer or host Retry.
- **Preconditions:** approved round with `baseRouteVersion`.
- **Postconditions:** success -> one new route version and `applied`; failure -> `applyFailed`, previous route active, slot released, retries scheduled.
- **Out of scope:** opening a new vote on failure.

## Rules and authorization

- `applyStatus`: `applying` -> `applied` | `applyFailed`; `applyFailed` -> `applying` on retry.
- Apply Failed releases `activeRoundId` (PRD D-05).
- Every retry checks `route.version == baseRouteVersion`; if not, the retry is refused as obsolete (`ROUTE_OBSOLETE`) and automatic retries stop.
- Manual retry: `retryRouteApply` by host only (single tap, [UX-04](../Non-voice%20interaction/UX-04.md)).
- Automatic retry count and backoff: **TBD**.

## Happy-path sequence

First calculation fails; automatic retry succeeds; an obsolete retry is refused.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant TQ as Cloud Tasks
    participant HA as Host app
    Fn->>DB: applyStatus applying
    Fn->>RA: computeRoutes(...)
    RA-->>Fn: error
    Fn->>DB: applyStatus applyFailed, release activeRoundId (route version base kept)
    Fn->>TQ: enqueue route-apply retry
    DB-->>HA: Apply Failed banner with Retry
    alt automatic retry
        TQ->>Fn: retry(roundId)
    else host taps Retry
        HA->>Fn: retryRouteApply(roomId, roundId)
    end
    Fn->>DB: check route version equals base
    alt version unchanged
        Fn->>RA: computeRoutes(...)
        RA-->>Fn: polyline, etaSec
        Fn->>DB: Txn route base to base+1, applyStatus applied
    else version changed since approval
        Fn-->>HA: failed-precondition ROUTE_OBSOLETE
    end
```

## Requirement-focused system architecture

Application status machine with two retry triggers and a version guard.

```mermaid
flowchart LR
    subgraph Device["Host device"]
        HA["Apply Failed banner: Retry"]
    end
    subgraph GCP["Trusted backend"]
        Apply["Apply core"]
        TQ["Cloud Tasks: route-apply queue"]
        Retry["Cloud Functions: retryRouteApply"]
        Meta[("RTDB: rounds/id/applyStatus")]
        Route[("RTDB: route version")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    Apply -->|"computeRoutes"| Routes
    Apply -->|"applying, applied, applyFailed"| Meta
    Apply -->|"schedule retry"| TQ
    TQ -->|"retry"| Apply
    HA -->|"retryRouteApply"| Retry
    Retry -->|"re-run with same decision"| Apply
    Route -->|"version guard"| Apply
```

## State and data

- ROUND `applyStatus`, `applyAttempts`, `appliedRouteVersion`; SHARED_ROUTE unchanged until success ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Repeated failures | Remain `applyFailed`; previous route authoritative; host informed |
| New round applied meanwhile | Old retry obsolete; stops |
| Duplicate retry tasks | Version guard and status check make them no-ops |
| Host offline | Automatic retries continue |

## Interfaces and contracts

- `applyApprovedRoute`, `retryRouteApply` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)); errors `ROUTE_OBSOLETE`, `PROVIDER_UNAVAILABLE`, `NOT_HOST`.

## Acceptance and test traceability

- **AT-35** (direct): forced route-calculation failure keeps the previous version, shows Apply Failed; a retry applies exactly once without a new vote.
- Emulator with a stubbed Routes client: fail then succeed; obsolete after another applied round; no new round created.

## Open questions and feasibility gates

- Retry count/backoff **TBD**; S5 for task timing.
