# Live locations — combined design

| Field | Value |
| --- | --- |
| Domain | Live locations (§6.3 of JalanTerus-PRD.md) |
| Requirements | LOC-01 to LOC-03 (3) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/LOC-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [LOC-01 — Share member coordinates and heading](#loc-01--share-member-coordinates-and-heading)
- [LOC-02 — Location update interval of about 3-5 seconds](#loc-02--location-update-interval-of-about-3-5-seconds)
- [LOC-03 — Member positions on the shared map](#loc-03--member-positions-on-the-shared-map)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## LOC-01 — Share member coordinates and heading


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-01 |
| Category | Live locations |
| PRD source | §6.3 |
| Requirement text | "Share member coordinates and heading with other members of the same room." |
| Status | **Confirmed.** Latest-location-only retention is an **Adopted default** (PRD §9). |

### Purpose and scope

- **User need:** members see where everyone is to spot separation or delay.
- **Actors:** each active member's TripLocationService; Security Rules; other members' apps.
- **Trigger:** a new fix while the member has Active participation and location sharing is running.
- **Preconditions:** signed in, Active participant, location permission, foreground service running ([U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- **Postconditions:** `rooms/{r}/locations/{uid}` holds the latest fix; other active members receive it.
- **Out of scope:** location history; sharing outside the room; Cloud Function per update.

### Rules and authorization

- Direct client write, owner only, while Active (Stack §5-6). No callable is involved.
- Rules validate: `auth.uid == $uid`; `participants/$uid/status == 'active'`; `lat`, `lng`, `heading`, `accuracy` numeric in range; `ts == now` (server timestamp, [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); `mock == false`; no extra fields.
- Write uses `set` on the single record (latest only), never `push`.
- The service writes only while RTDB reports connected, and writes a fresh fix immediately after reconnect (**Proposed**), so a queued old fix is not stamped with a new server time.
- Reads: active members of that room only.

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- LATEST_LOCATION ([03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership)): ephemeral, latest only, overwritten each update; deleted on leave (Proposed, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)) and at room end.
- Owner: the member. Not used for history or analytics.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Location permission denied | No sharing; app explains; others see last-known or nothing |
| Offline | Writes paused; fresh fix written on reconnect; others see stale indicator ([LOC-03](#loc-03--member-positions-on-the-shared-map)) |
| Member left room | Rules deny; service stops |
| Mock location detected | Fix not written; user informed |
| OEM kills the service | Updates stop; guidance to exempt app ([LOC-02](#loc-02--location-update-interval-of-about-3-5-seconds)) |

### Interfaces and contracts

- Direct RTDB write and Rules obligations ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)). No command.

### Acceptance and test traceability

- **AT-05** (direct): moving devices show member positions and headings.
- *AT-27* (supporting): editing another member's location is rejected.
- Rules tests: wrong uid, Left member, client `ts`, `mock: true`, extra field — all denied; valid write allowed.
- Device: two moving phones see each other's markers and headings.

### Open questions and feasibility gates

- When sharing runs and pause control [U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions), [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).

---

## LOC-02 — Location update interval of about 3-5 seconds


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-02 |
| Category | Live locations |
| PRD source | §6.3; §11 location freshness; §11.1 sizing |
| Requirement text | "Target location updates approximately every 3-5 seconds under supported connected conditions." |
| Status | **Confirmed target**, not a guarantee. Device validation required; battery and capacity targets **Decision required** ([DR-09](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

### Purpose and scope

- **User need:** positions fresh enough to notice separation.
- **Actors:** TripLocationService, Fused Location Provider, Android OS power management.
- **Trigger:** active trip (Active participation with sharing running).
- **Preconditions:** location permission (foreground service type location); connectivity.
- **Postconditions:** updates written about every 3-5 s (working assumption about 4 s, PRD §11.1) under supported conditions; measured intervals recorded.
- **Out of scope:** guarantees under poor signal, OEM restrictions, or Doze; numeric battery targets (TBD).

### Rules and authorization

- The interval is a client configuration (Proposed: request about 4 s with high accuracy priority); the backend does not enforce frequency.
- No Cloud Function per update (Stack §5); write path per [LOC-01](#loc-01--share-member-coordinates-and-heading).
- Sizing per [06 §10](../../06-reliability-performance-and-observability.md#10-sizing-working-assumptions-not-commitments): about 5 writes/s per full room, 250 writes/s at 50 rooms.
- Users on OEM phones are guided to exempt the app from battery optimization where needed (PRD §11).

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- LATEST_LOCATION overwritten per update. Interval statistics are aggregate telemetry only (PRD §12), tool and retention [DR-08](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Poor GPS / tunnel | Fewer updates; stale indicator on others' maps |
| Offline | Writes paused, resume with fresh fix ([LOC-01](#loc-01--share-member-coordinates-and-heading)) |
| Service killed | Sharing paused message; restart when app reopens |
| Battery saver | Recorded in device tests; no guarantee claimed |

### Interfaces and contracts

- Fused Location Provider request parameters (device); direct RTDB write ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-05** (direct): approximate 3-5-second target measured under chosen test conditions.
- Device: interval distribution and battery drain over a multi-hour drive on stock Android and one Xiaomi/Oppo/Vivo phone; screen on/off.
- Load: emulator or staging write rate at working sizing (20 members, 4 s).

### Open questions and feasibility gates

- [DR-09](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) capacity/battery; [U-16](../../09-decisions-and-open-questions.md#newly-identified-unknowns) sharing lifecycle; I-04 device validation.

---

## LOC-03 — Member positions on the shared map


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-03 |
| Category | Live locations |
| PRD source | §6.3; §11 location freshness |
| Requirement text | "Display member positions on the shared map so the group can identify separation or delay." |
| Status | **Confirmed.** Map without guidance depends on **Feasibility gate S1**. |

### Purpose and scope

- **User need:** see who is ahead, behind, or disconnected.
- **Actors:** member app (renderer); RTDB.
- **Trigger:** location, presence, or participant updates.
- **Preconditions:** Active participation.
- **Postconditions:** markers with name and heading; last-updated/stale state where updates stopped.
- **Out of scope:** automatic separation alerts (not specified).

### Rules and authorization

- Read-only rendering from `locations`, `presence`, and `participants` (names); active members only.
- Freshness computed from server time: `now_server − ts`, using the RTDB server-time offset (Proposed). Stale threshold **TBD** ([U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Markers and the route line are drawn on the Navigation SDK's map; members not navigating see the map without starting guidance (Stack §8, confirm in S1). The standalone Maps SDK is not used.
- State is never conveyed by colour alone (PRD §11 accessibility): stale markers also show text such as "2 min ago".

### Happy-path sequence

Member app renders live and stale markers on the Navigation SDK map.

```mermaid
sequenceDiagram
    participant DB as RTDB
    participant Repo as LocationRepository
    participant VM as Convoy map ViewModel
    participant NM as Navigation SDK map
    DB-->>Repo: participants (names), presence, locations
    Repo->>VM: member list with lat, lng, heading, ts, presence
    VM->>VM: age = server now minus ts
    alt age within threshold and connected
        VM->>NM: draw marker with heading and name
    else stale or disconnected
        VM->>NM: draw last-known marker with "last updated" label
    end
    VM->>NM: draw canonical route polyline (NAV-02)
    loop on each update
        DB-->>Repo: changed location record
        Repo->>VM: update one member
        VM->>NM: move marker
    end
```

### Requirement-focused system architecture

Three RTDB subtrees combine into one map overlay.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Loc[("RTDB: locations")]
        Pres[("RTDB: presence")]
        Part[("RTDB: participants")]
        Off["RTDB server time offset"]
    end
    subgraph Device["Member device"]
        Repo["LocationRepository"]
        VM["Convoy map ViewModel"]
        NM["Navigation SDK map: markers, route line"]
    end
    Loc -->|"lat, lng, heading, ts"| Repo
    Pres -->|"connected state"| Repo
    Part -->|"display names, active"| Repo
    Off -->|"clock offset"| VM
    Repo -->|"merged member states"| VM
    VM -->|"markers, stale labels"| NM
```

### State and data

- Reads LATEST_LOCATION, PRESENCE, PARTICIPATION. Rendering state is device-local and derived.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member disconnected | Last-known marker with time label |
| Member left | Record deleted (Proposed); marker removed |
| Own device offline | Banner "Reconnecting"; markers frozen with ages growing |
| Navigation SDK cannot draw markers without guidance | S1 records it; alternative presentation **TBD** |

### Interfaces and contracts

- Listeners on `locations`, `presence`, `participants` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-05** (direct): moving devices show member positions and headings.
- Unit: age and stale computation with a server-time offset.
- Device: one phone goes offline; others show last-updated state; accessibility check that stale is labelled in text.

### Open questions and feasibility gates

- [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns) stale threshold; S1 map-without-guidance.

---

## Appendix A — Status labels

| Label | Meaning |
| --- | --- |
| **Confirmed** | Owner-confirmed product rule or requirement from the PRD. |
| **Adopted default** | PRD working default for a formerly open decision; changeable without reopening owner rules. |
| **Proposed** | Design choice made in this package or recommended by the Stack; not owner-approved. |
| **Assumption** | Taken as true to proceed; must be checked. |
| **Feasibility gate** | Depends on an unproven provider or device capability (Stack spikes S1-S5 and related checks). |
| **Decision required** | Cannot be completed correctly until someone decides. Tracked by ID in the decision register. |
| **TBD** | Value not given by the sources; do not invent it in code. |

## Appendix B — Decisions referenced in this domain

Copied from `09-decisions-and-open-questions.md`. That register is authoritative if it changes.

### Open decisions from PRD 16 and Stack 14

| ID | Issue | Source | Status | Consequence if undecided | Recommended option(s) | Evidence needed | Decision owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| DR-08 | Analytics retention (and analytics tool) | PRD §9, §16 D-10; Stack §14 | Decision required | Telemetry cannot ship to production | Aggregate events only (see [06](../../06-reliability-performance-and-observability.md)); retention period **TBD** | Privacy review | Owner | Public release |
| DR-09 | Measured capacity and battery targets | PRD §11.1, §16 D-10; Stack §14 | Decision required (after prototype) | Sizing stays assumption; no battery guarantee | Measure on device matrix during M1/M5 | Prototype measurements | Owner + Eng | M5 / release |

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-10 | Stale-location display threshold | LOC-03, PRD §11 | TBD | "Last updated" state lacks a cut-off | Measure update gaps in M1; choose threshold from data | Device measurements | Eng | M1 |
| U-16 | When location sharing runs and whether a member can pause it | LOC-01, PRD §11 | Decision required | Foreground-service lifecycle and privacy controls unclear | Runs while user has Active participation in a room; stops on leave or room end; pause control **TBD** | Owner preference | Owner | M1 |

### Proposed architecture decisions

| ID | Decision | Rationale | Affected |
| --- | --- | --- | --- |
| ADR-03 | Location and presence records use the RTDB server timestamp for `ts`/`lastChanged`, validated by Rules (`== now`) | Freshness checks independent of device clocks | LOC-01, ROOM-10 |
| ADR-07 | `leaveRoom` deletes the leaver's `locations/{uid}` and `presence/{uid}` | Privacy; a left member should not appear live on others' maps | ROOM-12, LOC-01 |

## Appendix C — Error categories

Copied from `04-interfaces-and-command-contracts.md` (Proposed). Commands return an HttpsError code plus a stable `reason`.

| HttpsError code | `reason` values |
| --- | --- |
| `unauthenticated` | `AUTH_REQUIRED` |
| `permission-denied` | `NOT_ACTIVE_MEMBER`, `NOT_VERIFIED`, `NOT_HOST`, `NOT_DRIVER`, `NOT_COPILOT`, `NOT_ELIGIBLE`, `NOT_SOS_AUTHORITY` |
| `not-found` | `ROOM_NOT_FOUND` (includes ended and deleted), `ROUND_NOT_FOUND`, `SESSION_NOT_FOUND`, `INCIDENT_NOT_FOUND`, `PROPOSAL_NOT_FOUND` |
| `failed-precondition` | `ROOM_ENDED`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `LINKS_DISABLED`, `ROUND_BUSY`, `ROUND_CLOSED`, `NOT_AWAITING_HOST`, `ROUTE_ALREADY_SET`, `ROUTE_OBSOLETE`, `SLOT_OCCUPIED`, `TOKEN_INVALID`, `SESSION_ENDED`, `PROPOSAL_NOT_PENDING`, `SOS_NOT_ACTIVE`, `CONFIRMATION_REQUIRED`, `PLACE_UNRESOLVED`, `VOICE_DISABLED`, `AI_SESSION_BUSY` |
| `already-exists` | `VOTE_FINAL` (a different choice after an accepted vote) |
| `invalid-argument` | `INVALID_FIX`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `INVALID_INPUT` |
| `resource-exhausted` | `RATE_LIMITED` |
| `unavailable` | `PROVIDER_UNAVAILABLE` (Routes, Places, ILMU, LiveKit, FCM); retryable |
