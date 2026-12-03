# SOS-08 — Multiple incidents; one notification attempt each

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Keep incidents independent, including local dismissals and resolution. Send one notification attempt per other active member for each newly accepted incident. Retried creates and details updates do not generate duplicates. Resolving one incident cannot clear another sender marker.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-08 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "Multiple incidents may be active at once, each tracked separately. Each member receives one notification attempt per incident; there are no automatic repeat alerts in version 1." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** two emergencies at once are both visible and handled independently.
- **Actors:** senders, Cloud Functions, FCM, members.
- **Trigger:** more than one `createSOS` while others are active.
- **Preconditions:** Active participation.
- **Postconditions:** each incident has its own record, responses, and status; each member gets one push attempt per incident.
- **Out of scope:** repeat or escalating alerts.

## Rules and authorization

- Incidents keyed by `incidentId`; no per-room limit (design for at least 3, PRD §11.1).
- Idempotent creation: create-if-absent transaction on the client incident ID; FCM sent only when the record is newly created, so retries do not resend.
- Responses and ending are per incident ([SOS-02](SOS-02.md), [SOS-05](SOS-05.md)).

## Happy-path sequence

Two senders create incidents; a retried create does not resend notifications.

```mermaid
sequenceDiagram
    participant S1 as Sender 1 app
    participant S2 as Sender 2 app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant MA as Member app
    S1->>Fn: createSOS(id1)
    Fn->>DB: Txn create sos/id1 if absent
    Fn->>FCM: one attempt per member (id1)
    S2->>Fn: createSOS(id2)
    Fn->>DB: Txn create sos/id2 if absent
    Fn->>FCM: one attempt per member (id2)
    S1->>Fn: createSOS(id1) retry
    Fn->>DB: Txn: already exists
    Fn-->>S1: id1 (no new notification)
    DB-->>MA: two active incidents, two markers
```

## Requirement-focused system architecture

Independent incident records with a create-once notification trigger.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        S1["Sender 1"]
        S2["Sender 2"]
        MA["Member: incident list and markers"]
    end
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Inc[("RTDB: sos/id1, sos/id2")]
        FCM["FCM"]
    end
    S1 -->|"createSOS id1"| Create
    S2 -->|"createSOS id2"| Create
    Create -->|"create if absent"| Inc
    Create -->|"notify only on create"| FCM
    Inc -->|"listener: all active"| MA
    FCM -->|"one attempt per incident"| MA
```

## State and data

- SOS_INCIDENT per `incidentId`; SOS_RESPONSE per incident and uid ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Create retried | No duplicate incident or push |
| FCM partial failure | Not retried automatically (one attempt rule); RTDB state shows on open |

## Interfaces and contracts

- `createSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-39** (direct): two simultaneous SOS incidents tracked separately.
- Emulator with FCM stub (labelled): send count equals recipients x incidents; retry adds zero.

## Open questions and feasibility gates

None identified from the source documents.
