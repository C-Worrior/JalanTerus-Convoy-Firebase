# Navigation — feature design (NAV-01 to NAV-05)

Feature-level view of the whole Navigation capability: one end-to-end sequence and one architecture diagram covering every Navigation requirement. Detailed per-requirement designs are in this folder: [NAV-01](NAV-01.md) · [NAV-02](NAV-02.md) · [NAV-03](NAV-03.md) · [NAV-04](NAV-04.md) · [NAV-05](NAV-05.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Navigation |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.1; rule 3 in §5.1; §10 navigation gate; §16 D-02 |
| Stack source | [Stack.md](../../../Stack.md) §8 (Google integration), §13 spike S1 |
| Overall status | Confirmed core capability; **Feasibility gate S1** applies to every requirement |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| NAV-01 | Provide map-based navigation to a selected destination with optional stops in Solo Mode. | Confirmed; gate S1 |
| NAV-02 | Display the same active convoy route, destination, stops, and shared ETA information across room members' devices after an approved update. | Confirmed; gate S1 |
| NAV-03 | Offer Return to Convoy Route and Use My Own Route to a separated member. The second option leads to the convoy destination through a suitable individual route. | Confirmed |
| NAV-04 | Keep individual recovery, private routing, and voluntary navigation to an SOS sender separate from the canonical convoy route. | Confirmed (constraint) |
| NAV-05 | The canonical convoy route consists of a route ID and version, destination, ordered stops, origin (the host's latest valid location when applied), a display polyline, and ETA. Every member navigates to the same destination and stops; identical turn-by-turn paths are not guaranteed. Car and motorcycle (two-wheeler), subject to provider support in Malaysia. | Adopted default; gate S1; deviation acceptance Decision required (DR-04) |

## Purpose and scope

- **User need:** travel alone with turn-by-turn guidance (Solo), or travel as a convoy that follows one agreed route while each person can still find their own way back when separated.
- **Actors:** solo user; convoy members (readers of the shared route); host (whose location is the route origin); Cloud Functions (only writer of the shared route); Google Routes API; Navigation SDK and Places SDK on each phone.
- **Triggers:** user starts Solo navigation (NAV-01); a shared route version is published by `setInitialRoute` or by applying an approved vote (NAV-02, NAV-05); a member opens recovery options (NAV-03); a member starts private or SOS navigation, or the SDK reroutes (NAV-04).
- **Preconditions:** location permission; Navigation SDK terms accepted; network for route calculation; for convoy features, signed in and Active participation in the room.
- **Postconditions:** each device runs its own guidance; in a convoy, every device shows the same route version, destination, stops, and shared ETA; personal routes never change the shared route.
- **Out of scope:** offline navigation (PRD §4.2); identical turn-by-turn paths on every phone (NAV-05); automatic route changes from one member's detour (PRD §4.2); automatic separation detection (not specified, member-initiated in this design).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Solo navigation is device-only: no backend call, no shared state. Sign-in not required for Solo (**Assumption**; ROOM-11 requires sign-in only for room/Co-Pilot actions). | NAV-01 | Android app |
| R2 | `rooms/{r}/route` is written **only** by Cloud Functions, and only from `setInitialRoute` or an approved round's application. Clients have `.write: false`. | NAV-02, NAV-04 | Security Rules + Cloud Functions |
| R3 | Clients render the route from the RTDB listener and never compute or merge versions; the version number is shown so devices can be compared. | NAV-02 | Android app |
| R4 | Shared ETA = `etaSec` computed by Routes API at apply time; each device may also show its own SDK ETA, labelled (**Proposed**, U-18). | NAV-02 | Cloud Functions / app |
| R5 | The canonical route record holds `routeId`, `version`, `destination`, ordered `stops`, `origin`, `polyline`, `etaSec`, `travelMode` (`DRIVE` or `TWO_WHEELER`), optional `routeToken`. | NAV-05 | Cloud Functions route builder |
| R6 | Origin = host's latest stored fix; if none is recent, use the most recent stored fix and record its age (**Proposed**, U-24). Travel mode chosen by host at `setInitialRoute` (**Proposed**, U-25). | NAV-05 | Cloud Functions |
| R7 | A device uses the route token only when near the route origin; otherwise it navigates to the same waypoints without the token (Stack §8; PRD wording differs, C-03). | NAV-02, NAV-05 | Android app |
| R8 | Recovery: *Return to Convoy Route* = rejoin point on the canonical polyline ahead + remaining stops + destination (**Proposed**); *Use My Own Route* = convoy destination only (U-23). | NAV-03 | Android app |
| R9 | Personal guidance (recovery, private, SOS, SDK reroutes) lives only in the device's Navigation SDK session. Only the host's *location* (not its route) feeds the canonical origin. | NAV-04 | App design + Rules |
| R10 | The app includes the Navigation SDK without the standalone Maps SDK; members not navigating see the SDK map without starting guidance (confirm in S1). | All | Build configuration |

## Happy-path sequence

One journey covering all five requirements: Solo guidance, publication of a canonical route, convoy members following it, a separated member recovering, and a personal route that is never published.

```mermaid
sequenceDiagram
    actor U as Solo user or member
    participant App as Member app
    participant PS as Places SDK
    participant NS as Navigation SDK
    participant Fn as Cloud Functions
    participant DB as RTDB with Rules
    participant RA as Routes API
    Note over U,NS: NAV-01 Solo navigation (device only)
    U->>App: search destination, add stop
    App->>PS: autocomplete(query)
    PS-->>App: placeId, name
    App->>NS: set destinations(stop, destination, travel mode)
    alt route found
        NS-->>App: route, ETA, start guidance
    else no route or no network
        NS-->>App: error, user may retry or edit stops
    end
    Note over Fn,RA: NAV-05 canonical route built after setInitialRoute or an approved vote
    Fn->>DB: read locations/hostUid as origin
    Fn->>RA: computeRoutes(origin, ordered stops, destination, travelMode, request token)
    alt route computed
        RA-->>Fn: polyline, duration, distance, routeToken?
        Fn->>DB: Txn route version n to n+1 (routeId, destination, stops, origin, polyline, etaSec)
    else provider error
        RA-->>Fn: error
        Fn->>DB: keep version n, applyStatus applyFailed (VOTE-13)
    end
    Note over App,DB: NAV-02 every member device follows the same version
    DB-->>App: route listener: version n+1
    App->>App: render polyline, stops, shared ETA, version number
    alt device near origin and token present
        App->>NS: set destinations with route token
    else otherwise
        App->>NS: set destinations(stops, destination) without token
    end
    NS-->>App: guidance (paths may differ per device, deviations recorded)
    Note over U,NS: NAV-03 separated member chooses a recovery option
    U->>App: open recovery options
    alt Return to Convoy Route
        App->>App: rejoin point on canonical polyline ahead
        App->>NS: set destinations(rejoin point, remaining stops, destination)
    else Use My Own Route
        App->>NS: set destinations(convoy destination)
    end
    Note over App,DB: NAV-04 personal routes stay on the device
    NS-->>App: local reroute after deviation (not published)
    opt modified client tries to publish its personal route
        App->>DB: write rooms/r/route
        DB-->>App: PERMISSION_DENIED
    end
    U->>App: return to convoy guidance
    App->>NS: set destinations(canonical stops, destination)
```

## Requirement-focused system architecture

Whole Navigation slice: device-local guidance for everyone, one trusted writer for the canonical route, and a Rules wall that keeps personal routes out of shared state.

```mermaid
flowchart LR
    subgraph Device["Member or solo device (untrusted)"]
        Screens["Solo, convoy map, recovery screens + ViewModels"]
        Repo["RoomRepository: route flow"]
        Personal["Personal guidance state: solo, recovery, private, SOS"]
        NavWrap["Navigation SDK wrapper"]
        PSDK["Places SDK"]
        NSDK["Navigation SDK: map and guidance"]
        LocSvc["TripLocationService"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Builder["Cloud Functions: setInitialRoute, apply core (route builder)"]
        Rules["Security Rules: route write false"]
        Route[("RTDB: rooms/r/route (versioned)")]
        HostFix[("RTDB: locations/hostUid")]
        Sec["Secret Manager: Maps server key"]
    end
    subgraph Providers["Google Maps Platform"]
        Routes["Routes API"]
        GNav["Places and navigation services"]
    end
    Screens -->|"place query"| PSDK
    PSDK -->|"placeId"| Screens
    Screens -->|"waypoints, mode"| Personal
    Personal -->|"personal destinations"| NavWrap
    Repo -->|"canonical destination, stops, token"| NavWrap
    NavWrap -->|"set destinations, start guidance"| NSDK
    NSDK -->|"route requests via SDK"| GNav
    LocSvc -->|"own location write"| Rules
    Rules -->|"valid location"| HostFix
    HostFix -->|"host fix as origin"| Builder
    Sec -->|"server key"| Builder
    Builder -->|"computeRoutes"| Routes
    Routes -->|"polyline, ETA, token"| Builder
    Builder -->|"version-checked write"| Route
    Route -->|"route listener"| Repo
    Personal -.->|"route write denied"| Rules
```

## State and data

| Data | Where | Kind | Owner / writer | Retention | Requirement |
| --- | --- | --- | --- | --- | --- |
| Solo destination, stops, guidance state | Device (ViewModel + SDK session) | Device-local | Solo user | Not persisted (Proposed) | NAV-01 |
| SHARED_ROUTE: `routeId`, `version`, `destination`, `stops[]`, `origin`, `polyline`, `etaSec`, `distanceM`, `travelMode`, `routeToken?`, `computedAt`, `sourceRoundId?` | `rooms/{r}/route` | Canonical | Cloud Functions only | Until room end (ROOM-08) | NAV-02, NAV-05 |
| Rendered route on each phone | Device | Cached copy of canonical | App | Session | NAV-02 |
| Recovery, private, SOS navigation | Device (SDK session) | Device-local | Member | Never stored or shared | NAV-03, NAV-04 |
| Host fix used as origin | `rooms/{r}/locations/{hostUid}` | Ephemeral, latest only | Host's TripLocationService | Latest only | NAV-05 |

Route lifecycle: absent -> version 1 (`setInitialRoute`) -> version n+1 per applied approved round. Writes are a transaction that succeeds only if `version` equals the decision's base version. Access: active members read; nobody but the backend writes. Entity detail: [03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Location permission denied | NAV-01, NAV-03 | Explain; search still works; guidance cannot start | Unchanged |
| SDK terms not accepted | All | Show terms flow; no guidance until accepted | Unchanged |
| No network / route not found | NAV-01 | Error and retry; destination and stops kept | Device state kept |
| Routes API failure on publish | NAV-05 | No new version; Apply Failed with automatic and host retry (VOTE-13) | Previous route version |
| Device offline during publish | NAV-02 | Listener delivers current version on reconnect | Latest RTDB version |
| Route token rejected/expired | NAV-02, NAV-05 | Navigate to waypoints without token; record in S1 | Canonical route unchanged |
| Two-wheeler unsupported for a route | NAV-05 | Surface error; record in S1 | Previous route |
| Host fix missing entirely | NAV-05 | `HOST_LOCATION_UNAVAILABLE`; initial route cannot be set | No route |
| No route received yet, member offline | NAV-03 | Recovery disabled, or last cached route labelled "may be outdated" | Canonical route in RTDB |
| Canonical route changes during recovery | NAV-03, NAV-04 | Prompt member to re-plan; personal session continues until they choose | New canonical version |
| Client tries to write route | NAV-04 | `PERMISSION_DENIED` by Rules | Unchanged |
| Member left room | NAV-02 | Route read denied (ROOM-12) | Unchanged |

## Interfaces and contracts

| Interface | Caller | Purpose | Notes | Requirement |
| --- | --- | --- | --- | --- |
| Places SDK autocomplete / details | App | Place search | Device-side | NAV-01 |
| Navigation SDK destinations, guidance, listeners | App | Guidance and map | Exact methods from current docs (I-01) | All |
| `setInitialRoute(roomId, destination, stops, travelMode)` | Host | Version 1 of shared route | Host only, route absent; errors `NOT_HOST`, `ROUTE_ALREADY_SET`, `HOST_LOCATION_UNAVAILABLE`, `PROVIDER_UNAVAILABLE` | NAV-05 |
| `applyApprovedRoute` (internal) | Backend | New version after approved vote | Version-checked transaction; repeat is a no-op | NAV-02, NAV-05 |
| Routes API `computeRoutes` | Backend | Polyline, ETA, token | Server key from Secret Manager (I-02) | NAV-05 |
| `rooms/{r}/route` listener | App | Render canonical route | Read: active members; write: none | NAV-02, NAV-03 |

Full contracts: [04 §4 Shared route](../../04-interfaces-and-command-contracts.md#4-shared-route), [04 §12 client access](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations), [04 §13 provider calls](../../04-interfaces-and-command-contracts.md#13-provider-calls-backend-unless-noted).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| NAV-01 | AT-01 | Device: solo destination + stop on device matrix; unit: waypoint order |
| NAV-02 | AT-13 | Emulator: two clients see same version, double apply gives one version; device: identical destination/stops/version; route-update latency recorded (target TBD) |
| NAV-03 | AT-13 | Unit: rejoin-point selection; device: deviating phone uses both options, others unchanged |
| NAV-04 | AT-13; supporting AT-27 | Rules test: client route write denied; code review: no repository writes `route`; device: SOS navigation leaves version unchanged |
| NAV-05 | AT-40 | Unit: route record has all fields, version +1; device (S1): token polyline on A, B about 300 m away, deviation recorded |

## Open questions and feasibility gates

- **S1 Navigation and route token** — token acceptance, deviation, map without guidance, no standalone Maps SDK ([08](../../08-integrations-and-feasibility-gates.md)).
- [DR-03](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) minimum Android version; [DR-04](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) acceptance of per-device deviation.
- [C-03](../../09-decisions-and-open-questions.md#conflicts-between-sources) route-token use away from the origin.
- [U-18](../../09-decisions-and-open-questions.md#newly-identified-unknowns) shared ETA refresh; [U-23](../../09-decisions-and-open-questions.md#newly-identified-unknowns) own-route stops; [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns) origin when host fix is old; [U-25](../../09-decisions-and-open-questions.md#newly-identified-unknowns) travel-mode choice.
- Two-wheeler support in Malaysia (I-02); "near origin" distance TBD from S1.
