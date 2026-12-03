# LOC-01 — Share member coordinates and heading

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-01 |
| Category | Live locations |
| PRD source | §6.3 |
| Requirement text | "Share member coordinates and heading with other members of the same room." |
| Status | **Confirmed.** Latest-location-only retention is an **Adopted default** (PRD §9). |

## Purpose and scope

- **User need:** members see where everyone is to spot separation or delay.
- **Actors:** each active member's TripLocationService; Security Rules; other members' apps.
- **Trigger:** a new fix while the member has Active participation and location sharing is running.
- **Preconditions:** signed in, Active participant, location permission, foreground service running ([U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- **Postconditions:** `rooms/{r}/locations/{uid}` holds the latest fix; other active members receive it.
- **Out of scope:** location history; sharing outside the room; Cloud Function per update.

## Rules and authorization

- Direct client write, owner only, while Active (Stack §5-6). No callable is involved.
- Rules validate: `auth.uid == $uid`; `participants/$uid/status == 'active'`; `lat`, `lng`, `heading`, `accuracy` numeric in range; `ts == now` (server timestamp, [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); `mock == false`; no extra fields.
- Write uses `set` on the single record (latest only), never `push`.
- The service writes only while RTDB reports connected, and writes a fresh fix immediately after reconnect (**Proposed**), so a queued old fix is not stamped with a new server time.
- Reads: active members of that room only.

## Happy-path sequence

A member's fix is validated by Rules and fanned out to other members.

```mermaid
sequenceDiagram
    participant FLP as Fused Location Provider
    participant LS as TripLocationService
    participant DB as RTDB with Rules
    participant OA as Other member app
    FLP-->>LS: fix (lat, lng, heading, accuracy, mock flag)
    LS->>LS: skip if mock or RTDB disconnected
    LS->>DB: set rooms/r/locations/uid {lat, lng, heading, accuracy, ts server, mock false}
    alt owner, active, fields valid, ts equals now
        DB-->>LS: write ok
        DB-->>OA: locations listener: updated record
        OA->>OA: move marker, rotate by heading
    else not active or wrong uid or invalid fields
        DB-->>LS: PERMISSION_DENIED
        LS->>LS: stop sharing, surface state to app
    end
```

## Requirement-focused system architecture

High-frequency path that bypasses Cloud Functions and is guarded by Rules.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        FLP["Fused Location Provider"]
        LS["TripLocationService"]
        Conn["Connection monitor: .info/connected"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Security Rules: owner, active, fields, ts, mock"]
        Loc[("RTDB: rooms/r/locations/uid")]
    end
    subgraph Others["Other member devices"]
        OA["Convoy map"]
    end
    FLP -->|"fix"| LS
    Conn -->|"online state"| LS
    LS -->|"set latest record"| Rules
    Rules -->|"valid write"| Loc
    Loc -->|"listener updates"| OA
```

## State and data

- LATEST_LOCATION ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)): ephemeral, latest only, overwritten each update; deleted on leave (Proposed, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)) and at room end.
- Owner: the member. Not used for history or analytics.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Location permission denied | No sharing; app explains; others see last-known or nothing |
| Offline | Writes paused; fresh fix written on reconnect; others see stale indicator ([LOC-03](LOC-03.md)) |
| Member left room | Rules deny; service stops |
| Mock location detected | Fix not written; user informed |
| OEM kills the service | Updates stop; guidance to exempt app ([LOC-02](LOC-02.md)) |

## Interfaces and contracts

- Direct RTDB write and Rules obligations ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)). No command.

## Acceptance and test traceability

- **AT-05** (direct): moving devices show member positions and headings.
- *AT-27* (supporting): editing another member's location is rejected.
- Rules tests: wrong uid, Left member, client `ts`, `mock: true`, extra field — all denied; valid write allowed.
- Device: two moving phones see each other's markers and headings.

## Open questions and feasibility gates

- When sharing runs and pause control [U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions), [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
