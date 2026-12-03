# Co-Pilot — combined design

| Field | Value |
| --- | --- |
| Domain | Co-Pilot (§6.5 of JalanTerus-PRD.md) |
| Requirements | CP-01 to CP-08 (8) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/CP-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [CP-01 — Start Co-Pilot from Solo Mode as a separate session](#cp-01--start-co-pilot-from-solo-mode-as-a-separate-session)
- [CP-02 — QR grants access to the single co-pilot slot](#cp-02--qr-grants-access-to-the-single-co-pilot-slot)
- [CP-03 — Driver and co-pilot see the same navigation](#cp-03--driver-and-co-pilot-see-the-same-navigation)
- [CP-04 — Co-pilot proposes; driver taps Approve before it applies](#cp-04--co-pilot-proposes-driver-taps-approve-before-it-applies)
- [CP-05 — Leave, remove, or end ends access](#cp-05--leave-remove-or-end-ends-access)
- [CP-06 — Every new connection requires a fresh QR scan](#cp-06--every-new-connection-requires-a-fresh-qr-scan)
- [CP-07 — Single-use QR join token](#cp-07--single-use-qr-join-token)
- [CP-08 — Network interruption does not release the slot](#cp-08--network-interruption-does-not-release-the-slot)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## CP-01 — Start Co-Pilot from Solo Mode as a separate session


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-01 |
| Category | Co-Pilot |
| PRD source | §6.5; rule 9 in §5.1; journey §7.5 |
| Requirement text | "Start Co-Pilot from Solo Mode as a separate session intended for two people in the same vehicle." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** a passenger helps navigate without taking the driver's phone.
- **Actors:** driver, Cloud Functions.
- **Trigger:** driver taps Share with Co-Pilot during Solo Mode.
- **Preconditions:** driver signed in ([ROOM-11](../Convoy%20room%20entry%20and%20membership/ROOM-11.md)); Solo navigation screen open ([NAV-01](../Navigation/NAV-01.md)).
- **Postconditions:** Co-Pilot session in `openSlot` with a backend-only join token; QR shown; driver's navigation mirrored to `copilotSessions/{s}/route`.
- **Out of scope:** any link to convoy rooms; more than one passenger (PRD §4.2).

### Rules and authorization

- Any signed-in user in Solo Mode can create a session and becomes its driver.
- The session has no `roomId`; convoy roles grant nothing here (PRD §5.2). Co-Pilot is offered only from Solo Mode (**Assumption** from the PRD wording).
- Join token stored only at `copilotSessions/{s}/joinToken` (client-unreadable); returned once to the driver in the command response; later reissues fetched with `getCopilotJoinToken` ([U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- QR payload = `sessionId` + token; rendered on the driver's phone (ZXing core, Stack §10).

### Happy-path sequence

Driver opens a session and shows the QR.

```mermaid
sequenceDiagram
    actor D as Driver
    participant DA as Driver app
    participant Fn as Cloud Functions
    participant DB as RTDB
    D->>DA: Share with Co-Pilot (in Solo navigation)
    DA->>Fn: createCopilotSession()
    Fn->>Fn: requireAuth, generate random join token
    Fn->>DB: copilotSessions/s/meta (driverUid, openSlot, tokenVersion 1), joinToken
    Fn-->>DA: sessionId, joinToken
    DA->>DA: render QR(sessionId, joinToken)
    DA->>DB: copilotSessions/s/route (destination, stops, version)
    DB-->>DA: meta listener: openSlot
    alt create fails
        Fn-->>DA: error
        DA-->>D: Co-Pilot unavailable, solo navigation continues
    end
```

### Requirement-focused system architecture

Session lives in its own RTDB root, separate from rooms.

```mermaid
flowchart LR
    subgraph Device["Driver device"]
        Solo["Solo navigation screen"]
        QR["QR generator: ZXing core"]
    end
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createCopilotSession"]
        Meta[("RTDB: copilotSessions/s/meta")]
        Tok[("RTDB: copilotSessions/s/joinToken (no client read)")]
        Route[("RTDB: copilotSessions/s/route")]
        Rooms[("RTDB: rooms (unrelated)")]
    end
    Solo -->|"createCopilotSession"| Create
    Create -->|"driverUid, openSlot"| Meta
    Create -->|"random token"| Tok
    Create -->|"sessionId, token"| QR
    Solo -->|"driver route mirror"| Route
    Rooms -.->|"no link"| Meta
```

### State and data

- COPILOT_SESSION: [*] -> Open Slot; JOIN_TOKEN created; COPILOT_ROUTE written by driver ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)). Retention after end **TBD** ([U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Create retried | Client request ID returns the same session (Proposed) |
| Driver app restarts | Driver re-attaches to own session via `meta`; token via `getCopilotJoinToken` |
| Backend unavailable | Solo navigation unaffected (PRD §11 failure isolation) |
| Driver abandons without ending | Cleanup policy **TBD** ([U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |

### Interfaces and contracts

- `createCopilotSession`, `getCopilotJoinToken` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)); driver route write ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-14** (direct, with CP-02/03): one of two concurrent joins gets the slot; both devices show the same navigation.
- Rules: `joinToken` unreadable by the driver and others; session unrelated to room membership.
- Device: QR renders legibly on the device matrix.

### Open questions and feasibility gates

- [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns) retention; [U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns) token retrieval.

---

## CP-02 — QR grants access to the single co-pilot slot


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-02 |
| Category | Co-Pilot |
| PRD source | §6.5; rule 9 in §5.1; §13 |
| Requirement text | "Grant access through the session QR code. At most one co-pilot may hold the passenger slot. Hide the QR code or reject further joining while occupied." |
| Status | **Confirmed.** Token semantics per [CP-07](#cp-07--single-use-qr-join-token) (Adopted default). |

### Purpose and scope

- **User need:** one passenger connects by scanning; nobody else can.
- **Actors:** co-pilot candidate(s), driver, Cloud Functions.
- **Trigger:** passenger scans the driver's QR with Google Code Scanner.
- **Preconditions:** session `openSlot` with a valid token; passenger signed in.
- **Postconditions:** exactly one `copilotUid`; status `occupied`; token cleared; QR hidden on the driver's screen.
- **Out of scope:** multiple co-pilots (PRD §4.2).

### Rules and authorization

- `joinCopilot` runs one transaction on `copilotSessions/{s}`: token matches AND `copilotUid` empty AND status not ended -> set `copilotUid = auth.uid`, status occupied, clear token.
- Both "hide the QR" (UI) **and** "reject further joining" (backend) apply; UI hiding is not enforcement.
- Convoy membership is never consulted ([CP-06](#cp-06--every-new-connection-requires-a-fresh-qr-scan)).
- A retry by the uid that already holds the slot returns success.

### Happy-path sequence

Two passengers scan at once; one wins the slot.

```mermaid
sequenceDiagram
    participant P1 as Passenger 1 app
    participant P2 as Passenger 2 app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant DA as Driver app
    P1->>P1: Code Scanner reads sessionId, token
    P2->>P2: Code Scanner reads same QR
    P1->>Fn: joinCopilot(sessionId, token)
    P2->>Fn: joinCopilot(sessionId, token)
    Fn->>DB: Txn: token matches, slot empty, not ended
    DB-->>Fn: commit for P1, set copilotUid P1, occupied, token cleared
    Fn-->>P1: joined
    Fn->>DB: Txn for P2: token cleared, slot occupied
    Fn-->>P2: failed-precondition SLOT_OCCUPIED
    DB-->>DA: meta occupied, hide QR, show co-pilot name
```

### Requirement-focused system architecture

The slot claim is a single transaction over meta and token.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        Scan["Co-pilot app: Google Code Scanner"]
        DA["Driver app: QR panel"]
    end
    subgraph GCP["Trusted backend"]
        Join["Cloud Functions: joinCopilot"]
        Node[("RTDB: copilotSessions/s: meta + joinToken")]
    end
    Scan -->|"sessionId, token"| Join
    Join -->|"claim txn"| Node
    Node -->|"joined or SLOT_OCCUPIED"| Join
    Join -->|"result"| Scan
    Node -->|"status occupied: hide QR"| DA
```

### State and data

- COPILOT_SESSION: Open Slot -> Occupied; JOIN_TOKEN cleared ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Concurrent scans | One wins; other `SLOT_OCCUPIED` or `TOKEN_INVALID` |
| Screenshot of used QR | `TOKEN_INVALID` ([CP-07](#cp-07--single-use-qr-join-token)) |
| Session ended | `SESSION_ENDED` |
| Camera permission denied | Explain; manual entry not specified |
| Network drop after joining | Slot kept ([CP-08](#cp-08--network-interruption-does-not-release-the-slot)) |

### Interfaces and contracts

- `joinCopilot` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)); Google Code Scanner (I-17).

### Acceptance and test traceability

- **AT-14** (direct): exactly one of two concurrent QR joins receives the slot.
- Emulator: parallel `joinCopilot` calls -> one `copilotUid`.
- Device: two phones scan simultaneously.

### Open questions and feasibility gates

None identified from the source documents.

---

## CP-03 — Driver and co-pilot see the same navigation


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-03 |
| Category | Co-Pilot |
| PRD source | §6.5 |
| Requirement text | "Show the driver and co-pilot the same active navigation map, route, and destination." |
| Status | **Confirmed.** Co-pilot map without guidance depends on **Feasibility gate S1**. |

### Purpose and scope

- **User need:** the passenger sees what the driver is following.
- **Actors:** driver app (source of truth for navigation), co-pilot app, RTDB.
- **Trigger:** driver's navigation starts or changes.
- **Preconditions:** session occupied; co-pilot is the current `copilotUid`.
- **Postconditions:** co-pilot map shows the driver's destination, stops, and route.
- **Out of scope:** the co-pilot controlling navigation directly.

### Rules and authorization

- `copilotSessions/{s}/route` is written only by the driver (`auth.uid == meta.driverUid`) and read only by driver and current co-pilot.
- Mirror content (**Proposed**): `destination`, `stops[]`, `version`, `updatedAt`, plus an encoded route polyline if the Navigation SDK exposes the active route (verify in S1). Otherwise the co-pilot app previews a route to the same destination and stops.
- The co-pilot map uses the Navigation SDK's map without starting guidance (Stack §8, S1). Both phones are in the same vehicle, so the co-pilot's own position marker approximates the vehicle (**Assumption**); no driver location sharing is required.

### Happy-path sequence

Driver navigation is mirrored to the co-pilot's map.

```mermaid
sequenceDiagram
    participant DN as Driver Navigation SDK
    participant DA as Driver app
    participant DB as RTDB with Rules
    participant CA as Co-pilot app
    participant CN as Co-pilot Navigation SDK map
    DN-->>DA: active destination, stops, route changed
    DA->>DB: set copilotSessions/s/route (destination, stops, polyline?, version+1)
    DB-->>CA: route listener (co-pilot read allowed)
    CA->>CN: draw route and destination, no guidance
    alt removed or former co-pilot reads
        CA->>DB: read copilotSessions/s/route
        DB-->>CA: PERMISSION_DENIED
    end
```

### Requirement-focused system architecture

Driver-owned mirror read by the current co-pilot only.

```mermaid
flowchart LR
    subgraph Driver["Driver device"]
        DN["Navigation SDK: guidance"]
        DA["CopilotRepository: mirror writer"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Rules: write driver, read driver and copilotUid"]
        Route[("RTDB: copilotSessions/s/route")]
    end
    subgraph Copilot["Co-pilot device"]
        CA["Co-pilot screen"]
        CN["Navigation SDK map: no guidance"]
    end
    DN -->|"route change events"| DA
    DA -->|"route mirror write"| Rules
    Rules -->|"valid write"| Route
    Route -->|"listener"| CA
    CA -->|"draw route"| CN
```

### State and data

- COPILOT_ROUTE (mirror of driver device state; driver is source) ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Co-pilot offline | Shows last mirror; refreshes on reconnect; slot kept ([CP-08](#cp-08--network-interruption-does-not-release-the-slot)) |
| Driver offline | Mirror stale; co-pilot sees "driver offline" from mirror age (Proposed) |
| SDK cannot expose polyline | Co-pilot previews to the same waypoints (S1) |

### Interfaces and contracts

- Driver direct write and read Rules ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-14** (direct): both connected devices show the same navigation.
- Rules: co-pilot cannot write the mirror; non-members cannot read it.
- Device (S1): mirror and map rendering on two phones.

### Open questions and feasibility gates

- S1 polyline access and map without guidance.

---

## CP-04 — Co-pilot proposes; driver taps Approve before it applies


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-04 |
| Category | Co-Pilot |
| PRD source | §6.5; rule 9 in §5.1; journey §7.5 |
| Requirement text | "Let the co-pilot propose destination or stop changes. Apply them only after the driver taps Approve; otherwise retain the current navigation." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** the passenger searches and suggests; the driver stays in control.
- **Actors:** co-pilot, driver, Cloud Functions, driver's Navigation SDK.
- **Trigger:** co-pilot sends a proposal.
- **Preconditions:** session occupied; caller is the current co-pilot.
- **Postconditions:** approved -> driver navigation updated and mirror version incremented; otherwise navigation unchanged.
- **Out of scope:** voting (Co-Pilot is not a convoy); voice approval ([UX-03](../Non-voice%20interaction/UX-03.md)).

### Rules and authorization

- `proposeCopilotChange` requires `copilotUid == auth.uid`; a new proposal supersedes an older pending one (**Proposed**, [U-17](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- `approveCopilotChange(decision)` requires `driverUid == auth.uid` and a pending proposal; `decline` is **Proposed**.
- Approval must come from an explicit driver tap on a large single-tap control (UX-03, UX-04); no auto-apply, no voice approval.
- After backend approval, the driver app applies the change to its Navigation SDK and writes the route mirror ([CP-03](#cp-03--driver-and-co-pilot-see-the-same-navigation)).

### Happy-path sequence

Co-pilot proposes a stop; driver approves; navigation updates on both phones.

```mermaid
sequenceDiagram
    actor C as Co-pilot
    participant CA as Co-pilot app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant DA as Driver app
    participant DN as Driver Navigation SDK
    C->>CA: search place, Propose as stop
    CA->>Fn: proposeCopilotChange(sessionId, change)
    Fn->>Fn: copilotUid equals auth.uid
    Fn->>DB: proposals/p pending (supersede older pending)
    DB-->>DA: proposal card with Approve and Decline
    alt driver taps Approve
        DA->>Fn: approveCopilotChange(sessionId, p, approve)
        Fn->>Fn: driverUid equals auth.uid, p pending
        Fn->>DB: proposals/p approved
        DA->>DN: set destinations with new stop
        DA->>DB: copilotSessions/s/route version+1
        DB-->>CA: updated route
    else driver declines or ignores
        DA->>Fn: approveCopilotChange(sessionId, p, decline)
        Fn->>DB: proposals/p declined
        Note over DN: navigation unchanged
    end
```

### Requirement-focused system architecture

Proposal record in the backend; application on the driver's device after the tap.

```mermaid
flowchart LR
    subgraph Copilot["Co-pilot device"]
        CA["Search and propose"]
    end
    subgraph GCP["Trusted backend"]
        Prop["Cloud Functions: proposeCopilotChange"]
        Appr["Cloud Functions: approveCopilotChange"]
        Props[("RTDB: copilotSessions/s/proposals")]
        Route[("RTDB: copilotSessions/s/route")]
    end
    subgraph Driver["Driver device"]
        Card["Approve card: single tap"]
        DN["Navigation SDK"]
    end
    CA -->|"change"| Prop
    Prop -->|"pending proposal"| Props
    Props -->|"proposal shown"| Card
    Card -->|"approve or decline"| Appr
    Appr -->|"status"| Props
    Card -->|"apply after approved"| DN
    Card -->|"mirror update"| Route
```

### State and data

- COPILOT_PROPOSAL: pending -> approved | declined | superseded; COPILOT_ROUTE version ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Approve retried | Already approved -> `PROPOSAL_NOT_PENDING`, no double apply |
| Driver app crashes after approval before applying | On restart the app applies approved-but-unapplied proposal newer than mirror version (Proposed) |
| Removed co-pilot proposes | `NOT_COPILOT` ([CP-05](#cp-05--leave-remove-or-end-ends-access)) |
| Co-pilot tries to approve | `NOT_DRIVER` |
| Place unresolvable | Error to co-pilot; nothing pending |

### Interfaces and contracts

- `proposeCopilotChange`, `approveCopilotChange` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-15** (direct): a co-pilot proposal does not change the route until the driver taps Approve; other roles cannot substitute.
- *AT-27* (supporting): removed Co-Pilot access cannot send changes.
- Emulator: co-pilot and third-party approve attempts rejected; supersede behaviour.
- Device: driver tap required; no auto-apply.

### Open questions and feasibility gates

- [U-17](../../09-decisions-and-open-questions.md#newly-identified-unknowns) decline and supersede.

---

## CP-05 — Leave, remove, or end ends access


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-05 |
| Category | Co-Pilot |
| PRD source | §6.5; journey §7.5 step 5 |
| Requirement text | "Let the co-pilot leave voluntarily and the driver remove them or end the session at any time. End their access on departure, removal, or session termination." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** either side can end the arrangement; access stops immediately.
- **Actors:** co-pilot (leave own), driver (remove, end), Cloud Functions.
- **Trigger:** Leave, Remove, or End Session tap.
- **Preconditions:** session exists.
- **Postconditions:** `copilotUid` cleared; former co-pilot loses read access and command authority. Leave/remove -> `openSlot` with a new token ([CP-07](#cp-07--single-use-qr-join-token)); end -> `ended`, token cleared.
- **Out of scope:** convoy room membership (unaffected).

### Rules and authorization

- `leaveCopilot`: caller must be current `copilotUid`. `removeCopilot`, `endCopilot`: caller must be `driverUid`.
- Rules derive read access from `meta.copilotUid`; clearing it revokes reads.
- Every co-pilot command re-checks `copilotUid == auth.uid`, so old commands from a removed co-pilot fail (Stack §10).
- All three commands are idempotent. Driver controls are single-tap ([UX-04](../Non-voice%20interaction/UX-04.md)).

### Happy-path sequence

Driver removes the co-pilot; the former co-pilot's next command and read fail.

```mermaid
sequenceDiagram
    actor D as Driver
    participant DA as Driver app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant CA as Former co-pilot app
    alt driver removes
        D->>DA: Remove co-pilot
        DA->>Fn: removeCopilot(sessionId)
        Fn->>DB: Txn: clear copilotUid, openSlot, new joinToken, tokenVersion+1
    else co-pilot leaves
        CA->>Fn: leaveCopilot(sessionId)
        Fn->>DB: Txn: clear copilotUid, openSlot, new joinToken, tokenVersion+1
    else driver ends session
        DA->>Fn: endCopilot(sessionId)
        Fn->>DB: status ended, clear copilotUid and joinToken
    end
    CA->>Fn: proposeCopilotChange(sessionId, change)
    Fn-->>CA: permission-denied NOT_COPILOT
    CA->>DB: read copilotSessions/s/route
    DB-->>CA: PERMISSION_DENIED
```

### Requirement-focused system architecture

Three revocation commands converge on clearing `copilotUid`, which Rules and guards both read.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        DA["Driver app: Remove, End"]
        CA["Co-pilot app: Leave"]
    end
    subgraph GCP["Trusted backend"]
        Rev["Cloud Functions: leaveCopilot, removeCopilot, endCopilot"]
        Meta[("RTDB: copilotSessions/s/meta.copilotUid")]
        Tok[("RTDB: joinToken")]
        Rules["Rules and requireCopilot guard"]
    end
    DA -->|"remove or end"| Rev
    CA -->|"leave"| Rev
    Rev -->|"clear copilotUid, status"| Meta
    Rev -->|"reissue or clear token"| Tok
    Meta -->|"current copilotUid"| Rules
    Rules -.->|"deny former co-pilot"| CA
```

### State and data

- COPILOT_SESSION: Occupied -> Open Slot (leave/remove) or -> Ended (end); JOIN_TOKEN reissued or cleared ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Command retried | Idempotent; returns current state |
| Former co-pilot offline | Access already revoked server-side; app learns on reconnect |
| Network drop (no command) | Nothing changes ([CP-08](#cp-08--network-interruption-does-not-release-the-slot)) |
| Non-driver tries remove/end | `NOT_DRIVER` |

### Interfaces and contracts

- `leaveCopilot`, `removeCopilot`, `endCopilot` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-16** (direct): voluntary exit, driver removal, and session termination revoke access.
- *AT-27* (supporting): removed Co-Pilot access cannot be used.
- Rules + emulator: former co-pilot read and command denied after each path.

### Open questions and feasibility gates

- Session retention after end [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

---

## CP-06 — Every new connection requires a fresh QR scan


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-06 |
| Category | Co-Pilot |
| PRD source | §6.5; rule 10 in §5.1 |
| Requirement text | "Require scanning the QR again for every new connection after departure or removal. Remembered convoy membership is not an alternative authorization method." |
| Status | **Confirmed.** This is an **authorization constraint**; the design shows the only path to access. |

### Purpose and scope

- **User need:** the driver always knows who is connected; no silent reconnection.
- **Actors:** former or prospective co-pilot, Cloud Functions.
- **Trigger:** a former co-pilot wants to reconnect.
- **Preconditions:** session not ended; slot free.
- **Postconditions:** access only after scanning the current QR (new token).
- **Out of scope:** convoy membership checks (never used).

### Rules and authorization

- `joinCopilot` is the only command that sets `copilotUid`; it requires the current token.
- No code path reads `rooms/*`, `verifiedMembers`, or `userRooms` to authorize Co-Pilot access.
- The previous token was cleared at claim and a new one generated at leave/removal ([CP-07](#cp-07--single-use-qr-join-token)), so a remembered QR fails.
- The app never stores the token for automatic reconnection (Proposed).

### Happy-path sequence

Former co-pilot tries to reconnect with remembered credentials, then scans the new QR.

```mermaid
sequenceDiagram
    participant CA as Former co-pilot app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant DA as Driver app
    Note over CA: was removed earlier, also verified in a convoy room
    CA->>Fn: joinCopilot(sessionId, old token)
    Fn->>DB: Txn: token mismatch
    Fn-->>CA: failed-precondition TOKEN_INVALID
    Note over Fn: convoy membership is not consulted
    DA->>Fn: getCopilotJoinToken(sessionId)
    Fn-->>DA: current token
    DA->>DA: show new QR
    CA->>Fn: joinCopilot(sessionId, new token) after scanning
    Fn->>DB: Txn: match, slot empty, set copilotUid, clear token
    Fn-->>CA: joined
```

### Requirement-focused system architecture

Only the token path reaches the slot; convoy data is outside the decision.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        CA["Co-pilot app: scanner"]
        DA["Driver app: current QR"]
    end
    subgraph GCP["Trusted backend"]
        Join["Cloud Functions: joinCopilot"]
        Tok[("RTDB: copilotSessions/s/joinToken")]
        Meta[("RTDB: copilotSessions/s/meta")]
        Rooms[("RTDB: rooms, verifiedMembers")]
    end
    DA -->|"QR with current token"| CA
    CA -->|"sessionId, token"| Join
    Tok -->|"token compare"| Join
    Join -->|"set copilotUid"| Meta
    Rooms -.->|"never read for Co-Pilot auth"| Join
```

### State and data

- JOIN_TOKEN (current only); COPILOT_SESSION `copilotUid` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Old QR screenshot | `TOKEN_INVALID` |
| Slot taken by someone else | `SLOT_OCCUPIED` |
| Session ended | `SESSION_ENDED`; driver starts a new session |

### Interfaces and contracts

- `joinCopilot`, `getCopilotJoinToken` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-16** (direct): a former co-pilot must scan again; remembered room membership does not reconnect them.
- Emulator: removed user with convoy verification -> `TOKEN_INVALID` with old token; success with new token.
- Code review: no Co-Pilot handler imports room membership guards.

### Open questions and feasibility gates

- [U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns) driver token retrieval.

---

## CP-07 — Single-use QR join token


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-07 |
| Category | Co-Pilot |
| PRD source | §6.5; §13; §16 D-08 |
| Requirement text | "Each QR encodes a single-use join token that the backend validates and claims atomically. A new token is issued whenever the slot becomes free. All tokens become invalid when the session ends. A screenshot of a used token cannot claim the slot." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** a QR cannot be reused by anyone after it has been claimed.
- **Actors:** Cloud Functions (issuer and validator), driver, scanners.
- **Trigger:** session creation, claim, leave/removal, end.
- **Preconditions:** none beyond session existence.
- **Postconditions:** at most one valid token exists at any time, and only while the slot is free.
- **Out of scope:** token rotation while the slot is free and unclaimed (not specified).

### Rules and authorization

- Token: cryptographically random, at least 128 bits (Proposed); stored only at `copilotSessions/{s}/joinToken` with no client read.
- Lifecycle: issued at create; cleared on claim (same transaction); reissued on leave/removal with `tokenVersion + 1`; cleared on end.
- Driver obtains the current token from the create response or `getCopilotJoinToken` (**Proposed**, [U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); the driver app watches `tokenVersion` to refresh the QR.
- Validation compares the scanned token with the stored token inside the claim transaction.

### Happy-path sequence

Token lifecycle across claim, leave, reissue, and end.

```mermaid
sequenceDiagram
    participant DA as Driver app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant C1 as Co-pilot 1 app
    participant X as Screenshot holder app
    DA->>Fn: createCopilotSession()
    Fn->>DB: joinToken T1, tokenVersion 1
    C1->>Fn: joinCopilot(s, T1)
    Fn->>DB: Txn: match, claim, clear token
    X->>Fn: joinCopilot(s, T1) from screenshot
    Fn-->>X: failed-precondition TOKEN_INVALID
    C1->>Fn: leaveCopilot(s)
    Fn->>DB: clear copilotUid, joinToken T2, tokenVersion 2
    DB-->>DA: tokenVersion 2
    DA->>Fn: getCopilotJoinToken(s)
    Fn-->>DA: T2, show new QR
    DA->>Fn: endCopilot(s)
    Fn->>DB: status ended, clear token
    X->>Fn: joinCopilot(s, T2)
    Fn-->>X: failed-precondition SESSION_ENDED
```

### Requirement-focused system architecture

Token never leaves the backend except to the driver through an authorized command.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        DA["Driver app: QR display"]
        Scan["Scanner apps"]
    end
    subgraph GCP["Trusted backend"]
        Issue["Cloud Functions: create, leave, remove, end"]
        Get["Cloud Functions: getCopilotJoinToken (driver)"]
        Claim["Cloud Functions: joinCopilot"]
        Tok[("RTDB: joinToken, deny all clients")]
        Meta[("RTDB: meta.tokenVersion")]
    end
    Issue -->|"issue, reissue, clear"| Tok
    Issue -->|"tokenVersion"| Meta
    Meta -->|"version changed"| DA
    DA -->|"request token"| Get
    Tok -->|"current token"| Get
    Get -->|"token for QR"| DA
    Scan -->|"scanned token"| Claim
    Tok -->|"compare and clear"| Claim
```

### State and data

- JOIN_TOKEN, COPILOT_SESSION `tokenVersion`, `status` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Reissue fails mid-leave | Leave transaction writes both cleared uid and new token atomically |
| Driver offline at reissue | Fetches token on reconnect via `tokenVersion` |
| Unclaimed token photographed by a stranger | First valid claim wins; driver can remove ([05 T-04](../../05-security-privacy-and-threat-model.md#4-stride-threats-and-mitigations)) |

### Interfaces and contracts

- `createCopilotSession`, `getCopilotJoinToken`, `joinCopilot`, `leaveCopilot`, `removeCopilot`, `endCopilot` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-36** (direct): after a claim, a screenshot of the used QR fails; after leave, a fresh token is issued.
- Rules: `joinToken` read denied to driver, co-pilot, and others.
- Unit: token generator entropy and format.

### Open questions and feasibility gates

- [U-21](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

---

## CP-08 — Network interruption does not release the slot


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | CP-08 |
| Category | Co-Pilot |
| PRD source | §6.5; §16 D-08 |
| Requirement text | "A temporary network interruption does not release the slot. Explicit leave, driver removal, or session end releases it." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** a passenger in a dead zone keeps their connection.
- **Actors:** co-pilot app, driver app, RTDB.
- **Trigger:** co-pilot (or driver) device loses connectivity.
- **Preconditions:** session occupied.
- **Postconditions:** `copilotUid` unchanged; co-pilot resumes on reconnect without a new scan.
- **Out of scope:** automatic release after a timeout (not specified; abandoned sessions per [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Rules and authorization

- No `onDisconnect` handler or presence logic touches `copilotSessions/{s}/meta`.
- Only `leaveCopilot`, `removeCopilot`, `endCopilot` change `copilotUid`.
- On reconnect the co-pilot's listeners resume; Rules still allow reads because `copilotUid` is unchanged.

### Happy-path sequence

Co-pilot drops offline and resumes without scanning.

```mermaid
sequenceDiagram
    participant CA as Co-pilot app
    participant DB as RTDB
    participant DA as Driver app
    participant Fn as Cloud Functions
    CA--xDB: connection lost (tunnel)
    Note over DB: no onDisconnect on copilotSessions, copilotUid unchanged
    DA->>DB: route mirror updates continue
    CA->>DB: reconnect
    DB-->>CA: meta (copilotUid still me), latest route
    CA->>Fn: proposeCopilotChange(...)
    Fn->>Fn: copilotUid equals auth.uid
    Fn-->>CA: accepted
    opt driver removes during the outage
        DA->>Fn: removeCopilot(s)
        CA->>DB: reconnect read
        DB-->>CA: PERMISSION_DENIED, show access ended
    end
```

### Requirement-focused system architecture

Connectivity events are deliberately disconnected from slot state.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        CA["Co-pilot app"]
        DA["Driver app"]
    end
    subgraph GCP["Trusted backend"]
        Meta[("RTDB: copilotSessions/s/meta")]
        Route[("RTDB: copilotSessions/s/route")]
        Cmds["Cloud Functions: leave, remove, end only"]
    end
    CA -.->|"disconnect: no state change"| Meta
    Cmds -->|"only writers of copilotUid"| Meta
    DA -->|"mirror writes"| Route
    Meta -->|"resume on reconnect"| CA
    Route -->|"latest route on reconnect"| CA
```

### State and data

- COPILOT_SESSION unchanged by connectivity ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Long outage | Slot held; driver may remove if desired |
| Command sent while offline | Callable fails; app retries after reconnect; idempotent |
| Driver offline | Session persists; mirror stale until driver reconnects |

### Interfaces and contracts

- No command on disconnect; revocation commands ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-36** (direct): a network drop keeps the slot.
- Emulator: disconnect co-pilot client; `copilotUid` unchanged; reconnect reads succeed.
- Device: airplane mode on co-pilot phone for several minutes.

### Open questions and feasibility gates

- Abandoned-session cleanup [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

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

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-04 | Co-Pilot session retention and abandoned-session cleanup | Not in PRD §9 or Stack | Decision required | Ended or abandoned sessions persist indefinitely | Delete session data at `endCopilot`; sweep sessions with no activity for a period (**TBD**) | Owner policy | Owner | M3 |
| U-17 | Co-Pilot proposal decline and supersede semantics | CP-04, UX-04 | Proposed | Driver lacks explicit Reject; multiple pending proposals | `approveCopilotChange` takes `approve` or `decline`; a new proposal supersedes an older pending one | Owner confirmation | Owner | M3 |
| U-21 | How the driver obtains a reissued Co-Pilot join token when the token path is client-unreadable | CP-07; Stack §10, §6 | Proposed | Driver cannot display the new QR | New command `getCopilotJoinToken` (driver only) | — | Eng | M3 |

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
