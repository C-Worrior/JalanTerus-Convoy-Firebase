# SOS-05 — Only the sender, or the host with confirmation, can end an SOS

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

The sender uses Problem settled in a popup to resolve the incident. The backend enforces sender authority. Preserve the existing emergency host fallback with an extra explicit confirmation; other members cannot resolve. Perform an atomic active-to-final transition. Keep the existing rejoin-first interpretation of U-05 pending team resolution.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-05 |
| Category | Emergency SOS |
| PRD source | §6.9; rule 11 in §5.1; §5.2 |
| Requirement text | "Let the sender choose Problem Resolved or Cancel SOS. Let the host end it if the sender cannot use their phone, with extra confirmation. Reject resolution attempts by other members." |
| Status | **Confirmed.** Sender-after-leaving case: [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

## Purpose and scope

- **User need:** an emergency ends only when the right person says so.
- **Actors:** sender, host, other members, Cloud Functions.
- **Trigger:** Problem Resolved, Cancel SOS, or host End SOS (with confirmation).
- **Preconditions:** incident Active.
- **Postconditions:** status `resolved` or `cancelled` with `endedBy`, `endedByRole`; distributed to the room ([SOS-06](SOS-06.md)).
- **Out of scope:** automatic ending.

## Rules and authorization

- `endSOS`: sender (`senderUid == auth.uid`) may set `resolved` or `cancelled`.
- Host (`meta.hostUid == auth.uid`) may end another member's incident only with `hostConfirmed: true`; the UI collects a second explicit confirmation tap before sending it.
- Anyone else -> `NOT_SOS_AUTHORITY`. Host without flag -> `CONFIRMATION_REQUIRED`.
- Transaction active -> final; a second end returns `SOS_NOT_ACTIVE` with the final status.
- Host who is also the sender ends their own incident as sender.

## Happy-path sequence

Sender resolves; another member is rejected; host path needs confirmation.

```mermaid
sequenceDiagram
    actor S as Sender
    participant SA as Sender app
    participant OA as Other member app
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    OA->>Fn: endSOS(incidentId, resolved)
    Fn-->>OA: permission-denied NOT_SOS_AUTHORITY
    alt sender ends
        S->>SA: Problem Resolved
        SA->>Fn: endSOS(incidentId, resolved)
        Fn->>DB: Txn active to resolved, endedBy sender
    else host ends for sender
        HA->>Fn: endSOS(incidentId, resolved) without flag
        Fn-->>HA: failed-precondition CONFIRMATION_REQUIRED
        HA->>HA: second confirmation tap
        HA->>Fn: endSOS(incidentId, resolved, hostConfirmed true)
        Fn->>DB: Txn active to resolved, endedBy host
    end
    DB-->>OA: final status
```

## Requirement-focused system architecture

Authority check in the backend; confirmation collected on the host's device and verified as a flag.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        SA["Sender: Resolved, Cancel"]
        HA["Host: End SOS with confirmation"]
        OA["Other member"]
    end
    subgraph GCP["Trusted backend"]
        EndCmd["Cloud Functions: endSOS"]
        Auth{"sender, or host with flag?"}
        Sos[("RTDB: sos/incidentId")]
    end
    SA -->|"endSOS"| EndCmd
    HA -->|"endSOS hostConfirmed"| EndCmd
    OA -.->|"endSOS rejected"| EndCmd
    EndCmd -->|"check"| Auth
    Auth -->|"allowed: final status txn"| Sos
```

## State and data

- SOS_INCIDENT: Active -> Resolved | Cancelled; `endedAt`, `endedBy`, `endedByRole` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Concurrent end by sender and host | One transaction wins; other gets `SOS_NOT_ACTIVE` with final status |
| Sender has Left | [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns): Proposed rejoin first; host can end |
| Host offline, sender incapacitated | Incident stays active (no auto-end, [SOS-06](SOS-06.md)) |

## Interfaces and contracts

- `endSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-24** (direct): sender resolves/cancels; host resolution requires confirmation; another member's attempt fails.
- *AT-27* (supporting): resolving someone else's SOS is rejected.
- Emulator: each role x flag combination.

## Open questions and feasibility gates

- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
