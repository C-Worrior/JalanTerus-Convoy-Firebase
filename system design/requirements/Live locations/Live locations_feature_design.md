# Live locations — feature design (LOC-01 to LOC-03)

Feature-level view of the whole Live locations capability: one end-to-end sequence and one architecture diagram covering every Live locations requirement. Detailed per-requirement designs are in this folder: [LOC-01](LOC-01.md) · [LOC-02](LOC-02.md) · [LOC-03](LOC-03.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Live locations |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.3; §9 retention; §11 location freshness; §11.1 sizing |
| Stack source | [Stack.md](../../../Stack.md) §5 (no function per update), §6 (Rules matrix), §8 (location) |
| Overall status | Confirmed core capability; interval target needs device validation |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| LOC-01 | Share member coordinates and heading with other members of the same room. | Confirmed; latest-only retention is an Adopted default |
| LOC-02 | Target location updates approximately every 3-5 seconds under supported connected conditions. | Confirmed target, not a guarantee; battery/capacity targets Decision required (DR-09) |
| LOC-03 | Display member positions on the shared map so the group can identify separation or delay. | Confirmed; map without guidance depends on S1 |

## Purpose and scope

- **User need:** see where everyone in the convoy is, fresh enough to notice someone falling behind or disconnecting.
- **Actors:** each active member's TripLocationService (writer of own position); Security Rules (gate); other members' apps (readers); Android power management (may throttle).
- **Triggers:** a new fix while sharing runs (LOC-01, LOC-02); any change to locations, presence, or participants (LOC-03).
- **Preconditions:** signed in, Active participation in the room, location permission with a location-type foreground service, connectivity.
- **Postconditions:** `rooms/{r}/locations/{uid}` holds each member's latest fix; every active member's map shows markers with heading, name, and a last-updated label when stale.
- **Out of scope:** location history; sharing outside the room; a Cloud Function per update; guaranteed intervals under poor signal or OEM restrictions; automatic separation alerts.

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Direct client write, owner only, while Active. Rules check `auth.uid == $uid`, participation `active`, numeric `lat`, `lng`, `heading`, `accuracy` in range, `ts == now` (server timestamp, ADR-03), `mock == false`, no extra fields. | LOC-01 | Security Rules |
| R2 | `set` on one record (latest only), never `push`; no history (PRD §9). | LOC-01 | App + data design |
| R3 | Write only while RTDB reports connected; write a fresh fix immediately after reconnect, so an old queued fix is never stamped with a new server time (**Proposed**). | LOC-01, LOC-02 | TripLocationService |
| R4 | Request updates about every 4 s with high accuracy (**Proposed**; PRD working assumption about 4 s); the backend does not enforce frequency. | LOC-02 | TripLocationService |
| R5 | No Cloud Function per location update (Stack §5). | LOC-01, LOC-02 | Architecture |
| R6 | Reads of `locations`, `presence`, `participants` limited to active members of that room; Left members lose access (ROOM-12). | LOC-01, LOC-03 | Security Rules |
| R7 | Freshness = server now − `ts`, using the RTDB server-time offset; stale threshold TBD (U-10). Stale state shown in text, never colour alone. | LOC-03 | Android app |
| R8 | Markers and route line drawn on the Navigation SDK map; no standalone Maps SDK (confirm in S1). | LOC-03 | Android app |
| R9 | Leaving deletes the leaver's location and presence records (**Proposed**, ADR-07). | LOC-01, LOC-03 | Cloud Functions `leaveRoom` |

## Happy-path sequence

One member's position travels from the device to every other member's map: periodic sharing, Rules validation, fan-out, rendering with stale handling, and the power-management failure path.

```mermaid
sequenceDiagram
    participant OS as Android power manager
    participant FLP as Fused Location Provider
    participant LS as TripLocationService
    participant DB as RTDB with Rules
    participant OA as Other member app
    participant NM as Navigation SDK map
    Note over LS,FLP: LOC-02 periodic updates while the trip is active
    LS->>FLP: request updates (about 4 s, high accuracy)
    loop every fix while Active and connected
        FLP-->>LS: fix (lat, lng, heading, accuracy, mock flag)
        LS->>LS: skip if mock or RTDB disconnected
        Note over LS,DB: LOC-01 owner-only latest-location write
        LS->>DB: set rooms/r/locations/uid (lat, lng, heading, accuracy, ts server, mock false)
        alt owner, active, fields valid, ts equals now
            DB-->>LS: write ok
            DB-->>OA: locations listener: updated record
        else not active, wrong uid, or invalid fields
            DB-->>LS: PERMISSION_DENIED, stop sharing
        end
        LS->>LS: record interval since last write (no coordinates)
    end
    Note over OA,NM: LOC-03 render positions for the group
    DB-->>OA: participants (names), presence
    OA->>OA: age = server now minus ts
    alt fresh and connected
        OA->>NM: marker with heading and name
    else stale or disconnected
        OA->>NM: last-known marker with "last updated" text
    end
    OA->>NM: canonical route polyline (NAV-02)
    opt OEM battery manager stops the service
        OS--xLS: service stopped or throttled
        LS-->>OA: updates stop, marker ages grow
    end
    opt device reconnects
        LS->>DB: fresh fix immediately
    end
```

## Requirement-focused system architecture

Whole Live locations slice: a high-frequency path that bypasses Cloud Functions, guarded by Security Rules, merged with presence and names for the map.

```mermaid
flowchart LR
    subgraph Sharer["Sharing member device"]
        OS["OEM power management"]
        FLP["Fused Location Provider"]
        LS["TripLocationService: foreground"]
        Conn["Connection monitor: .info/connected"]
        Stats["Interval stats: no coordinates"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Rules["Security Rules: owner, active, fields, ts, mock"]
        Loc[("RTDB: rooms/r/locations")]
        Pres[("RTDB: rooms/r/presence")]
        Part[("RTDB: rooms/r/participants")]
        Leave["Cloud Functions: leaveRoom"]
        Logs["Telemetry sink (tool TBD)"]
    end
    subgraph Viewer["Other member devices"]
        Repo["LocationRepository"]
        VM["Convoy map ViewModel: freshness"]
        NM["Navigation SDK map: markers"]
    end
    OS -.->|"may throttle or stop"| LS
    FLP -->|"fix about every 4 s"| LS
    Conn -->|"online state"| LS
    LS -->|"set latest record"| Rules
    LS -->|"presence, onDisconnect"| Rules
    Rules -->|"valid writes"| Loc
    Rules -->|"valid writes"| Pres
    LS -->|"interval gaps"| Stats
    Stats -->|"aggregate metrics"| Logs
    Leave -->|"delete leaver location, presence"| Loc
    Loc -->|"lat, lng, heading, ts"| Repo
    Pres -->|"connected state"| Repo
    Part -->|"names, active"| Repo
    Repo -->|"merged member states"| VM
    VM -->|"markers, stale labels"| NM
```

## State and data

| Data | Where | Kind | Owner / writer | Retention | Requirement |
| --- | --- | --- | --- | --- | --- |
| LATEST_LOCATION: `lat`, `lng`, `heading`, `accuracy`, `ts` (server), `mock` (false) | `rooms/{r}/locations/{uid}` | Ephemeral, latest only | Owning member | Overwritten each update; deleted on leave (Proposed) and at room end | LOC-01, LOC-02 |
| PRESENCE: `state`, `lastChanged` (server) | `rooms/{r}/presence/{uid}` | Ephemeral | Owning member (`onDisconnect`) | Deleted on leave and room end | LOC-03 |
| PARTICIPATION: `status`, `displayName` | `rooms/{r}/participants/{uid}` | Canonical | Cloud Functions | Room end | LOC-03 |
| Interval statistics | Telemetry (tool TBD) | Aggregate, no coordinates | App | DR-08 | LOC-02 |
| Marker rendering, stale computation | Device | Derived, device-local | App | Session | LOC-03 |

Entity detail: [03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership). Sizing (working assumption): about 5 writes/s per full room of 20, 250 writes/s at 50 rooms, about 95 listener deliveries/s per room ([06 §10](../../06-reliability-performance-and-observability.md#10-sizing-working-assumptions-not-commitments)).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Location permission denied | LOC-01 | No sharing; app explains; others see last-known or nothing | Last stored record |
| Offline sharer | LOC-01, LOC-02 | Writes paused; fresh fix on reconnect | Last stored record, ageing |
| Poor GPS / tunnel | LOC-02 | Fewer updates; stale label on others' maps | Last stored record |
| OEM kills or throttles service | LOC-02 | "Sharing paused" message; guide battery exemption; restart on reopen | Last stored record |
| Mock location detected | LOC-01 | Fix not written; user informed | Unchanged |
| Member left room | LOC-01, LOC-03 | Rules deny writes and reads; record deleted (Proposed); marker removed | No record |
| Member disconnected | LOC-03 | Last-known marker with time label | Last stored record + presence disconnected |
| Viewer's own device offline | LOC-03 | "Reconnecting" banner; ages keep growing | RTDB state on reconnect |
| SDK cannot draw markers without guidance | LOC-03 | Recorded in S1; alternative presentation TBD | — |

## Interfaces and contracts

| Interface | Caller | Purpose | Notes | Requirement |
| --- | --- | --- | --- | --- |
| Fused Location Provider updates | TripLocationService | Fixes about every 4 s | Device parameters | LOC-02 |
| Direct write `rooms/{r}/locations/{uid}` | Owning member | Share position | Rules obligations R1; no callable | LOC-01 |
| Direct write `rooms/{r}/presence/{uid}` + `onDisconnect` | Owning member | Connectivity | Verify `onDisconnect` with Rules in emulator | LOC-03 |
| Listeners on `locations`, `presence`, `participants` | Member apps | Render markers | Active members only | LOC-03 |
| `leaveRoom` | Member | Leave; deletes own location/presence (Proposed) | See ROOM-12 | LOC-01 |

Full contracts: [04 §12 client access](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations), [04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| LOC-01 | AT-05; supporting AT-27 | Rules tests: wrong uid, Left member, client `ts`, `mock: true`, extra field denied, valid write allowed; device: two moving phones see markers and headings |
| LOC-02 | AT-05 | Device: interval distribution and battery drain over a multi-hour drive on stock Android and one Xiaomi/Oppo/Vivo; load test at 20 members, 4 s |
| LOC-03 | AT-05 | Unit: age/stale computation with server offset; device: one phone offline shows last-updated text; accessibility check |

## Open questions and feasibility gates

- [U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns) when sharing runs and whether members can pause it.
- [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns) stale threshold.
- [DR-09](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) measured capacity and battery targets; [DR-08](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) analytics retention.
- [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) server timestamps; [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) delete location on leave.
- S1: markers on the Navigation SDK map without guidance; I-04 device validation ([08](../../08-integrations-and-feasibility-gates.md)).
