# SOS-03 — Navigation to the sender only on request; responses do not resolve

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Navigate to SOS starts personal navigation to the fresh sender location, falling back to the activation location. Never modify the convoy route. If no location is available or navigation fails, show the error and retain the popup. Successful navigation hides only the local popup and keeps the SOS active. Provide a Directions button on the convoy map; when SOS is active it opens the incident popup for selecting a target.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-03 |
| Category | Emergency SOS |
| PRD source | §6.9; NAV-04 |
| Requirement text | "Start navigation to the sender only when a member selects it. A response or navigation action does not resolve the SOS." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** helpers can drive to the sender without hijacking the convoy route.
- **Actors:** responder, responder's Navigation SDK, Cloud Functions.
- **Trigger:** responder taps Navigate to Member.
- **Preconditions:** incident Active; sender position available (live or activation).
- **Postconditions:** responder's personal guidance targets the sender; `navigating` response recorded; incident and canonical route unchanged.
- **Out of scope:** automatic navigation for anyone.

## Rules and authorization

- Navigation starts only from an explicit tap; no auto-start on alert or notification.
- Target: sender's live `locations/{senderUid}` while available, else `activationLocation` ([SOS-09](SOS-09.md)).
- Personal navigation never writes `rooms/{r}/route` ([NAV-04](../Navigation/NAV-04.md)).
- `respondToSOS(navigating)` records the action; status untouched.

## Happy-path sequence

Responder chooses to navigate; incident remains active.

```mermaid
sequenceDiagram
    actor R as Responder
    participant RA as Responder app
    participant DB as RTDB
    participant NS as Navigation SDK
    participant Fn as Cloud Functions
    R->>RA: Navigate to Member
    DB-->>RA: locations/senderUid (or activationLocation)
    RA->>NS: set destination(sender position)
    NS-->>RA: personal guidance
    RA->>Fn: respondToSOS(incidentId, navigating)
    Fn->>DB: sosResponses/incidentId/uid navigatingAt
    Note over DB: sos status active, rooms/r/route unchanged
    loop sender moves
        DB-->>RA: new sender location
        RA->>NS: update destination (Proposed)
    end
```

## Requirement-focused system architecture

Personal guidance driven by sender location; shared state untouched.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Loc[("RTDB: locations/senderUid")]
        Sos[("RTDB: sos/incidentId (status unchanged)")]
        Resp["Cloud Functions: respondToSOS"]
        Route[("RTDB: route (not written)")]
    end
    subgraph Device["Responder device"]
        Btn["Navigate to Member"]
        NS["Navigation SDK: personal session"]
    end
    Loc -->|"sender position"| Btn
    Sos -->|"activation location fallback"| Btn
    Btn -->|"destination"| NS
    Btn -->|"navigating response"| Resp
    NS -.->|"no shared write"| Route
```

## State and data

- SOS_RESPONSE `navigatingAt`; personal route device-local.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Sender location stale | Use activation location; show its age |
| Incident resolved while navigating | App informs responder; navigation continues until stopped (Proposed) |
| Navigation SDK error | Error and retry; response still recorded |

## Interfaces and contracts

- `respondToSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)); Navigation SDK (device).

## Acceptance and test traceability

- **AT-23** (direct): members optionally navigate; responses do not end the SOS.
- **AT-13** (supporting): SOS navigation does not overwrite the convoy route.
- Device: responder navigates; others' route version unchanged.

## Open questions and feasibility gates

- S1 guidance behaviour.
