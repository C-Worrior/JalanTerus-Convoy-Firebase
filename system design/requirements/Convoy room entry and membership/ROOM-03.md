# ROOM-03 — Host approval and Accept All

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-03 |
| Category | Convoy room entry and membership |
| PRD source | §6.2 |
| Requirement text | "Support host approval of individual requests and Accept All for pending requests." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** the host controls who joins when approval is required (PRD §7.2 step 4).
- **Actors:** host, entrant(s), Cloud Functions.
- **Trigger:** host taps Approve on one request or Accept All.
- **Preconditions:** request recorded as pending after passing proximity ([ROOM-02](ROOM-02.md)) under an approval-requiring setting ([ROOM-04](ROOM-04.md)).
- **Postconditions:** approved entrants become Verified with Active participation and appear on the shared map.
- **Out of scope:** explicit decline and request expiry (not specified, [U-20](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

## Rules and authorization

- Only the convoy host may approve (`requireHost`); PRD §5.2.
- Approval does not repeat the proximity check; proximity was validated at request time (**Assumption**, [U-26](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Accept All approves requests that are pending when the command reads them; requests arriving afterwards stay pending.
- Approve controls are large single-tap buttons with no typing ([UX-04](../Non-voice%20interaction/UX-04.md)).

## Happy-path sequence

Host approves one request, then uses Accept All; a non-host attempt is rejected.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant EA as Entrant app
    DB-->>HA: joinRequests listener: pending requests
    H->>HA: Approve (entrant 1)
    HA->>Fn: approveJoin(roomId, uid1)
    Fn->>Fn: requireHost
    Fn->>DB: multi-path: verifiedMembers/uid1, participants/uid1 active, userRooms, joinRequests/uid1 approved
    DB-->>EA: own joinRequests and participants: approved, active
    EA-->>EA: open convoy map
    H->>HA: Accept All
    HA->>Fn: acceptAll(roomId)
    Fn->>DB: read pending, multi-path verify each, skip already approved
    alt caller is not host
        EA->>Fn: approveJoin(roomId, uidX)
        Fn-->>EA: permission-denied NOT_HOST
    end
```

## Requirement-focused system architecture

Host-only approval path writing membership atomically.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        HA["Host app: pending list"]
        EA["Entrant app: waiting screen"]
    end
    subgraph GCP["Trusted backend"]
        Fn["Cloud Functions: approveJoin, acceptAll"]
        Guard["requireHost"]
        JR[("RTDB: joinRequests")]
        Mem[("RTDB: verifiedMembers, participants, userRooms")]
    end
    JR -->|"pending requests (host read)"| HA
    HA -->|"approveJoin or acceptAll"| Fn
    Fn -->|"role check"| Guard
    Fn -->|"status approved"| JR
    Fn -->|"atomic verification"| Mem
    JR -->|"own request status"| EA
    Mem -->|"own participation active"| EA
```

## State and data

- JOIN_REQUEST: pending -> approved. VERIFIED_MEMBER created; PARTICIPATION active; USER_ROOM written ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)).
- Join requests readable by host and by the requester for their own entry; kept until room end (Proposed).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Approve retried | Idempotent; already approved is a no-op |
| Approve and Accept All concurrently | Both idempotent; each entrant verified once |
| Host offline | Requests stay pending until host returns (ROOM-09) |
| Room ended meanwhile | `ROOM_ENDED`; requests deleted with room |
| Non-host caller | `NOT_HOST` |

## Interfaces and contracts

- `approveJoin(roomId, uid)`, `acceptAll(roomId)` ([04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)).
- Rules: `joinRequests` read by host and own entry; write backend only ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-03** (direct): Approval Required holds entry pending; individual acceptance and Accept All admit the intended requests.
- *AT-27* (supporting): impersonating the host fails.
- Emulator: Accept All with three pending; one request arriving mid-command remains pending; non-host denied.
- Rules: non-host cannot read others' join requests.

## Open questions and feasibility gates

- Decline/expiry [U-20](../../09-decisions-and-open-questions.md#newly-identified-unknowns); proximity at approval time [U-26](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
