# Co-Pilot — feature design (CP-01 to CP-08)

Feature-level view of the whole Co-Pilot capability: one end-to-end sequence and one architecture diagram covering every Co-Pilot requirement. Detailed per-requirement designs are in this folder: [CP-01](CP-01.md) · [CP-02](CP-02.md) · [CP-03](CP-03.md) · [CP-04](CP-04.md) · [CP-05](CP-05.md) · [CP-06](CP-06.md) · [CP-07](CP-07.md) · [CP-08](CP-08.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Co-Pilot (one passenger helping one driver in the same vehicle) |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.5; rules 9-10 in §5.1; §5.2 permission matrix; journey §7.5; §13; §16 D-08 |
| Stack source | [Stack.md](../../../Stack.md) §6 (copilotSessions paths and Rules), §10 (Co-Pilot connection and access) |
| Overall status | Confirmed core capability; CP-07 and CP-08 are adopted defaults; co-pilot map depends on **Feasibility gate S1** |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| CP-01 | Start Co-Pilot from Solo Mode as a separate session intended for two people in the same vehicle. | Confirmed |
| CP-02 | Grant access through the session QR code. At most one co-pilot may hold the passenger slot. Hide the QR code or reject further joining while occupied. | Confirmed |
| CP-03 | Show the driver and co-pilot the same active navigation map, route, and destination. | Confirmed; gate S1 |
| CP-04 | Let the co-pilot propose destination or stop changes. Apply them only after the driver taps Approve; otherwise retain the current navigation. | Confirmed |
| CP-05 | Let the co-pilot leave voluntarily and the driver remove them or end the session at any time. End their access on departure, removal, or session termination. | Confirmed |
| CP-06 | Require scanning the QR again for every new connection after departure or removal. Remembered convoy membership is not an alternative authorization method. | Confirmed (constraint) |
| CP-07 | Each QR encodes a single-use join token that the backend validates and claims atomically. A new token is issued whenever the slot becomes free. All tokens become invalid when the session ends. A screenshot of a used token cannot claim the slot. | Adopted default |
| CP-08 | A temporary network interruption does not release the slot. Explicit leave, driver removal, or session end releases it. | Adopted default |

## Purpose and scope

- **User need:** a passenger searches and suggests stops on their own phone while the driver keeps full control and never has to hand over their phone.
- **Actors:** driver (session owner, sole approver); co-pilot passenger; other scanners (must fail once the slot is taken); Cloud Functions (`copilot` handlers); Security Rules; driver's and co-pilot's Navigation SDK; Google Code Scanner and ZXing core.
- **Triggers:** driver taps Share with Co-Pilot in Solo Mode; passenger scans the QR; driver's navigation changes; co-pilot proposes; driver taps Approve or Decline; leave, remove, or end; network drop; reconnection attempt.
- **Preconditions:** both signed in (ROOM-11); driver in Solo navigation (NAV-01); camera permission on the co-pilot phone.
- **Postconditions:** at most one co-pilot at any time; both phones show the driver's destination, stops, and route; changes apply only after a driver tap; access ends immediately on leave, removal, or end; any new connection needs a fresh scan.
- **Out of scope:** multiple co-pilots (PRD §4.2); voting (Co-Pilot is not a convoy); any authority from convoy roles; voice approval (UX-03); automatic release on long outages (U-04).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Any signed-in user in Solo Mode can create a session and becomes its driver. The session has no `roomId`; convoy roles grant nothing (PRD §5.2). Offered only from Solo Mode (Assumption). | CP-01 | `createCopilotSession` |
| R2 | QR payload = `sessionId` + random single-use token (at least 128 bits, Proposed). Token stored only at `copilotSessions/{s}/joinToken`, which no client can read. Driver gets it from the create response or `getCopilotJoinToken` (**Proposed**, U-21). | CP-01, CP-07 | Cloud Functions, Rules |
| R3 | `joinCopilot` = one transaction on `copilotSessions/{s}`: token matches AND `copilotUid` empty AND status not ended -> set `copilotUid`, status occupied, clear token. The driver UI hides the QR while occupied, but the backend check is the enforcement. | CP-02, CP-07 | `joinCopilot` |
| R4 | `copilotSessions/{s}/route` is written only by the driver and read only by the driver and current co-pilot. Mirror = destination, stops, version, updatedAt, plus polyline if the SDK exposes it (S1). The co-pilot map shows the route without starting guidance. | CP-03 | Rules, driver app |
| R5 | `proposeCopilotChange` requires `copilotUid == auth.uid`; a newer proposal supersedes an older pending one (**Proposed**, U-17). `approveCopilotChange(approve or decline)` requires `driverUid == auth.uid` and a pending proposal. The driver app then applies the change to its Navigation SDK and updates the mirror. | CP-04 | Cloud Functions, driver app |
| R6 | Approval comes only from an explicit driver tap on a large single-tap button; no voice, notification action, or timer can approve (UX-03, UX-04). | CP-04 | App design, code review |
| R7 | `leaveCopilot` (current co-pilot), `removeCopilot` and `endCopilot` (driver) clear `copilotUid`. Leave/remove -> `openSlot` with a new token and `tokenVersion + 1`; end -> `ended`, token cleared. All idempotent. | CP-05, CP-07 | Cloud Functions |
| R8 | Every co-pilot command re-checks `copilotUid == auth.uid`; clearing it revokes reads (Rules) and commands (guards). | CP-05 | Guards + Rules |
| R9 | `joinCopilot` is the only way to set `copilotUid`; no Co-Pilot handler reads `rooms/*`, `verifiedMembers`, or `userRooms`. The app never stores tokens for automatic reconnection (Proposed). | CP-06 | Code structure, review |
| R10 | No `onDisconnect` or presence logic touches `copilotSessions/{s}/meta`; only leave, remove, or end release the slot. | CP-08 | Data design |

## Happy-path sequence

One Co-Pilot session covering all eight requirements: creation, a contested scan, mirrored navigation, a driver-approved change, a network drop, removal, and reconnection with a fresh QR.

```mermaid
sequenceDiagram
    actor D as Driver
    participant DA as Driver app
    participant DN as Driver Navigation SDK
    participant Fn as Cloud Functions
    participant DB as RTDB with Rules
    participant CA as Co-pilot app
    participant XA as Second scanner app
    Note over D,DB: CP-01 and CP-07 start a separate session from Solo Mode
    D->>DA: Share with Co-Pilot (Solo navigation running)
    DA->>Fn: createCopilotSession()
    Fn->>DB: meta (driverUid, openSlot, tokenVersion 1), joinToken T1
    Fn-->>DA: sessionId, T1
    DA->>DA: render QR(sessionId, T1)
    DA->>DB: copilotSessions/s/route (destination, stops, version 1)
    Note over CA,XA: CP-02 one slot, concurrent scans
    CA->>Fn: joinCopilot(s, T1) after scanning
    XA->>Fn: joinCopilot(s, T1) same QR
    Fn->>DB: Txn: token matches, slot empty, not ended
    DB-->>Fn: commit for co-pilot: copilotUid set, occupied, token cleared
    Fn-->>CA: joined
    Fn-->>XA: SLOT_OCCUPIED
    XA->>Fn: joinCopilot(s, T1) from a screenshot later
    Fn-->>XA: TOKEN_INVALID
    DB-->>DA: occupied, hide QR, show co-pilot name
    Note over DA,CA: CP-03 same navigation on both phones
    DB-->>CA: route mirror (co-pilot read allowed)
    CA->>CA: draw route and destination on SDK map, no guidance
    Note over CA,DN: CP-04 co-pilot proposes, driver taps Approve
    CA->>Fn: proposeCopilotChange(s, add stop)
    Fn->>DB: proposals/p pending, older pending superseded
    DB-->>DA: proposal card: Approve, Decline
    alt driver taps Approve
        DA->>Fn: approveCopilotChange(s, p, approve)
        Fn->>DB: proposals/p approved
        DA->>DN: set destinations with new stop
        DA->>DB: route mirror version 2
        DB-->>CA: updated route
    else driver declines or ignores
        DA->>Fn: approveCopilotChange(s, p, decline)
        Fn->>DB: proposals/p declined, navigation unchanged
    end
    Note over CA,DB: CP-08 a network drop keeps the slot
    CA--xDB: connection lost
    CA->>DB: reconnect
    DB-->>CA: copilotUid still me, latest route
    Note over D,CA: CP-05 removal, leave, or end revokes access
    alt driver removes
        D->>DA: Remove co-pilot
        DA->>Fn: removeCopilot(s)
        Fn->>DB: Txn clear copilotUid, openSlot, new token T2, tokenVersion 2
    else co-pilot leaves
        CA->>Fn: leaveCopilot(s)
        Fn->>DB: Txn clear copilotUid, openSlot, new token T2, tokenVersion 2
    else driver ends session
        DA->>Fn: endCopilot(s)
        Fn->>DB: status ended, clear copilotUid and token
    end
    CA->>Fn: proposeCopilotChange(s, change) old command
    Fn-->>CA: NOT_COPILOT
    CA->>DB: read route
    DB-->>CA: PERMISSION_DENIED
    Note over DA,CA: CP-06 a new connection needs the new QR
    CA->>Fn: joinCopilot(s, T1) remembered token
    Fn-->>CA: TOKEN_INVALID (convoy membership not consulted)
    DA->>Fn: getCopilotJoinToken(s) after tokenVersion change
    Fn-->>DA: T2, show new QR
    CA->>Fn: joinCopilot(s, T2) after scanning again
    Fn->>DB: Txn claim slot
```

## Requirement-focused system architecture

Whole Co-Pilot slice: its own RTDB root (no link to rooms), a backend-only token, a driver-owned route mirror, and backend-recorded proposals applied on the driver's phone.

```mermaid
flowchart LR
    subgraph Driver["Driver device"]
        Solo["Solo navigation screen"]
        QR["QR generator: ZXing core"]
        Card["Approve or Decline card: single tap"]
        DN["Navigation SDK: guidance"]
        Mirror["CopilotRepository: route mirror writer"]
    end
    subgraph Copilot["Co-pilot device"]
        Scan["Google Code Scanner"]
        CPUI["Co-pilot screen: search, propose, leave"]
        CN["Navigation SDK map: no guidance"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Sess["Cloud Functions: createCopilotSession, getCopilotJoinToken, joinCopilot"]
        Props["Cloud Functions: proposeCopilotChange, approveCopilotChange"]
        Rev["Cloud Functions: leaveCopilot, removeCopilot, endCopilot"]
        Rules["Security Rules: driver and current co-pilot only"]
        Meta[("RTDB: copilotSessions/s/meta (driverUid, copilotUid, status, tokenVersion)")]
        Tok[("RTDB: copilotSessions/s/joinToken (no client read)")]
        PropDB[("RTDB: copilotSessions/s/proposals")]
        RouteDB[("RTDB: copilotSessions/s/route")]
        Rooms[("RTDB: rooms (not used for Co-Pilot auth)")]
    end
    Solo -->|"create session"| Sess
    Sess -->|"issue token"| Tok
    Sess -->|"session state"| Meta
    Sess -->|"sessionId, token"| QR
    QR -.->|"QR shown in the car"| Scan
    Scan -->|"joinCopilot(sessionId, token)"| Sess
    Tok -->|"compare and clear in txn"| Sess
    DN -->|"route changes"| Mirror
    Mirror -->|"driver-only write"| Rules
    Rules -->|"valid write"| RouteDB
    RouteDB -->|"mirror listener"| CN
    CPUI -->|"proposal"| Props
    Props -->|"pending, approved, declined"| PropDB
    PropDB -->|"proposal shown"| Card
    Card -->|"approve or decline"| Props
    Card -->|"apply after approval"| DN
    CPUI -->|"leave"| Rev
    Card -->|"remove or end"| Rev
    Rev -->|"clear copilotUid, reissue token"| Meta
    Meta -->|"current copilotUid"| Rules
    Rooms -.->|"never read"| Sess
```

## State and data

| Entity | Path | Key fields | Writer | Lifecycle | Requirement |
| --- | --- | --- | --- | --- | --- |
| COPILOT_SESSION | `copilotSessions/{s}/meta` | `driverUid`, `copilotUid?`, `status` (`openSlot`, `occupied`, `ended`), `tokenVersion`, `createdAt` | Cloud Functions | Open Slot <-> Occupied -> Ended; retention after end TBD (U-04) | CP-01, 02, 05, 08 |
| JOIN_TOKEN | `copilotSessions/{s}/joinToken` | random token | Cloud Functions | Issued at create; cleared on claim; reissued on leave/remove; cleared on end | CP-07 |
| COPILOT_PROPOSAL | `copilotSessions/{s}/proposals/{p}` | `proposerUid`, `change`, `status` (`pending`, `approved`, `declined`, `superseded`), `decidedAt?` | Cloud Functions | Session lifetime | CP-04 |
| COPILOT_ROUTE | `copilotSessions/{s}/route` | `destination`, `stops[]`, `version`, `updatedAt`, `polyline?` | Driver app | Mirror of driver device state | CP-03 |
| Driver guidance | Driver device | Navigation SDK session | Driver | Device-local (source of truth for actual navigation) | CP-03, 04 |

State machine (PRD §8): Open Slot -> Occupied (claim) -> Open Slot (leave/remove, new token) -> Ended (end). Each free slot has exactly one valid token. Co-Pilot data is never linked to convoy rooms. Entity detail: [03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Create retried after timeout | CP-01 | Client request ID returns the same session (Proposed) | One session |
| Backend unavailable | CP-01 | Co-Pilot unavailable; Solo navigation unaffected | Solo only |
| Driver app restarts | CP-01, 07 | Re-attach to own session; fetch token via `getCopilotJoinToken` | Session unchanged |
| Concurrent scans | CP-02 | One transaction wins; other `SLOT_OCCUPIED` or `TOKEN_INVALID` | One co-pilot |
| Screenshot of used QR | CP-07 | `TOKEN_INVALID` | Unchanged |
| Unclaimed token photographed by a stranger | CP-07 | First valid claim wins; driver can remove | Driver-controlled |
| Camera permission denied | CP-02 | Explain; manual entry not specified | Unchanged |
| SDK cannot expose polyline | CP-03 | Co-pilot previews to the same waypoints (S1) | Driver mirror |
| Driver offline | CP-03 | Mirror stale, shown with its age (Proposed) | Last mirror |
| Approve retried | CP-04 | `PROPOSAL_NOT_PENDING`, no double apply | Approved once |
| Driver app crashes after approval, before applying | CP-04 | On restart applies approved proposals newer than mirror version (Proposed) | Approved proposal |
| Co-pilot tries to approve / non-driver removes | CP-04, 05 | `NOT_DRIVER` | Unchanged |
| Removed co-pilot sends old command | CP-05 | `NOT_COPILOT`; reads denied | Revoked |
| Leave/remove/end retried | CP-05 | Idempotent | Current state |
| Remembered token or convoy membership used to reconnect | CP-06 | `TOKEN_INVALID`; new scan required | Unchanged |
| Session ended | CP-06, 07 | `SESSION_ENDED`; driver starts a new session | Ended |
| Network drop | CP-08 | Nothing changes; resume on reconnect | Slot kept |
| Driver removes during the co-pilot's outage | CP-05, 08 | On reconnect reads denied, "access ended" | Revoked |

## Interfaces and contracts

| Command / interface | Caller | Checks | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| `createCopilotSession()` | Signed-in driver | Solo Mode | — | CP-01, 07 |
| `getCopilotJoinToken(s)` *(Proposed, not in Stack)* | Driver | `driverUid == auth.uid`, status openSlot | `NOT_DRIVER`, `SESSION_ENDED` | CP-06, 07 |
| `joinCopilot(s, token)` | Scanner | Token match, slot empty, not ended (one txn) | `TOKEN_INVALID`, `SLOT_OCCUPIED`, `SESSION_ENDED` | CP-02, 06, 07 |
| Driver write `copilotSessions/{s}/route` | Driver | Rules: driver only | `PERMISSION_DENIED` | CP-03 |
| `proposeCopilotChange(s, change)` | Current co-pilot | `copilotUid == auth.uid` | `NOT_COPILOT`, `SESSION_ENDED` | CP-04 |
| `approveCopilotChange(s, p, approve or decline)` | Driver (tap) | `driverUid == auth.uid`, pending | `NOT_DRIVER`, `PROPOSAL_NOT_PENDING` | CP-04 |
| `leaveCopilot(s)` / `removeCopilot(s)` / `endCopilot(s)` | Co-pilot / driver / driver | Role checks; idempotent | `NOT_COPILOT`, `NOT_DRIVER` | CP-05 |
| Google Code Scanner, ZXing core | Apps | — | — | CP-01, 02 |

Full contracts: [04 §6 Co-Pilot](../../04-interfaces-and-command-contracts.md#6-co-pilot), [04 §12 client access](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| CP-01 | AT-14 | Rules: `joinToken` unreadable; session unrelated to rooms; device: QR legible on device matrix |
| CP-02 | AT-14 | Emulator: parallel `joinCopilot` -> one `copilotUid`; device: two phones scan at once |
| CP-03 | AT-14 | Rules: co-pilot cannot write mirror, outsiders cannot read; device (S1): mirror rendering |
| CP-04 | AT-15; supporting AT-27 | Emulator: co-pilot and third-party approve rejected, supersede works; device: driver tap required |
| CP-05 | AT-16; supporting AT-27 | Rules + emulator: former co-pilot read and command denied after each path |
| CP-06 | AT-16 | Emulator: removed user with convoy verification fails with old token, succeeds with new; code review: no room guards imported |
| CP-07 | AT-36 | Rules: token unreadable by everyone; unit: token entropy; emulator: used token fails, fresh token after leave |
| CP-08 | AT-36 | Emulator: disconnect leaves `copilotUid` unchanged; device: airplane mode for several minutes |

## Open questions and feasibility gates

- **S1**: whether the Navigation SDK exposes the active route polyline and supports a map without guidance on the co-pilot phone ([08](../../08-integrations-and-feasibility-gates.md)).
- [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns) session retention and abandoned-session cleanup.
- [U-17](../../09-decisions-and-open-questions.md#newly-identified-unknowns) driver Decline and supersede semantics.
- [U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns) how the driver obtains a reissued token (`getCopilotJoinToken`).
- Manual code entry when the camera is unavailable: not specified.
