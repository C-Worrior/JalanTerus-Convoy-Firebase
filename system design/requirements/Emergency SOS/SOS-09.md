# SOS-09 — Activation location stored; live sender position shown

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Render the active sender location icon red until authorized resolution, even after local popup dismissal. Use fresh live room location, or the immutable activation point when live data is unavailable/stale. Missing coordinates must be labelled unavailable. The present map is illustrative; real geographic rendering and navigation require provider integration. U-10 freshness remains TBD; the local threshold is not a production decision.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-09 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "An incident stores the sender's location at activation. While it is active, the map shows the sender's live position from room location sharing." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** helpers know where the emergency started and where the sender is now.
- **Actors:** member apps, RTDB.
- **Trigger:** incident Active.
- **Preconditions:** activation location captured ([SOS-01](SOS-01.md)).
- **Postconditions:** SOS marker at the sender's live position while the sender shares location; activation point retained.
- **Out of scope:** location history.

## Rules and authorization

- `activationLocation` written once by `createSOS`; immutable.
- Live position = `locations/{senderUid}` (latest only), available only while the sender is an Active participant sharing location.
- If live position is missing or stale, the map shows the activation point (and last-known age). Display of both pins is **Proposed**.
- No additional location data is collected for SOS.

## Happy-path sequence

Map combines the stored activation point with live updates.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant MA as Member app
    participant SL as Sender TripLocationService
    Fn->>DB: sos/id activationLocation (once)
    DB-->>MA: incident active with activationLocation
    loop while sender shares location
        SL->>DB: locations/senderUid
        DB-->>MA: live position
        MA->>MA: SOS marker at live position, activation pin kept
    end
    alt live position missing or stale
        MA->>MA: SOS marker at activation point with age label
    end
```

## Requirement-focused system architecture

Two location sources feed one SOS marker.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Inc[("RTDB: sos/id.activationLocation")]
        Live[("RTDB: locations/senderUid")]
    end
    subgraph Sender["Sender device"]
        SL["TripLocationService"]
    end
    subgraph Device["Member device"]
        VM["SOS map ViewModel"]
        Map["Navigation SDK map: SOS marker"]
    end
    SL -->|"live writes while active"| Live
    Inc -->|"fixed activation point"| VM
    Live -->|"live position"| VM
    VM -->|"marker and fallback pin"| Map
```

## State and data

- SOS_INCIDENT `activationLocation`; LATEST_LOCATION for sender ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Sender offline | Last-known live position with age, plus activation pin |
| Sender left room | Live record deleted (ADR-07); activation pin only ([SOS-10](SOS-10.md)) |
| Incident ended | SOS marker removed |

## Interfaces and contracts

- `sos` and `locations` listeners ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-39** (direct): the sender's live position is shown.
- Device: sender moves after SOS; marker follows; activation point unchanged.

## Open questions and feasibility gates

- Stale threshold [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
