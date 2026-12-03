# Navigation — combined design

| Field | Value |
| --- | --- |
| Domain | Navigation (§6.1 of JalanTerus-PRD.md) |
| Requirements | NAV-01 to NAV-05 (5) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/NAV-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [NAV-01 — Solo navigation to a destination with optional stops](#nav-01--solo-navigation-to-a-destination-with-optional-stops)
- [NAV-02 — Same active convoy route on all members' devices](#nav-02--same-active-convoy-route-on-all-members-devices)
- [NAV-03 — Recovery options for a separated member](#nav-03--recovery-options-for-a-separated-member)
- [NAV-04 — Individual navigation never replaces the convoy route](#nav-04--individual-navigation-never-replaces-the-convoy-route)
- [NAV-05 — Canonical convoy route definition](#nav-05--canonical-convoy-route-definition)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## NAV-01 — Solo navigation to a destination with optional stops


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-01 |
| Category | Navigation |
| PRD source | §6.1 Navigation |
| Requirement text | "Provide map-based navigation to a selected destination with optional stops in Solo Mode." |
| Status | **Confirmed.** **Feasibility gate S1** (Navigation SDK behaviour on target devices, regions, transport modes). |

### Purpose and scope

- **User need:** a single traveller navigates independently; this is also the foundation for Co-Pilot (CP-01) and convoy guidance (NAV-02).
- **Actors:** solo user.
- **Trigger:** user chooses Solo, selects a destination, optionally adds ordered stops, starts guidance.
- **Preconditions:** location permission granted; Navigation SDK terms accepted on the device (S1); network available for route calculation.
- **Postconditions:** turn-by-turn guidance runs on the device. No shared or backend state is written.
- **Out of scope:** offline navigation (PRD §4.2); sharing location; any convoy route. **Assumption:** solo navigation does not require sign-in, because ROOM-11 requires sign-in only for room and Co-Pilot actions.

### Rules and authorization

- Device-only feature: the Android app and the Navigation SDK own the whole flow; no Cloud Functions call.
- Stops are ordered and editable by the solo user only.
- Transport modes: car and motorcycle where the provider supports them in Malaysia (**Assumption** extending NAV-05's mode list to Solo).
- The app must include the Navigation SDK without the standalone Maps SDK (Stack §4, S1).

### Happy-path sequence

Solo user selects a destination and a stop, then starts guidance; no backend involvement.

```mermaid
sequenceDiagram
    actor U as Solo user
    participant App as Android app
    participant PS as Places SDK
    participant NS as Navigation SDK
    participant LP as Fused Location Provider
    U->>App: search "destination"
    App->>PS: autocomplete(query)
    PS-->>App: predictions with placeId
    U->>App: choose destination, add stop
    App->>NS: set destinations(stop, destination, travel mode)
    alt route found
        NS-->>App: route ready, ETA
        U->>App: Start
        App->>NS: start guidance
        loop while guiding
            LP-->>NS: position, heading
            NS-->>App: maneuver, remaining ETA
        end
    else no route or no network
        NS-->>App: route error
        App-->>U: explain, offer retry or edit stops
    end
```

### Requirement-focused system architecture

Everything runs inside the device; Google services are reached only through the SDKs.

```mermaid
flowchart LR
    subgraph Device["Device"]
        Solo["SoloScreen + ViewModel"]
        NavWrap["Navigation SDK wrapper"]
        PSDK["Places SDK"]
        NSDK["Navigation SDK"]
        FLP["Fused Location Provider"]
    end
    subgraph Providers["Google Maps Platform"]
        GMP["Places and navigation services"]
    end
    Solo -->|"query text"| PSDK
    PSDK -->|"placeId, name"| Solo
    Solo -->|"ordered waypoints, mode"| NavWrap
    NavWrap -->|"destinations, start guidance"| NSDK
    FLP -->|"position"| NSDK
    NSDK -->|"route request via SDK"| GMP
    NSDK -->|"maneuvers, ETA"| Solo
```

### State and data

- Destination, stops, travel mode, and guidance state are **device-local** and held in the ViewModel/Navigation SDK session; not persisted (Proposed).
- No RTDB entity. Solo state becomes shared only when a Co-Pilot session mirrors it ([CP-03](../Co-Pilot/CP-03.md)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Location permission denied | Explain why location is needed; guidance cannot start; search still works (PRD §11 permissions) |
| Terms not accepted | Show the SDK terms flow; no guidance until accepted |
| No network / route not found | Error with retry; destination and stops kept |
| App backgrounded | Guidance continues if the Navigation SDK supports it with the foreground service (verify in S1) |
| Provider quota or key error | Feature-level error; app remains usable |

### Interfaces and contracts

- Places SDK autocomplete and place details (device).
- Navigation SDK destination, guidance, and listener APIs; exact methods from current official docs ([08](../../08-integrations-and-feasibility-gates.md), I-01, I-03).
- No callable command. See [04 §13](../../04-interfaces-and-command-contracts.md#13-provider-calls-backend-unless-noted).

### Acceptance and test traceability

- **AT-01** (direct): solo user selects destination and stop and navigates without room or co-pilot.
- Unit: ViewModel keeps waypoint order on add/remove.
- Device: device matrix (stock Android + Xiaomi/Oppo/Vivo), car and two-wheeler modes where available.
- No emulator test applies (no backend).

### Open questions and feasibility gates

- S1 navigation behaviour ([08](../../08-integrations-and-feasibility-gates.md), I-01).
- Minimum Android version [DR-03](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
- Two-wheeler support in Malaysia (I-02).

---

## NAV-02 — Same active convoy route on all members' devices


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-02 |
| Category | Navigation |
| PRD source | §6.1 Navigation |
| Requirement text | "Display the same active convoy route, destination, stops, and shared ETA information across room members' devices after an approved update." |
| Status | **Confirmed.** **Feasibility gate S1** for device guidance conformity. |

### Purpose and scope

- **User need:** everyone in the convoy understands the active route and agreed stops (PRD §3).
- **Actors:** active members (readers); Cloud Functions (sole writer).
- **Trigger:** a new route version is published by `setInitialRoute` ([VOTE-10](../Proposals%20and%20voting/VOTE-10.md)) or by route application after an approved round ([VOTE-09](../Proposals%20and%20voting/VOTE-09.md)).
- **Preconditions:** member has Active participation; `rooms/{r}/route` exists.
- **Postconditions:** each connected device renders the same `version`, destination, ordered stops, polyline, and shared ETA, and configures its Navigation SDK with the same destination and stops.
- **Out of scope:** identical turn-by-turn paths (NAV-05); individual recovery routes ([NAV-03](#nav-03--recovery-options-for-a-separated-member)).

### Rules and authorization

- Only Cloud Functions write `rooms/{r}/route` (Rules `.write: false`).
- Clients render the route from the listener; they never compute or merge route versions.
- "Shared ETA" = `etaSec` computed by Routes API at apply time. Each device may additionally show its own Navigation SDK ETA, clearly labelled (Proposed, [U-18](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- A pending or failed application never changes what members see as the active route (VOTE-13).

### Happy-path sequence

An approved update reaches two members; each applies destination and stops to its own guidance.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant A as Member app A
    participant B as Member app B
    participant NS as Navigation SDK
    Fn->>DB: Txn route version n to n+1 (destination, stops, polyline, etaSec)
    DB-->>A: route listener: version n+1
    DB-->>B: route listener: version n+1
    A->>A: render polyline, stops, shared ETA
    B->>B: render polyline, stops, shared ETA
    alt device near route origin and routeToken present
        B->>NS: set destinations with route token
    else otherwise
        B->>NS: set destinations(stops, destination) without token
    end
    NS-->>B: guidance updated
    opt device offline during update
        DB-->>A: on reconnect, current version only
    end
```

### Requirement-focused system architecture

One backend writer, many read-only renderers; each device feeds its own Navigation SDK.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fn["Cloud Functions: voting"]
        DB[("RTDB: rooms/r/route")]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Each member device"]
        Repo["RoomRepository route flow"]
        Map["Convoy map screen"]
        NavWrap["Navigation SDK wrapper"]
    end
    Fn -->|"computeRoutes"| Routes
    Routes -->|"polyline, duration, token"| Fn
    Fn -->|"versioned route write"| DB
    DB -->|"route snapshot"| Repo
    Repo -->|"version, stops, ETA"| Map
    Repo -->|"destination, stops, token"| NavWrap
```

### State and data

- Entity: SHARED_ROUTE ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)): `version`, `destination`, `stops[]`, `origin`, `polyline`, `etaSec`, `travelMode`, `routeToken?`.
- **Canonical** in RTDB; device copies are **cached** renderings. Retained until room end (ROOM-08).
- Readable by active members only.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Device offline at publish | Listener delivers the current version on reconnect; intermediate versions are skipped |
| Navigation SDK rejects route token | Fall back to destination + stops without token; record in S1 |
| Route calculation fails | No new version; previous route remains authoritative ([VOTE-13](../Proposals%20and%20voting/VOTE-13.md)) |
| Member left the room | Read denied (ROOM-12); app stops rendering |
| Stale render | Version number shown in UI (Proposed) so testers can compare devices |

### Interfaces and contracts

- Read: `rooms/{r}/route` listener ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Write: `applyApprovedRoute`, `setInitialRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).
- Provider: Routes API `computeRoutes` (backend).

### Acceptance and test traceability

- **AT-13** (direct): an approved update appears once across devices; recovery or SOS navigation does not overwrite it.
- Emulator: two clients observe the same version after one apply; repeated apply produces no second version.
- Device: two or more phones show identical destination, stops, and version; route-update latency recorded (target **TBD**, PRD §12).

### Open questions and feasibility gates

- S1 route-token behaviour and [C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources).
- Shared ETA refresh [U-18](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
- Deviation acceptance [DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## NAV-03 — Recovery options for a separated member


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-03 |
| Category | Navigation |
| PRD source | §6.1 Navigation; journey §7.6 |
| Requirement text | "Offer Return to Convoy Route and Use My Own Route to a separated member. The second option leads to the convoy destination through a suitable individual route." |
| Status | **Confirmed.** Guidance quality is subject to **Feasibility gate S1**. |

### Purpose and scope

- **User need:** a member who fell behind or took a wrong turn can reconnect without changing the group's route.
- **Actors:** separated member (any active member).
- **Trigger:** the member opens recovery options (PRD §7.6 step 1). Automatic separation detection is not specified; this design is member-initiated (**Assumption**).
- **Preconditions:** Active participation; a canonical route has been received at least once.
- **Postconditions:** only that member's Navigation SDK session changes; the canonical route and other members are unaffected.
- **Out of scope:** publishing the member's path; voting; changing stops for others.

### Rules and authorization

- Device-only decision; reads `rooms/{r}/route`, never writes it (Rules deny; [NAV-04](#nav-04--individual-navigation-never-replaces-the-convoy-route)).
- **Return to Convoy Route (Proposed mechanism):** the app computes a rejoin point on the canonical polyline ahead of the member and sets destinations = rejoin point, remaining stops, destination.
- **Use My Own Route:** destinations = convoy destination via the Navigation SDK's own route. Whether remaining shared stops are included is **Decision required** ([U-23](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); this design routes to the destination only, per the PRD wording.
- Location sharing continues, so the group still sees the member (LOC-01).

### Happy-path sequence

Separated member chooses one recovery option; nothing shared is written.

```mermaid
sequenceDiagram
    actor M as Separated member
    participant App as Member app
    participant DB as RTDB
    participant NS as Navigation SDK
    DB-->>App: route listener: current version (cached)
    M->>App: open recovery options
    App-->>M: Return to Convoy Route / Use My Own Route
    alt Return to Convoy Route
        App->>App: compute rejoin point on canonical polyline ahead
        App->>NS: set destinations(rejoin point, remaining stops, destination)
    else Use My Own Route
        App->>NS: set destinations(convoy destination)
    end
    NS-->>App: personal guidance started
    Note over App,DB: no write to rooms/r/route
    opt canonical route changes during recovery
        DB-->>App: route version n+1
        App-->>M: prompt to update personal guidance
    end
```

### Requirement-focused system architecture

The recovery screen reads the canonical route and drives only the personal navigation session.

```mermaid
flowchart LR
    subgraph Device["Separated member device"]
        Rec["Recovery screen + ViewModel"]
        Repo["RoomRepository route flow"]
        NavWrap["Navigation SDK wrapper: personal session"]
        LocSvc["TripLocationService"]
    end
    subgraph GCP["Trusted backend"]
        DB[("RTDB")]
        Rules["Security Rules"]
    end
    DB -->|"canonical route (read)"| Repo
    Repo -->|"polyline, stops, destination"| Rec
    Rec -->|"rejoin or own-route waypoints"| NavWrap
    LocSvc -->|"own location write"| Rules
    Rules -->|"allowed own location"| DB
    NavWrap -.->|"no route write permitted"| Rules
```

### State and data

- Reads SHARED_ROUTE (canonical). Personal recovery route is **device-local** in the Navigation SDK session; not stored.
- Own LATEST_LOCATION continues to be written (ephemeral).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Offline, route cached in memory | Use last received route with "may be outdated" label; refresh on reconnect |
| No route received yet | Option disabled with explanation |
| Rejoin point unreachable / SDK error | Offer Use My Own Route; retry |
| Canonical route updated meanwhile | Prompt to re-plan to the new destination and stops |
| Reconnect after disconnection | Room state restored without proximity or approval ([ROOM-06](../Convoy%20room%20entry%20and%20membership/ROOM-06.md)) |

### Interfaces and contracts

- Read: `rooms/{r}/route` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Device: Navigation SDK destination APIs. No callable command.

### Acceptance and test traceability

- **AT-13** (direct): an individual recovery route does not overwrite the canonical route.
- Rules test: client write to `rooms/{r}/route` is denied.
- Unit: rejoin-point selection from a polyline and current position.
- Device: one phone deviates, uses each option; other phones' route version unchanged.

### Open questions and feasibility gates

- Own-route stops [U-23](../../09-decisions-and-open-questions.md#newly-identified-unknowns); separation detection not specified.
- S1 guidance quality.

---

## NAV-04 — Individual navigation never replaces the convoy route


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-04 |
| Category | Navigation |
| PRD source | §6.1 Navigation; rule 3 in §5.1 |
| Requirement text | "Keep individual recovery, private routing, and voluntary navigation to an SOS sender separate from the canonical convoy route." |
| Status | **Confirmed.** This is a **constraint**, not a standalone journey; the design shows how it is enforced. |

### Purpose and scope

- **User need:** a private detour, recovery path, or SOS response never changes the group's route (PRD §4.2).
- **Actors:** any active member (including the host); Security Rules; Cloud Functions.
- **Trigger:** a member starts recovery ([NAV-03](#nav-03--recovery-options-for-a-separated-member)), a private destination, or Navigate to Member ([SOS-03](../Emergency%20SOS/SOS-03.md)); or the Navigation SDK reroutes after a deviation.
- **Preconditions:** a canonical route exists.
- **Postconditions:** `rooms/{r}/route` unchanged; other members unaffected; the member can restore canonical guidance.
- **Out of scope:** automatic route changes from detours (excluded in PRD §4.2).

### Rules and authorization

- `rooms/{r}/route` is writable only by Cloud Functions; clients get `.write: false`.
- Cloud Functions write the route only from `setInitialRoute` or an approved round's application; no handler reads a member's personal navigation.
- The host's own reroutes are personal too; only the host's **location** is used as origin at apply time (NAV-05).
- The app keeps two separate states: canonical route (from RTDB) and personal guidance session (Navigation SDK).

### Happy-path sequence

A member navigates to an SOS sender; a modified client's attempt to publish its route is denied.

```mermaid
sequenceDiagram
    actor M as Member
    participant App as Member app
    participant NS as Navigation SDK
    participant DB as RTDB with Rules
    participant Fn as Cloud Functions
    M->>App: Navigate to Member (SOS)
    App->>NS: set destinations(sender live position)
    NS-->>App: personal guidance
    NS-->>App: reroute after deviation (local only)
    alt modified client tries to publish personal route
        App->>DB: write rooms/r/route
        DB-->>App: PERMISSION_DENIED
    end
    Note over Fn,DB: Fn writes route only after setInitialRoute or approved round
    M->>App: Return to convoy guidance
    DB-->>App: canonical route version n (unchanged)
    App->>NS: set destinations(canonical stops, destination)
```

### Requirement-focused system architecture

Two separate state holders on the device; one writer in the backend.

```mermaid
flowchart LR
    subgraph Device["Member device (untrusted)"]
        Personal["Personal guidance: recovery, private, SOS"]
        Canon["Canonical route view model"]
        NSDK["Navigation SDK"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Security Rules: route write false"]
        DB[("RTDB: rooms/r/route")]
        Fn["Cloud Functions: voting, rooms"]
    end
    Personal -->|"personal waypoints"| NSDK
    Canon -->|"canonical waypoints on return"| NSDK
    DB -->|"route listener"| Canon
    Personal -.->|"route write attempt denied"| Rules
    Fn -->|"only after setInitialRoute or approved round"| DB
```

### State and data

- SHARED_ROUTE is **canonical**; personal routes are **device-local** and never persisted or shared.
- SOS navigation target comes from SOS_INCIDENT and the sender's LATEST_LOCATION ([SOS-09](../Emergency%20SOS/SOS-09.md)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Client write to route | Denied by Rules; UI never offers it |
| Personal guidance active when canonical route changes | App informs member; personal session continues until member returns (Proposed) |
| App restart during personal navigation | Personal session not restored automatically; canonical route shown (Proposed) |

### Interfaces and contracts

- Rules obligation: `rooms/{r}/route` `.write: false` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).
- Only writers: `setInitialRoute`, `applyApprovedRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).

### Acceptance and test traceability

- **AT-13** (direct): individual recovery route or SOS navigation does not overwrite the approved route.
- Rules test: direct client write to route denied (also part of AT-27).
- Code review checklist: no repository method writes `route`.
- Device: SOS navigation on one phone; other phones' route version unchanged.

### Open questions and feasibility gates

None identified from the source documents.

---

## NAV-05 — Canonical convoy route definition


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-05 |
| Category | Navigation |
| PRD source | §6.1 Navigation; §10 navigation gate; §16 D-02 |
| Requirement text (summary) | The canonical convoy route consists of a route ID and version, destination, ordered stops, origin (the host's latest valid location when applied), a display polyline, and ETA. Every member navigates to the same destination and stops. Identical turn-by-turn paths are not guaranteed. Supported modes are car and motorcycle (two-wheeler), subject to provider support in Malaysia. |
| Status | **Adopted default.** **Feasibility gate S1.** Deviation acceptance **Decision required** ([DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

### Purpose and scope

- **User need:** one agreed route definition that every device can follow, honest about path differences.
- **Actors:** Cloud Functions (builder), Routes API, member devices.
- **Trigger:** `setInitialRoute` or route application after an approved round.
- **Preconditions:** destination and stops resolved to place IDs; host has a stored location fix.
- **Postconditions:** `rooms/{r}/route` holds a complete versioned definition; devices navigate to the same destination and stops.
- **Out of scope:** guaranteeing identical turn-by-turn paths.

### Rules and authorization

- Built only by Cloud Functions; travel mode `DRIVE` or `TWO_WHEELER`.
- **Origin:** the host's latest stored fix from `locations/{hostUid}`. When the host has no recent fix (for example, host offline per ROOM-09), this design uses the most recent stored fix and records its age (**Proposed**, [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns)), because the origin only shapes the display polyline and ETA.
- Travel mode is chosen by the host at `setInitialRoute` and kept for the room (**Proposed**, [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- **Route token:** requested where supported. A device uses it only when near the route origin; otherwise it navigates to the same waypoints without the token (Stack §8). The PRD wording differs ([C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources)); S1 decides. "Near origin" distance **TBD** from S1.

### Happy-path sequence

The backend builds the canonical route; devices choose token or waypoint navigation.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant RA as Routes API
    participant A as Member app near origin
    participant B as Member app far from origin
    participant NS as Navigation SDK
    Fn->>DB: read locations/hostUid (origin)
    Fn->>RA: computeRoutes(origin, ordered stops, destination, travelMode, request token)
    alt route computed
        RA-->>Fn: polyline, duration, distance, routeToken?
        Fn->>DB: Txn route version+1 (routeId, destination, stops, origin, polyline, etaSec, token)
        DB-->>A: route snapshot
        DB-->>B: route snapshot
        A->>NS: set destinations with route token
        B->>NS: set destinations(stops, destination) without token
        Note over A,B: paths may differ, deviations recorded for AT-40
    else provider error
        RA-->>Fn: error
        Fn->>DB: keep previous version, applyStatus applyFailed
    end
```

### Requirement-focused system architecture

Route builder in the backend; per-device token decision at the edge.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Builder["Cloud Functions: route builder"]
        Loc[("RTDB: locations/hostUid")]
        Route[("RTDB: rooms/r/route")]
        Sec["Secret Manager: Maps server key"]
    end
    subgraph Providers["Google"]
        Routes["Routes API"]
    end
    subgraph Device["Member device"]
        Decide["Token decision: near origin?"]
        NSDK["Navigation SDK"]
    end
    Loc -->|"host fix as origin"| Builder
    Sec -->|"server key"| Builder
    Builder -->|"computeRoutes request"| Routes
    Routes -->|"polyline, ETA, token"| Builder
    Builder -->|"versioned route"| Route
    Route -->|"route snapshot"| Decide
    Decide -->|"token or plain waypoints"| NSDK
```

### State and data

- SHARED_ROUTE fields per [03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions). Canonical; deleted at room end.
- Route token lifetime and constraints (routing preference, waypoint support) must be verified in official docs during S1.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Routes API failure | No new version; Apply Failed and retry ([VOTE-13](../Proposals%20and%20voting/VOTE-13.md)) |
| Two-wheeler unsupported for a route | Error surfaced; mode support recorded in S1 (I-02) |
| Token rejected or expired on device | Navigate to waypoints without token |
| Host fix missing entirely | `HOST_LOCATION_UNAVAILABLE`; initial route cannot be set |

### Interfaces and contracts

- `setInitialRoute`, `applyApprovedRoute` ([04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route)).
- Routes API `computeRoutes` with route token where supported; Navigation SDK planned-route APIs ([08](../../08-integrations-and-feasibility-gates.md), I-01, I-02).

### Acceptance and test traceability

- **AT-40** (direct, with UX-04): members navigate to the canonical destination and stops; deviations are recorded.
- Unit: route record builder fills all NAV-05 fields; version increments by one.
- Device (S1): device A follows token polyline; device B starts about 300 m away; deviation and rerouting recorded.

### Open questions and feasibility gates

- S1; [C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources); [DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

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
| DR-03 | Minimum Android version | PRD §16 D-02; Stack §14 | Decision required | Build config cannot be finalized | Highest minimum among selected SDKs (Navigation, Places, Firebase BoM, LiveKit if used, Code Scanner) | Each SDK's current setup page | Eng | M0/M1 |
| DR-04 | Acceptance of per-device route deviation after S1 | PRD §16 D-02, NAV-05; Stack §14 | Decision required (after S1) | NAV-05 cannot be declared accepted; AT-40 deviation criterion undefined | Accept "same destination and stops; paths may differ" if S1 shows deviation | S1 results on two devices | Owner | M1 |

### Conflicts between sources

| ID | Conflict | Source A | Source B | Status | Recommendation |
| --- | --- | --- | --- | --- | --- |
| C-03 | Route token use for members away from the origin | PRD §10 navigation gate: "A route token is computed from one origin; members elsewhere are rerouted onto it" | Stack §8: "A device may use the stored route token only when it is near the route's origin; otherwise it navigates to the same waypoints without the token" | Decision required (after S1) | Follow Stack until S1 shows token behaviour for distant devices; record result and align both documents. |

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-18 | Whether the shared ETA refreshes after apply | NAV-02 | Proposed | Shared ETA may become stale on long trips | Shared ETA computed at apply; each device also shows its own Navigation SDK ETA | Owner confirmation | Owner | M1 |
| U-23 | Whether Use My Own Route includes the remaining shared stops | NAV-03 ("leads to the convoy destination") | Decision required | Recovery guidance may skip agreed stops or contradict member expectations | Destination only, per PRD wording; offer "include stops" if owner prefers | Usability sessions | Owner | M1 |
| U-24 | Route origin when the host has no recent valid fix (for example host offline) | NAV-05 ("host's latest valid location"), ROOM-09 | Proposed | Approved changes could fail to apply while the host is offline | Use the host's most recent stored fix and record its age; origin affects only display polyline and ETA | S1 results | Owner + Eng | M1 |
| U-25 | Where convoy travel mode (car or two-wheeler) is chosen and whether it can change | NAV-05 | Proposed | Route builder lacks an authoritative mode | Host chooses at `setInitialRoute`; fixed for the room in v1 | Owner confirmation | Owner | M1 |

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
