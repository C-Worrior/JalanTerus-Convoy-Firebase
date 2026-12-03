# LOC-02 — Location update interval of about 3-5 seconds

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-02 |
| Category | Live locations |
| PRD source | §6.3; §11 location freshness; §11.1 sizing |
| Requirement text | "Target location updates approximately every 3-5 seconds under supported connected conditions." |
| Status | **Confirmed target**, not a guarantee. Device validation required; battery and capacity targets **Decision required** ([DR-09](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** positions fresh enough to notice separation.
- **Actors:** TripLocationService, Fused Location Provider, Android OS power management.
- **Trigger:** active trip (Active participation with sharing running).
- **Preconditions:** location permission (foreground service type location); connectivity.
- **Postconditions:** updates written about every 3-5 s (working assumption about 4 s, PRD §11.1) under supported conditions; measured intervals recorded.
- **Out of scope:** guarantees under poor signal, OEM restrictions, or Doze; numeric battery targets (TBD).

## Rules and authorization

- The interval is a client configuration (Proposed: request about 4 s with high accuracy priority); the backend does not enforce frequency.
- No Cloud Function per update (Stack §5); write path per [LOC-01](LOC-01.md).
- Sizing per [06 §10](../../06-reliability-performance-and-observability.md#10-sizing-working-assumptions-not-commitments): about 5 writes/s per full room, 250 writes/s at 50 rooms.
- Users on OEM phones are guided to exempt the app from battery optimization where needed (PRD §11).

## Happy-path sequence

Foreground service requests periodic updates and writes each one while connected.

```mermaid
sequenceDiagram
    participant App as Member app
    participant LS as TripLocationService
    participant FLP as Fused Location Provider
    participant OS as Android power manager
    participant DB as RTDB
    App->>LS: start foreground service (location type)
    LS->>FLP: request updates (about 4 s, high accuracy)
    loop every update while trip active
        FLP-->>LS: fix
        LS->>DB: set locations/uid (ts server time)
        LS->>LS: record interval since last write (no coordinates)
    end
    alt OEM battery manager restricts or kills service
        OS--xLS: service stopped or throttled
        App-->>App: show sharing paused, guide battery exemption
    end
```

## Requirement-focused system architecture

Interval control sits on the device; measurement feeds telemetry without coordinates.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        FLP["Fused Location Provider"]
        LS["TripLocationService: foreground"]
        OS["OEM power management"]
        Stats["Interval stats: no coordinates"]
    end
    subgraph GCP["Trusted backend"]
        Loc[("RTDB: locations/uid")]
        Logs["Telemetry sink (tool TBD)"]
    end
    FLP -->|"fix every about 4 s"| LS
    OS -.->|"may throttle or stop"| LS
    LS -->|"latest record write"| Loc
    LS -->|"interval gap"| Stats
    Stats -->|"aggregate interval metrics"| Logs
```

## State and data

- LATEST_LOCATION overwritten per update. Interval statistics are aggregate telemetry only (PRD §12), tool and retention [DR-08](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Poor GPS / tunnel | Fewer updates; stale indicator on others' maps |
| Offline | Writes paused, resume with fresh fix ([LOC-01](LOC-01.md)) |
| Service killed | Sharing paused message; restart when app reopens |
| Battery saver | Recorded in device tests; no guarantee claimed |

## Interfaces and contracts

- Fused Location Provider request parameters (device); direct RTDB write ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-05** (direct): approximate 3-5-second target measured under chosen test conditions.
- Device: interval distribution and battery drain over a multi-hour drive on stock Android and one Xiaomi/Oppo/Vivo phone; screen on/off.
- Load: emulator or staging write rate at working sizing (20 members, 4 s).

## Open questions and feasibility gates

- [DR-09](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) capacity/battery; [U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns) sharing lifecycle; I-04 device validation.
