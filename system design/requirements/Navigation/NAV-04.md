# NAV-04 — Individual navigation never replaces the convoy route

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-04 |
| Category | Navigation |
| PRD source | §6.1 Navigation; rule 3 in §5.1 |
| Requirement text | "Keep individual recovery, private routing, and voluntary navigation to an SOS sender separate from the canonical convoy route." |
| Status | **Confirmed.** This is a **constraint**, not a standalone journey; the design shows how it is enforced. |

## Purpose and scope

- **User need:** a private detour, recovery path, or SOS response never changes the group's route (PRD §4.2).
- **Actors:** any active member (including the host); Security Rules; Cloud Functions.
- **Trigger:** a member starts recovery ([NAV-03](NAV-03.md)), a private destination, or Navigate to Member ([SOS-03](../Emergency%20SOS/SOS-03.md)); or the Navigation SDK reroutes after a deviation.
- **Preconditions:** a canonical route exists.
- **Postconditions:** `rooms/{r}/route` unchanged; other members unaffected; the member can restore canonical guidance.
- **Out of scope:** automatic route changes from detours (excluded in PRD §4.2).

## Rules and authorization

- `rooms/{r}/route` is writable only by Cloud Functions; clients get `.write: false`.
- Cloud Functions write the route only from `setInitialRoute` or an approved round's application; no handler reads a member's personal navigation.
- The host's own reroutes are personal too; only the host's **location** is used as origin at apply time (NAV-05).
- The app keeps two separate states: canonical route (from RTDB) and personal guidance session (Navigation SDK).

## Happy-path sequence

A member navigates to an SOS sender; a modified client's attempt to publish its route is denied.

```mermaid
sequenceDiagram
    actor M as Member
    participant App as Member app
    participant NS as Navigation SDK
    participant DB as RTDB with Rules
    participant Fn as Cloud Functions
    M->>App: Navigate to Member (SOS)
    App->>NS: set destinations(sender live position)
    NS-->>App: personal guidance
    NS-->>App: reroute after deviation (local only)
    alt modified client tries to publish personal route
        App->>DB: write rooms/r/route
        DB-->>App: PERMISSION_DENIED
    end
    Note over Fn,DB: Fn writes route only after setInitialRoute or approved round
    M->>App: Return to convoy guidance
    DB-->>App: canonical route version n (unchanged)
    App->>NS: set destinations(canonical stops, destination)
```

## Requirement-focused system architecture

Two separate state holders on the device; one writer in the backend.

```mermaid
flowchart LR
    subgraph Device["Member device (untrusted)"]
        Personal["Personal guidance: recovery, private, SOS"]
        Canon["Canonical route view model"]
        NSDK["Navigation SDK"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Security Rules: route write false"]
        DB[("RTDB: rooms/r/route")]
        Fn["Cloud Functions: voting, rooms"]
    end
    Personal -->|"personal waypoints"| NSDK
    Canon -->|"canonical waypoints on return"| NSDK
    DB -->|"route listener"| Canon
    Personal -.->|"route write attempt denied"| Rules
    Fn -->|"only after setInitialRoute or approved round"| DB
```

## State and data

- SHARED_ROUTE is **canonical**; personal routes are **device-local** and never persisted or shared.
- SOS navigation target comes from SOS_INCIDENT and the sender's LATEST_LOCATION ([SOS-09](../Emergency%20SOS/SOS-09.md)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Client write to route | Denied by Rules; UI never offers it |
| Personal guidance active when canonical route changes | App informs member; personal session continues until member returns (Proposed) |
| App restart during personal navigation | Personal session not restored automatically; canonical route shown (Proposed) |

## Interfaces and contracts

- Rules obligation: `rooms/{r}/route` `.write: false` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Only writers: `setInitialRoute`, `applyApprovedRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).

## Acceptance and test traceability

- **AT-13** (direct): individual recovery route or SOS navigation does not overwrite the approved route.
- Rules test: direct client write to route denied (also part of AT-27).
- Code review checklist: no repository method writes `route`.
- Device: SOS navigation on one phone; other phones' route version unchanged.

## Open questions and feasibility gates

None identified from the source documents.
