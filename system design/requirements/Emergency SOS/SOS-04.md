# SOS-04 — Dismissing the alert keeps the incident visible

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-04 |
| Category | Emergency SOS |
| PRD source | §6.9; rule 11 in §5.1 |
| Requirement text | "Let members dismiss the alert screen while retaining the SOS marker and active room status." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** members can return to driving without losing awareness of the emergency.
- **Actors:** member app.
- **Trigger:** member dismisses the full-screen alert.
- **Preconditions:** incident Active.
- **Postconditions:** alert hidden on that device only; map marker and active SOS banner remain.
- **Out of scope:** resolving the incident.

## Rules and authorization

- Dismissal is device-local UI state (`dismissedIncidentIds`, Proposed), never written to RTDB.
- The SOS marker and banner render from `sos` status; they disappear only when status is no longer active.
- Reopening the incident from the banner shows current state and response actions.

## Happy-path sequence

Dismissal hides only the popup on one device.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant DB as RTDB
    participant OA as Other member app
    DB-->>MA: incident active
    MA-->>M: full-screen SOS alert
    M->>MA: Dismiss
    MA->>MA: add incidentId to local dismissed set
    MA-->>M: map marker and SOS banner remain
    Note over DB: no write, status active
    DB-->>OA: still active (unaffected)
    M->>MA: tap SOS banner
    MA-->>M: incident details with current responses
```

## Requirement-focused system architecture

Local dismissal state layered over canonical incident state.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Sos[("RTDB: sos/incidentId status")]
    end
    subgraph Device["Member device"]
        VM["SOS ViewModel"]
        Local["Local dismissed set"]
        Alert["Full-screen alert"]
        Marker["Map marker and banner"]
    end
    Sos -->|"active incidents"| VM
    Local -->|"hide alert if dismissed"| VM
    VM -->|"alert (not dismissed)"| Alert
    VM -->|"always while active"| Marker
    Alert -->|"dismiss"| Local
```

## State and data

- Canonical SOS_INCIDENT; dismissal device-local ([03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| App restart | Dismissed set may reset; alert shows again for active incidents (acceptable, Proposed) |
| Duplicate notification | Opens the same incident; one active state (PRD §13) |

## Interfaces and contracts

- `sos` listener only ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-24** (direct): dismissing SOS does not clear Active.
- UI test: dismiss -> marker and banner remain; other devices unaffected.

## Open questions and feasibility gates

None identified from the source documents.
