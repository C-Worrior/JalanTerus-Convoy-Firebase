# SOS-01 — Activate an SOS

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Tap SOS to open a popup over the current map. Show a five-second confirmation countdown. Cancel, back, or expiry sends nothing; confirmation at or after the deadline is rejected. Confirm before expiry sends exactly once, using an idempotent client incident ID. Show Sending until backend acceptance; failures retain the same ID for retry. After acceptance automatically open optional details: Flat Tire, Accident, Car / Motorcycle Problem, Need Help. Save details on the same active incident; Skip leaves it active. Details updates never trigger another notification attempt. The backend validates active membership and derives sender identity from authentication. Only the active sender may update details; serialize detail updates with resolution.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-01 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 1 |
| Requirement text | "Allow a room member to activate an SOS containing sender identity, emergency type, location, and active status." |
| Status | **Confirmed.** Emergency type list **Decision required** ([U-08](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** quickly tell the convoy you need help and where you are.
- **Actors:** sender (any active member), Cloud Functions, RTDB, FCM.
- **Trigger:** member taps SOS, picks a type, confirms.
- **Preconditions:** Active participation; a location fix (if unavailable, incident still created with last known or no location, Proposed).
- **Postconditions:** incident Active with sender, type, activation location; notification attempts sent ([SOS-07](SOS-07.md)).
- **Out of scope:** emergency-service dispatch (PRD §4.2).

## Rules and authorization

- `createSOS` requires `requireActiveMember`; sender identity = `auth.uid` and participant display name.
- Activation location stored once (SOS-09); live position comes from `locations` while active.
- Client incident ID makes retries idempotent (Proposed).
- Multiple concurrent incidents allowed ([SOS-08](SOS-08.md)).
- SOS controls are clearly labelled and large (UX-01, UX-04).

## Happy-path sequence

Member activates SOS; incident persisted and broadcast.

```mermaid
sequenceDiagram
    actor S as Sender
    participant SA as Sender app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant OA as Other member app
    S->>SA: SOS, choose type, confirm
    SA->>SA: current fix (or last known)
    SA->>Fn: createSOS(roomId, type, location, clientIncidentId)
    Fn->>Fn: requireActiveMember
    Fn->>DB: sos/incidentId {senderUid, senderName, type, activationLocation, status active, createdAt}
    Fn->>FCM: one high-priority message per other member token
    Fn-->>SA: incidentId
    DB-->>OA: sos listener: new active incident
    alt not an active member
        Fn-->>SA: permission-denied NOT_ACTIVE_MEMBER
    end
```

## Requirement-focused system architecture

Incident is canonical in RTDB; push is an additional attempt.

```mermaid
flowchart LR
    subgraph Device["Sender device"]
        Btn["SOS button and type picker"]
        FLP["Fused Location Provider"]
    end
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Sos[("RTDB: rooms/r/sos/incidentId")]
        Tokens[("RTDB: users/uid/pushTokens")]
        FCM["FCM"]
    end
    subgraph Others["Other member devices"]
        OA["SOS alert"]
    end
    FLP -->|"activation location"| Btn
    Btn -->|"createSOS"| Create
    Create -->|"incident active"| Sos
    Tokens -->|"member tokens"| Create
    Create -->|"notification attempts"| FCM
    Sos -->|"listener"| OA
    FCM -->|"push"| OA
```

## State and data

- SOS_INCIDENT: [*] -> Active ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); deleted at room end.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Retry after timeout | Same incident returned via client incident ID |
| No location fix | Incident created with last known location and a "location unavailable" flag (Proposed) |
| Offline sender | Callable fails; app shows "not sent, retrying" and retries when online (Proposed); never shows as sent |
| FCM failure | Incident still active in RTDB |

## Interfaces and contracts

- `createSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-23** (direct): a member sends SOS with identity/type/location; others see it.
- Emulator: incident fields; Left member denied; retry idempotent.

## Open questions and feasibility gates

- [U-08](../../09-decisions-and-open-questions.md#newly-identified-unknowns) emergency types.
