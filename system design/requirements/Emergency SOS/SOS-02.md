# SOS-02 — Priority alert with Seen, I Will Help, Navigate to Member

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Show a simple priority popup to every other active convoy member when the incident becomes active. The popup offers Navigate to SOS and Dismiss. Show sender and current optional category; category changes update the same incident. The sender sees their own controls. No separate SOS screen is required. Existing Seen and I Will Help backend responses may remain, but are not required popup actions.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-02 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 3 |
| Requirement text | "Give the alert priority over ordinary in-app popups. Support Seen, I Will Help, and Navigate to Member. Show member responses to the group." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** members respond quickly and see who is helping.
- **Actors:** members (responders), Cloud Functions, RTDB.
- **Trigger:** an active incident appears.
- **Preconditions:** Active participation.
- **Postconditions:** alert shown above other popups; responses recorded per member and visible to all.
- **Out of scope:** resolving the incident ([SOS-05](SOS-05.md)).

## Rules and authorization

- Alert priority: the app's popup manager places SOS above vote cards, AI prompts, and music notices (Proposed UI rule).
- `respondToSOS(response)` with `response` in `seen`, `helping`, `navigating`; requires active member; writes `sosResponses/{incidentId}/{uid}` keyed by uid ([ADR-09](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Responses never change incident status (SOS-03).
- Navigate to Member also starts personal navigation ([SOS-03](SOS-03.md)).

## Happy-path sequence

Alert pre-empts other popups; a response is recorded and shown to the group.

```mermaid
sequenceDiagram
    participant DB as RTDB
    participant RA as Responder app
    participant Fn as Cloud Functions
    participant OA as Other member app
    DB-->>RA: new active incident
    RA->>RA: show SOS alert above vote card and other popups
    RA->>Fn: respondToSOS(incidentId, helping)
    Fn->>Fn: requireActiveMember
    Fn->>DB: sosResponses/incidentId/uid helpingAt
    DB-->>OA: responses: responder is helping
    Note over DB: incident status stays active
    RA->>Fn: respondToSOS(incidentId, helping) retry
    Fn->>DB: same record (idempotent)
```

## Requirement-focused system architecture

Responses are separate records beside the incident.

```mermaid
flowchart LR
    subgraph Device["Responder device"]
        Pop["Popup manager: SOS first"]
        Actions["Seen, I Will Help, Navigate to Member"]
    end
    subgraph GCP["Trusted backend"]
        Resp["Cloud Functions: respondToSOS"]
        Sos[("RTDB: sos/incidentId")]
        Rs[("RTDB: sosResponses/incidentId/uid")]
    end
    subgraph Others["Other member devices"]
        List["Responses list"]
    end
    Sos -->|"active incident"| Pop
    Pop -->|"show actions"| Actions
    Actions -->|"respondToSOS"| Resp
    Resp -->|"per-member response"| Rs
    Rs -->|"listener"| List
```

## State and data

- SOS_RESPONSE `{seenAt?, helpingAt?, navigatingAt?}` per uid ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Response retried | Idempotent per uid |
| Response to ended incident | Allowed or rejected? Proposed: `SOS_NOT_ACTIVE` |
| Offline responder | Command retried on reconnect |

## Interfaces and contracts

- `respondToSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-23** (direct): others acknowledge or offer help; responses remain visible and do not end it.
- UI test: SOS alert appears above an open vote card.
- Emulator: response does not change status.

## Open questions and feasibility gates

None identified from the source documents.
