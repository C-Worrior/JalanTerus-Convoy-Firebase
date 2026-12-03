# Emergency SOS — feature design (SOS-01 to SOS-10)

## Owner-approved popup flow — 3 December 2026

This revision takes precedence over historical flow diagrams below. Only SOS requirements change; all other features retain their existing behavior or dummy implementations.

SOS → five-second confirmation popup → auto-cancel unless confirmed → backend acceptance → optional four-category details popup → room-wide active alert. Responders choose Navigate to SOS or Dismiss. Dismissal is local; the sender remains red on the map until Problem settled. A map Directions button opens active incident controls. No dedicated SOS screen is needed.

The existing backend response/host-authority rules remain. Category-free create and sender-only updateSOSDetails are the revised logical contracts, not evidence of deployed functions. Details are optional and do not delay the initial accepted alert. Real multi-device synchronization and FCM remain integration work; the current build is a local simulation. Unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt).


Feature-level view of the whole SOS capability: one end-to-end sequence and one architecture diagram covering every SOS requirement. Detailed per-requirement designs are in this folder: [SOS-01](SOS-01.md) · [SOS-02](SOS-02.md) · [SOS-03](SOS-03.md) · [SOS-04](SOS-04.md) · [SOS-05](SOS-05.md) · [SOS-06](SOS-06.md) · [SOS-07](SOS-07.md) · [SOS-08](SOS-08.md) · [SOS-09](SOS-09.md) · [SOS-10](SOS-10.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Emergency SOS |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.9; rule 11 in §5.1; §5.2; journey §7.7; §8 SOS states; §10 FCM gate; §11 SOS delivery; §13; §16 D-09 |
| Stack source | [Stack.md](../../../Stack.md) §6 (sos paths and Rules), §9.4 (SOS and FCM), §13 spike S4 |
| Overall status | Confirmed core capability; SOS-08 to SOS-10 are adopted defaults; background notification delivery depends on **Feasibility gate S4** |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| SOS-01 | Allow a room member to activate an SOS containing sender identity, emergency type, location, and active status. | Confirmed; type list U-08 |
| SOS-02 | Give the alert priority over ordinary in-app popups. Support Seen, I Will Help, and Navigate to Member. Show member responses to the group. | Confirmed |
| SOS-03 | Start navigation to the sender only when a member selects it. A response or navigation action does not resolve the SOS. | Confirmed |
| SOS-04 | Let members dismiss the alert screen while retaining the SOS marker and active room status. | Confirmed |
| SOS-05 | Let the sender choose Problem Resolved or Cancel SOS. Let the host end it if the sender cannot use their phone, with extra confirmation. Reject resolution attempts by other members. | Confirmed |
| SOS-06 | Distribute the final status to the room. Do not end SOS automatically because time passes or the sender disconnects. | Confirmed |
| SOS-07 | Support notifications when the app is backgrounded or not open. Tapping a notification opens the relevant SOS details. Validate delivery under actual connection and phone-setting conditions. | Confirmed; gate S4 |
| SOS-08 | Multiple incidents may be active at once, each tracked separately. Each member receives one notification attempt per incident; no automatic repeat alerts in version 1. | Adopted default |
| SOS-09 | An incident stores the sender's location at activation. While it is active, the map shows the sender's live position from room location sharing. | Adopted default |
| SOS-10 | If the sender leaves the room, the incident remains active and visible. The host can end it with extra confirmation. | Adopted default |

## Purpose and scope

- **User need:** a member in trouble alerts the convoy with one action; others see who needs help and where, say they are coming, optionally drive there, and everyone knows when it is over. The alert never disappears just because time passes, someone dismisses it, or the sender drops off.
- **Actors:** sender (any active member); responders (other active members); host (can end with extra confirmation); Cloud Functions (`sos` handlers); RTDB; FCM; Android OS notification system; responders' Navigation SDK.
- **Triggers:** member taps SOS; incident appears; responder taps Seen / I Will Help / Navigate to Member; member dismisses the alert; notification tapped; sender leaves; sender or host ends the incident.
- **Preconditions:** room Active; sender Active; push token registered and notification permission granted for background alerts.
- **Postconditions:** each incident has its own record, responses, and final status; only the sender or the host (with confirmation) ends it; final status is visible to all active members.
- **Out of scope:** emergency-service dispatch (PRD §4.2); guaranteed notification delivery; repeat alerts; ending by timeout or disconnect.

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | `createSOS` requires active membership; sender = `auth.uid` + participant name; stores `type` (list TBD, U-08), `activationLocation`, `status active`. Client incident ID makes creation idempotent via create-if-absent transaction (Proposed). | SOS-01, SOS-08 | `sos` handlers |
| R2 | One FCM attempt per other active member's tokens, sent only when the incident is newly created; no repeats. High priority, dedicated SOS channel, data `{type, roomId, incidentId}`, visible text without coordinates (Proposed). Invalid tokens deleted. | SOS-07, SOS-08 | `createSOS` |
| R3 | The SOS alert sits above vote cards, AI prompts, and music notices (Proposed popup rule). | SOS-02 | App |
| R4 | `respondToSOS(seen, helping, navigating)` writes `sosResponses/{incidentId}/{uid}` (keyed by uid, ADR-09); responses never change status. | SOS-02, SOS-03 | `sos` handlers |
| R5 | Navigation to the sender starts only from an explicit tap; target is the sender's live location, else the activation location; personal navigation never writes the convoy route (NAV-04). | SOS-03 | App, Rules |
| R6 | Dismissal is device-local; the marker and banner render from incident status and stay while Active. | SOS-04 | App |
| R7 | `endSOS`: sender may set resolved or cancelled; host may end another member's incident only with `hostConfirmed: true` after a second confirmation tap; anyone else `NOT_SOS_AUTHORITY`; host without flag `CONFIRMATION_REQUIRED`. Transaction active -> final; a second end returns `SOS_NOT_ACTIVE` with the final status. | SOS-05, SOS-10 | `endSOS` |
| R8 | No TTL, scheduled job, presence hook, or `onDisconnect` changes incident status; the room sweep never ends single incidents. Final status reaches devices by listener; no push on resolution in v1 (Proposed, U-09). | SOS-06 | Data design |
| R9 | Tapping a notification deep-links to the incident and always loads current RTDB state, including resolved. Notification-denied users see active incidents on open. | SOS-07 | App |
| R10 | `activationLocation` written once; live position comes from `locations/{senderUid}` while the sender is Active and sharing; otherwise the activation point with its age. | SOS-09 | App, data design |
| R11 | `leaveRoom` never touches `sos`; the incident stays Active and visible; a sender who left must rejoin (no checks) to resolve it (Proposed, U-05); the host can end it with confirmation. | SOS-10 | `leaveRoom`, `endSOS` |
| R12 | SOS controls are clearly labelled and large (UX-01, UX-04). | All | App |

## Happy-path sequence

One emergency lifecycle covering all ten requirements: activation, notification attempts, priority alert and responses, navigation to the sender, dismissal, a second concurrent incident, live position, the sender leaving, authorized and unauthorized resolution, and persistence across time.

```mermaid
sequenceDiagram
    actor S as Sender
    participant SA as Sender app
    participant RA as Responder app
    participant NS as Responder Navigation SDK
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    Note over S,DB: SOS-01 activate with identity, type, location
    S->>SA: SOS, choose type, confirm
    SA->>Fn: createSOS(roomId, type, location, clientIncidentId)
    Fn->>DB: Txn create sos/id1 if absent (sender, type, activationLocation, active)
    Note over Fn,RA: SOS-07 and SOS-08 one notification attempt per member per incident
    Fn->>DB: read push tokens of other active members
    Fn->>FCM: high priority, SOS channel, data roomId and id1
    alt app in foreground
        DB-->>RA: sos listener: new active incident
    else background, locked, or closed
        FCM-->>RA: notification, user taps, deep link
        RA->>DB: load sos/id1 current state
    else notifications denied or force-stopped
        RA->>DB: active incident shown when the app is next opened
    end
    SA->>Fn: createSOS(id1) retry after timeout
    Fn-->>SA: id1, no new notification
    Note over RA,DB: SOS-02 priority alert and visible responses
    RA->>RA: SOS alert above vote card and other popups
    RA->>Fn: respondToSOS(id1, helping)
    Fn->>DB: sosResponses/id1/uid helpingAt (status unchanged)
    Note over RA,NS: SOS-03 and SOS-09 navigate only on request, to the live position
    RA->>Fn: respondToSOS(id1, navigating)
    DB-->>RA: locations/senderUid (live) or activationLocation
    RA->>NS: set destination(sender position), personal route only
    Note over RA,DB: SOS-04 dismiss the popup locally
    RA->>RA: dismiss alert, marker and banner remain
    Note over Fn,DB: SOS-08 a second incident is tracked separately
    Fn->>DB: sos/id2 created by another member, own notification attempt
    Note over SA,DB: SOS-10 sender leaves, incident stays active
    SA->>Fn: leaveRoom(roomId)
    Fn->>DB: participant left, delete sender location, sos/id1 untouched
    DB-->>RA: id1 still active, activation pin shown
    Note over RA,HA: SOS-05 only the sender or the host with confirmation can end it
    RA->>Fn: endSOS(id1, resolved)
    Fn-->>RA: NOT_SOS_AUTHORITY
    alt host ends
        HA->>Fn: endSOS(id1, resolved) without flag
        Fn-->>HA: CONFIRMATION_REQUIRED
        HA->>HA: second confirmation tap
        HA->>Fn: endSOS(id1, resolved, hostConfirmed true)
        Fn->>DB: Txn active to resolved, endedByRole host
    else sender rejoins and resolves
        SA->>Fn: rejoinRoom, then endSOS(id1, resolved or cancelled)
        Fn->>DB: Txn active to final status, endedByRole sender
    end
    Note over DB,RA: SOS-06 no automatic end, final status reaches the room
    DB-->>RA: id1 resolved, marker removed
    DB-->>RA: id2 still active (time passing and disconnects change nothing)
```

## Requirement-focused system architecture

Whole SOS slice: the incident in RTDB is the single source of truth; push is only an attempt; responses, dismissal, and personal navigation are kept apart from incident status.

```mermaid
flowchart LR
    subgraph SenderDev["Sender device"]
        SosBtn["SOS button and type picker"]
        SLoc["TripLocationService"]
        SEnd["Problem Resolved, Cancel SOS"]
    end
    subgraph RespDev["Responder and host devices"]
        Svc["FCM service + SOS channel + deep link"]
        Pop["Popup manager: SOS first, local dismissal"]
        Actions["Seen, I Will Help, Navigate to Member"]
        Map["Navigation SDK map: SOS marker, activation pin"]
        NS["Navigation SDK: personal route to sender"]
        HostEnd["Host End SOS with confirmation"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Create["Cloud Functions: createSOS"]
        Resp["Cloud Functions: respondToSOS"]
        EndCmd["Cloud Functions: endSOS (sender, or host with flag)"]
        Leave["Cloud Functions: leaveRoom"]
        Inc[("RTDB: rooms/r/sos/incidentId")]
        Rs[("RTDB: rooms/r/sosResponses/incidentId/uid")]
        Loc[("RTDB: rooms/r/locations")]
        Tokens[("RTDB: users/uid/pushTokens")]
        Route[("RTDB: rooms/r/route (never written by SOS)")]
        FCM["FCM"]
    end
    SosBtn -->|"createSOS with location"| Create
    Create -->|"incident active, create once"| Inc
    Tokens -->|"recipient tokens"| Create
    Create -->|"one attempt per incident"| FCM
    FCM -->|"notification"| Svc
    Svc -->|"open incident"| Pop
    Inc -->|"current incidents and status"| Pop
    Pop -->|"actions"| Actions
    Actions -->|"respondToSOS"| Resp
    Resp -->|"per-member responses"| Rs
    Rs -->|"responder list"| Pop
    SLoc -->|"live position while active"| Loc
    Loc -->|"sender live position"| Map
    Inc -->|"activation location"| Map
    Actions -->|"navigate on tap"| NS
    NS -.->|"no shared write"| Route
    SEnd -->|"endSOS"| EndCmd
    HostEnd -->|"endSOS hostConfirmed"| EndCmd
    EndCmd -->|"final status txn"| Inc
    Leave -.->|"never touches incidents"| Inc
```

## State and data

| Entity | Path | Key fields | Writer | Lifecycle | Requirement |
| --- | --- | --- | --- | --- | --- |
| SOS_INCIDENT | `rooms/{r}/sos/{incidentId}` | `senderUid`, `senderName`, `type`, `activationLocation {lat, lng, accuracy, ts}`, `status` (`active`, `resolved`, `cancelled`), `createdAt`, `endedAt?`, `endedBy?`, `endedByRole?` | Cloud Functions | Active -> Resolved or Cancelled only by `endSOS`; deleted at room end | SOS-01, 05, 06, 08, 09 |
| SOS_RESPONSE | `rooms/{r}/sosResponses/{incidentId}/{uid}` | `seenAt?`, `helpingAt?`, `navigatingAt?` | Cloud Functions | Deleted at room end; never changes status | SOS-02, 03 |
| Sender live location | `rooms/{r}/locations/{senderUid}` | latest fix | Sender (Rules) | While sender Active; deleted on leave | SOS-09, 10 |
| PUSH_TOKEN | `users/{uid}/pushTokens/{tokenKey}` | `token` | Owner | Removed when invalid | SOS-07 |
| Alert dismissal, personal navigation | Device | local set / SDK session | App | Device-local, never shared | SOS-03, 04 |

Incident state machine (PRD §8): Active -> Resolved | Cancelled; responses are separate records, not states. Readable by active members only. Entity detail: [03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| `createSOS` retried | SOS-01, 08 | Same incident; no second notification | One incident |
| No location fix at activation | SOS-01 | Last known location with a "location unavailable" flag (Proposed) | Incident active |
| Sender offline | SOS-01 | Shown as "not sent, retrying"; retried when online; never shown as sent (Proposed) | No incident yet |
| FCM failure or partial failure | SOS-07, 08 | Not retried (one attempt rule); incident visible on open | Incident active |
| Offline recipient / OEM battery manager | SOS-07 | Delivery may be late or missing; recorded in S4; app shows active SOS on reconnect | RTDB state |
| Notification denied / app force-stopped | SOS-07 | Not shown; active SOS displayed when the app opens | RTDB state |
| Duplicate notification | SOS-04, 07 | Opens the same incident; one state | Incident state |
| Notification tapped after resolution | SOS-06, 07 | Opens the resolved incident | Resolved |
| Response retried / response to ended incident | SOS-02 | Idempotent per uid / `SOS_NOT_ACTIVE` (Proposed) | Unchanged status |
| Sender location stale or sender left | SOS-03, 09, 10 | Navigate to activation point, shown with its age | Incident active |
| App restart after dismissal | SOS-04 | Alert may show again for active incidents (acceptable, Proposed) | Incident active |
| Other member tries to end | SOS-05 | `NOT_SOS_AUTHORITY` | Active |
| Host ends without confirmation flag | SOS-05 | `CONFIRMATION_REQUIRED` | Active |
| Sender and host end concurrently | SOS-05 | One transaction wins; other gets `SOS_NOT_ACTIVE` with final status | First final status |
| Sender disconnects, time passes, host offline | SOS-06 | Nothing ends the incident | Active until authorized end or room end |
| Room ends with active SOS | SOS-06 | Deleted with all room data (ROOM-08) | Deleted |

## Interfaces and contracts

| Command / interface | Caller | Key fields | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| `createSOS(roomId, type, location, clientIncidentId)` | Active member | — | `NOT_ACTIVE_MEMBER` | SOS-01, 08 |
| `respondToSOS(roomId, incidentId, seen or helping or navigating)` | Active member | — | `NOT_ACTIVE_MEMBER`, `SOS_NOT_ACTIVE` | SOS-02, 03 |
| `endSOS(roomId, incidentId, resolved or cancelled, hostConfirmed?)` | Sender, or host | — | `NOT_SOS_AUTHORITY`, `CONFIRMATION_REQUIRED`, `SOS_NOT_ACTIVE` | SOS-05, 06, 10 |
| `leaveRoom(roomId)` | Member | — | — (never touches incidents) | SOS-10 |
| `registerPushToken` / direct owner write | Owner | token | — | SOS-07 |
| FCM HTTP v1 send | Backend | high priority, SOS channel, data `{type, roomId, incidentId}` | invalid token | SOS-07, 08 |
| Listeners on `sos`, `sosResponses`, `locations` | Active members | — | — | SOS-02, 04, 06, 09 |
| Navigation Compose deep link | App | `roomId`, `incidentId` | — | SOS-07 |

Full contracts: [04 §9 SOS and notifications](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications), [04 §12 client access](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| SOS-01 | AT-23 | Emulator: incident fields correct, Left member denied, retry idempotent |
| SOS-02 | AT-23 | UI test: alert above an open vote card; emulator: response leaves status unchanged |
| SOS-03 | AT-23; supporting AT-13 | Device: responder navigates; others' route version unchanged |
| SOS-04 | AT-24 | UI test: dismiss keeps marker and banner; other devices unaffected |
| SOS-05 | AT-24; supporting AT-27 | Emulator: each role x confirmation-flag combination |
| SOS-06 | AT-24 | Emulator: disconnect sender, advance time, status unchanged; code review: no status writes outside `endSOS` |
| SOS-07 | AT-25 | S4 record per state (foreground, background, locked, closed, force-stopped, offline then online, notifications denied) on stock Android and one Xiaomi/Oppo/Vivo; tap opens current incident |
| SOS-08 | AT-39 | Emulator with labelled FCM stub: sends = recipients x incidents; retry adds zero |
| SOS-09 | AT-39 | Device: sender moves after SOS, marker follows, activation pin unchanged |
| SOS-10 | AT-39 | Emulator: leave with active incident keeps status; host end with flag succeeds |

## Open questions and feasibility gates

- **S4 FCM delivery** — results per device state and device; force-stopped expected to fail; never claim delivery beyond recorded results ([08](../../08-integrations-and-feasibility-gates.md)).
- [U-08](../../09-decisions-and-open-questions.md#newly-identified-unknowns) emergency type list.
- [U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns) push notification on resolution.
- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns) sender with Left participation resolving own SOS.
- [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns) stale threshold for the sender's live position.
- [ADR-09](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) responses keyed by uid; notification text content (Proposed).
