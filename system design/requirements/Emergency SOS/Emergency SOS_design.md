# Emergency SOS — combined design

Generated from the SOS-01 through SOS-10 files in this folder on 3 December 2026. Owner-approved revision sections supersede historical source quotations and diagrams. Only SOS scope updated; unit tests recorded 3 December 2026 (63 tests, 0 failures — see docs/SOS-HANDOFF.txt).

# SOS-01 — Activate an SOS

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Tap SOS to open a popup over the current map. Show a five-second confirmation countdown. Cancel, back, or expiry sends nothing; confirmation at or after the deadline is rejected. Confirm before expiry sends exactly once, using an idempotent client incident ID. Show Sending until backend acceptance; failures retain the same ID for retry. After acceptance automatically open optional details: Flat Tire, Accident, Car / Motorcycle Problem, Need Help. Save details on the same active incident; Skip leaves it active. Details updates never trigger another notification attempt. The backend validates active membership and derives sender identity from authentication. Only the active sender may update details; serialize detail updates with resolution.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-01 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 1 |
| Requirement text | "Allow a room member to activate an SOS containing sender identity, emergency type, location, and active status." |
| Status | **Confirmed.** Emergency type list **Decision required** ([U-08](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** quickly tell the convoy you need help and where you are.
- **Actors:** sender (any active member), Cloud Functions, RTDB, FCM.
- **Trigger:** member taps SOS, picks a type, confirms.
- **Preconditions:** Active participation; a location fix (if unavailable, incident still created with last known or no location, Proposed).
- **Postconditions:** incident Active with sender, type, activation location; notification attempts sent ([SOS-07](SOS-07.md)).
- **Out of scope:** emergency-service dispatch (PRD §4.2).

## Rules and authorization

- `createSOS` requires `requireActiveMember`; sender identity = `auth.uid` and participant display name.
- Activation location stored once (SOS-09); live position comes from `locations` while active.
- Client incident ID makes retries idempotent (Proposed).
- Multiple concurrent incidents allowed ([SOS-08](SOS-08.md)).
- SOS controls are clearly labelled and large (UX-01, UX-04).

## Happy-path sequence

Member activates SOS; incident persisted and broadcast.

```mermaid
sequenceDiagram
    actor S as Sender
    participant SA as Sender app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant OA as Other member app
    S->>SA: SOS, choose type, confirm
    SA->>SA: current fix (or last known)
    SA->>Fn: createSOS(roomId, type, location, clientIncidentId)
    Fn->>Fn: requireActiveMember
    Fn->>DB: sos/incidentId {senderUid, senderName, type, activationLocation, status active, createdAt}
    Fn->>FCM: one high-priority message per other member token
    Fn-->>SA: incidentId
    DB-->>OA: sos listener: new active incident
    alt not an active member
        Fn-->>SA: permission-denied NOT_ACTIVE_MEMBER
    end
```

## Requirement-focused system architecture

Incident is canonical in RTDB; push is an additional attempt.

```mermaid
flowchart LR
    subgraph Device["Sender device"]
        Btn["SOS button and type picker"]
        FLP["Fused Location Provider"]
    end
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Sos[("RTDB: rooms/r/sos/incidentId")]
        Tokens[("RTDB: users/uid/pushTokens")]
        FCM["FCM"]
    end
    subgraph Others["Other member devices"]
        OA["SOS alert"]
    end
    FLP -->|"activation location"| Btn
    Btn -->|"createSOS"| Create
    Create -->|"incident active"| Sos
    Tokens -->|"member tokens"| Create
    Create -->|"notification attempts"| FCM
    Sos -->|"listener"| OA
    FCM -->|"push"| OA
```

## State and data

- SOS_INCIDENT: [*] -> Active ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); deleted at room end.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Retry after timeout | Same incident returned via client incident ID |
| No location fix | Incident created with last known location and a "location unavailable" flag (Proposed) |
| Offline sender | Callable fails; app shows "not sent, retrying" and retries when online (Proposed); never shows as sent |
| FCM failure | Incident still active in RTDB |

## Interfaces and contracts

- `createSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-23** (direct): a member sends SOS with identity/type/location; others see it.
- Emulator: incident fields; Left member denied; retry idempotent.

## Open questions and feasibility gates

- [U-08](../../09-decisions-and-open-questions.md#newly-identified-unknowns) emergency types.


---

# SOS-02 — Priority alert with Seen, I Will Help, Navigate to Member

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Show a simple priority popup to every other active convoy member when the incident becomes active. The popup offers Navigate to SOS and Dismiss. Show sender and current optional category; category changes update the same incident. The sender sees their own controls. No separate SOS screen is required. Existing Seen and I Will Help backend responses may remain, but are not required popup actions.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-02 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 3 |
| Requirement text | "Give the alert priority over ordinary in-app popups. Support Seen, I Will Help, and Navigate to Member. Show member responses to the group." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** members respond quickly and see who is helping.
- **Actors:** members (responders), Cloud Functions, RTDB.
- **Trigger:** an active incident appears.
- **Preconditions:** Active participation.
- **Postconditions:** alert shown above other popups; responses recorded per member and visible to all.
- **Out of scope:** resolving the incident ([SOS-05](SOS-05.md)).

## Rules and authorization

- Alert priority: the app's popup manager places SOS above vote cards, AI prompts, and music notices (Proposed UI rule).
- `respondToSOS(response)` with `response` in `seen`, `helping`, `navigating`; requires active member; writes `sosResponses/{incidentId}/{uid}` keyed by uid ([ADR-09](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Responses never change incident status (SOS-03).
- Navigate to Member also starts personal navigation ([SOS-03](SOS-03.md)).

## Happy-path sequence

Alert pre-empts other popups; a response is recorded and shown to the group.

```mermaid
sequenceDiagram
    participant DB as RTDB
    participant RA as Responder app
    participant Fn as Cloud Functions
    participant OA as Other member app
    DB-->>RA: new active incident
    RA->>RA: show SOS alert above vote card and other popups
    RA->>Fn: respondToSOS(incidentId, helping)
    Fn->>Fn: requireActiveMember
    Fn->>DB: sosResponses/incidentId/uid helpingAt
    DB-->>OA: responses: responder is helping
    Note over DB: incident status stays active
    RA->>Fn: respondToSOS(incidentId, helping) retry
    Fn->>DB: same record (idempotent)
```

## Requirement-focused system architecture

Responses are separate records beside the incident.

```mermaid
flowchart LR
    subgraph Device["Responder device"]
        Pop["Popup manager: SOS first"]
        Actions["Seen, I Will Help, Navigate to Member"]
    end
    subgraph GCP["Trusted backend"]
        Resp["Cloud Functions: respondToSOS"]
        Sos[("RTDB: sos/incidentId")]
        Rs[("RTDB: sosResponses/incidentId/uid")]
    end
    subgraph Others["Other member devices"]
        List["Responses list"]
    end
    Sos -->|"active incident"| Pop
    Pop -->|"show actions"| Actions
    Actions -->|"respondToSOS"| Resp
    Resp -->|"per-member response"| Rs
    Rs -->|"listener"| List
```

## State and data

- SOS_RESPONSE `{seenAt?, helpingAt?, navigatingAt?}` per uid ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Response retried | Idempotent per uid |
| Response to ended incident | Allowed or rejected? Proposed: `SOS_NOT_ACTIVE` |
| Offline responder | Command retried on reconnect |

## Interfaces and contracts

- `respondToSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-23** (direct): others acknowledge or offer help; responses remain visible and do not end it.
- UI test: SOS alert appears above an open vote card.
- Emulator: response does not change status.

## Open questions and feasibility gates

None identified from the source documents.


---

# SOS-03 — Navigation to the sender only on request; responses do not resolve

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Navigate to SOS starts personal navigation to the fresh sender location, falling back to the activation location. Never modify the convoy route. If no location is available or navigation fails, show the error and retain the popup. Successful navigation hides only the local popup and keeps the SOS active. Provide a Directions button on the convoy map; when SOS is active it opens the incident popup for selecting a target.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-03 |
| Category | Emergency SOS |
| PRD source | §6.9; NAV-04 |
| Requirement text | "Start navigation to the sender only when a member selects it. A response or navigation action does not resolve the SOS." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** helpers can drive to the sender without hijacking the convoy route.
- **Actors:** responder, responder's Navigation SDK, Cloud Functions.
- **Trigger:** responder taps Navigate to Member.
- **Preconditions:** incident Active; sender position available (live or activation).
- **Postconditions:** responder's personal guidance targets the sender; `navigating` response recorded; incident and canonical route unchanged.
- **Out of scope:** automatic navigation for anyone.

## Rules and authorization

- Navigation starts only from an explicit tap; no auto-start on alert or notification.
- Target: sender's live `locations/{senderUid}` while available, else `activationLocation` ([SOS-09](SOS-09.md)).
- Personal navigation never writes `rooms/{r}/route` ([NAV-04](../Navigation/NAV-04.md)).
- `respondToSOS(navigating)` records the action; status untouched.

## Happy-path sequence

Responder chooses to navigate; incident remains active.

```mermaid
sequenceDiagram
    actor R as Responder
    participant RA as Responder app
    participant DB as RTDB
    participant NS as Navigation SDK
    participant Fn as Cloud Functions
    R->>RA: Navigate to Member
    DB-->>RA: locations/senderUid (or activationLocation)
    RA->>NS: set destination(sender position)
    NS-->>RA: personal guidance
    RA->>Fn: respondToSOS(incidentId, navigating)
    Fn->>DB: sosResponses/incidentId/uid navigatingAt
    Note over DB: sos status active, rooms/r/route unchanged
    loop sender moves
        DB-->>RA: new sender location
        RA->>NS: update destination (Proposed)
    end
```

## Requirement-focused system architecture

Personal guidance driven by sender location; shared state untouched.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Loc[("RTDB: locations/senderUid")]
        Sos[("RTDB: sos/incidentId (status unchanged)")]
        Resp["Cloud Functions: respondToSOS"]
        Route[("RTDB: route (not written)")]
    end
    subgraph Device["Responder device"]
        Btn["Navigate to Member"]
        NS["Navigation SDK: personal session"]
    end
    Loc -->|"sender position"| Btn
    Sos -->|"activation location fallback"| Btn
    Btn -->|"destination"| NS
    Btn -->|"navigating response"| Resp
    NS -.->|"no shared write"| Route
```

## State and data

- SOS_RESPONSE `navigatingAt`; personal route device-local.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Sender location stale | Use activation location; show its age |
| Incident resolved while navigating | App informs responder; navigation continues until stopped (Proposed) |
| Navigation SDK error | Error and retry; response still recorded |

## Interfaces and contracts

- `respondToSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)); Navigation SDK (device).

## Acceptance and test traceability

- **AT-23** (direct): members optionally navigate; responses do not end the SOS.
- **AT-13** (supporting): SOS navigation does not overwrite the convoy route.
- Device: responder navigates; others' route version unchanged.

## Open questions and feasibility gates

- S1 guidance behaviour.


---

# SOS-04 — Dismissing the alert keeps the incident visible

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Dismiss removes only that member/device popup. Never write dismissal as a shared resolution. Keep the sender marker red and the incident accessible from the active-SOS banner or map Directions button. Other members retain their alerts. Derive red markers from active incident state, independently of locally dismissed incident IDs.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-04 |
| Category | Emergency SOS |
| PRD source | §6.9; rule 11 in §5.1 |
| Requirement text | "Let members dismiss the alert screen while retaining the SOS marker and active room status." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** members can return to driving without losing awareness of the emergency.
- **Actors:** member app.
- **Trigger:** member dismisses the SOS popup.
- **Preconditions:** incident Active.
- **Postconditions:** alert hidden on that device only; map marker and active SOS banner remain.
- **Out of scope:** resolving the incident.

## Rules and authorization

- Dismissal is device-local UI state (`dismissedIncidentIds`, Proposed), never written to RTDB.
- The SOS marker and banner render from `sos` status; they disappear only when status is no longer active.
- Reopening the incident from the banner shows current state and response actions.

## Happy-path sequence

Dismissal hides only the popup on one device.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant DB as RTDB
    participant OA as Other member app
    DB-->>MA: incident active
    MA-->>M: SOS popup
    M->>MA: Dismiss
    MA->>MA: add incidentId to local dismissed set
    MA-->>M: map marker and SOS banner remain
    Note over DB: no write, status active
    DB-->>OA: still active (unaffected)
    M->>MA: tap SOS banner
    MA-->>M: incident details with current responses
```

## Requirement-focused system architecture

Local dismissal state layered over canonical incident state.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Sos[("RTDB: sos/incidentId status")]
    end
    subgraph Device["Member device"]
        VM["SOS ViewModel"]
        Local["Local dismissed set"]
        Alert["Full-screen alert"]
        Marker["Map marker and banner"]
    end
    Sos -->|"active incidents"| VM
    Local -->|"hide alert if dismissed"| VM
    VM -->|"alert (not dismissed)"| Alert
    VM -->|"always while active"| Marker
    Alert -->|"dismiss"| Local
```

## State and data

- Canonical SOS_INCIDENT; dismissal device-local ([03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| App restart | Dismissed set may reset; alert shows again for active incidents (acceptable, Proposed) |
| Duplicate notification | Opens the same incident; one active state (PRD §13) |

## Interfaces and contracts

- `sos` listener only ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-24** (direct): dismissing SOS does not clear Active.
- UI test: dismiss -> marker and banner remain; other devices unaffected.

## Open questions and feasibility gates

None identified from the source documents.


---

# SOS-05 — Only the sender, or the host with confirmation, can end an SOS

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

The sender uses Problem settled in a popup to resolve the incident. The backend enforces sender authority. Preserve the existing emergency host fallback with an extra explicit confirmation; other members cannot resolve. Perform an atomic active-to-final transition. Keep the existing rejoin-first interpretation of U-05 pending team resolution.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-05 |
| Category | Emergency SOS |
| PRD source | §6.9; rule 11 in §5.1; §5.2 |
| Requirement text | "Let the sender choose Problem Resolved or Cancel SOS. Let the host end it if the sender cannot use their phone, with extra confirmation. Reject resolution attempts by other members." |
| Status | **Confirmed.** Sender-after-leaving case: [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

## Purpose and scope

- **User need:** an emergency ends only when the right person says so.
- **Actors:** sender, host, other members, Cloud Functions.
- **Trigger:** Problem Resolved, Cancel SOS, or host End SOS (with confirmation).
- **Preconditions:** incident Active.
- **Postconditions:** status `resolved` or `cancelled` with `endedBy`, `endedByRole`; distributed to the room ([SOS-06](SOS-06.md)).
- **Out of scope:** automatic ending.

## Rules and authorization

- `endSOS`: sender (`senderUid == auth.uid`) may set `resolved` or `cancelled`.
- Host (`meta.hostUid == auth.uid`) may end another member's incident only with `hostConfirmed: true`; the UI collects a second explicit confirmation tap before sending it.
- Anyone else -> `NOT_SOS_AUTHORITY`. Host without flag -> `CONFIRMATION_REQUIRED`.
- Transaction active -> final; a second end returns `SOS_NOT_ACTIVE` with the final status.
- Host who is also the sender ends their own incident as sender.

## Happy-path sequence

Sender resolves; another member is rejected; host path needs confirmation.

```mermaid
sequenceDiagram
    actor S as Sender
    participant SA as Sender app
    participant OA as Other member app
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    OA->>Fn: endSOS(incidentId, resolved)
    Fn-->>OA: permission-denied NOT_SOS_AUTHORITY
    alt sender ends
        S->>SA: Problem Resolved
        SA->>Fn: endSOS(incidentId, resolved)
        Fn->>DB: Txn active to resolved, endedBy sender
    else host ends for sender
        HA->>Fn: endSOS(incidentId, resolved) without flag
        Fn-->>HA: failed-precondition CONFIRMATION_REQUIRED
        HA->>HA: second confirmation tap
        HA->>Fn: endSOS(incidentId, resolved, hostConfirmed true)
        Fn->>DB: Txn active to resolved, endedBy host
    end
    DB-->>OA: final status
```

## Requirement-focused system architecture

Authority check in the backend; confirmation collected on the host's device and verified as a flag.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        SA["Sender: Resolved, Cancel"]
        HA["Host: End SOS with confirmation"]
        OA["Other member"]
    end
    subgraph GCP["Trusted backend"]
        EndCmd["Cloud Functions: endSOS"]
        Auth{"sender, or host with flag?"}
        Sos[("RTDB: sos/incidentId")]
    end
    SA -->|"endSOS"| EndCmd
    HA -->|"endSOS hostConfirmed"| EndCmd
    OA -.->|"endSOS rejected"| EndCmd
    EndCmd -->|"check"| Auth
    Auth -->|"allowed: final status txn"| Sos
```

## State and data

- SOS_INCIDENT: Active -> Resolved | Cancelled; `endedAt`, `endedBy`, `endedByRole` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Concurrent end by sender and host | One transaction wins; other gets `SOS_NOT_ACTIVE` with final status |
| Sender has Left | [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns): Proposed rejoin first; host can end |
| Host offline, sender incapacitated | Incident stays active (no auto-end, [SOS-06](SOS-06.md)) |

## Interfaces and contracts

- `endSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-24** (direct): sender resolves/cancels; host resolution requires confirmation; another member's attempt fails.
- *AT-27* (supporting): resolving someone else's SOS is rejected.
- Emulator: each role x flag combination.

## Open questions and feasibility gates

- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns).


---

# SOS-06 — Final status reaches the room; no automatic ending

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Distribute final status to every room member. When an incident is settled, remove its popup and red marker state and restore normal map styling. Other active incidents stay red. Dismissal, navigation, elapsed time and disconnection never resolve an incident. The five-second timeout applies only to the unsent confirmation prompt.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-06 |
| Category | Emergency SOS |
| PRD source | §6.9; journey §7.7 step 6 |
| Requirement text | "Distribute the final status to the room. Do not end SOS automatically because time passes or the sender disconnects." |
| Status | **Confirmed.** Push on resolution not specified ([U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** everyone knows when the emergency is over, and it never silently disappears.
- **Actors:** Cloud Functions (`endSOS`), RTDB listeners, member apps.
- **Trigger:** authorized end ([SOS-05](SOS-05.md)); or elapsed time / disconnect (which must do nothing).
- **Preconditions:** incident exists.
- **Postconditions:** final status visible on every active member's device; active incidents persist across time and disconnects.
- **Out of scope:** room-end deletion, which removes all incidents ([ROOM-08](../Convoy%20room%20entry%20and%20membership/ROOM-08.md)).

## Rules and authorization

- No TTL, scheduled job, presence hook, or `onDisconnect` handler changes `sos/*/status`.
- `sweepExpiredRooms` evaluates whole-room inactivity only; it never ends individual incidents.
- Final status distributed via the `sos` listener; members offline at that moment see it on reconnect or on opening a notification ([SOS-07](SOS-07.md)).
- v1 sends no push for resolution (**Proposed**, [U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

## Happy-path sequence

Sender disconnects and time passes without effect; the eventual resolution reaches all members.

```mermaid
sequenceDiagram
    participant SA as Sender app
    participant DB as RTDB
    participant MA as Member app
    participant HA as Host app
    participant Fn as Cloud Functions
    SA--xDB: sender disconnects
    DB->>DB: presence/senderUid disconnected
    Note over DB: sos status stays active (no TTL, no hook)
    Note over MA: 30 minutes pass, incident still active
    HA->>Fn: endSOS(incidentId, resolved, hostConfirmed true)
    Fn->>DB: Txn active to resolved
    DB-->>MA: final status resolved, endedBy host
    MA->>MA: remove active marker, show resolution note
    opt member offline at the time
        MA->>DB: reconnect
        DB-->>MA: resolved status
    end
```

## Requirement-focused system architecture

Only `endSOS` can change status; distribution is by listener.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        EndCmd["Cloud Functions: endSOS"]
        Sos[("RTDB: sos/incidentId status")]
        Pres[("RTDB: presence")]
        Sweep["sweepExpiredRooms (room-level only)"]
    end
    subgraph Device["Member devices"]
        Apps["SOS banner and history"]
    end
    EndCmd -->|"final status txn"| Sos
    Sos -->|"listener delivers final status"| Apps
    Pres -.->|"no effect on status"| Sos
    Sweep -.->|"never ends single incidents"| Sos
```

## State and data

- SOS_INCIDENT final status kept until room end ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member offline at resolution | Sees resolved on reconnect |
| Notification tapped after resolution | Opens resolved incident ([SOS-07](SOS-07.md)) |
| Sender never returns, host offline | Incident remains active until someone authorized ends it or the room ends |

## Interfaces and contracts

- `endSOS`; `sos` listener ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-24** (direct): waiting or disconnecting the sender does not clear Active; final status reaches the room.
- Emulator: disconnect sender, advance time, status unchanged; code review: no status writes outside `endSOS`.

## Open questions and feasibility gates

- [U-09](../../09-decisions-and-open-questions.md#newly-identified-unknowns).


---

# SOS-07 — Background notifications that open the incident

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Foreground alerts use the shared room incident listener and open a popup over the current screen. A notification tap loads current incident status and never revives a resolved incident. Background FCM delivery remains subject to S4; one notification attempt is not proof of delivery. The current local implementation has no Firebase synchronization or FCM and only simulates room recipients.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-07 |
| Category | Emergency SOS |
| PRD source | §6.9; §10 FCM gate; §11 SOS delivery |
| Requirement text | "Support notifications when the app is backgrounded or not open. Tapping a notification opens the relevant SOS details. Validate delivery under actual connection and phone-setting conditions." |
| Status | **Confirmed.** **Feasibility gate S4.** FCM is an attempt, not proof of receipt. |

## Purpose and scope

- **User need:** members learn about an SOS even when the app is not on screen.
- **Actors:** Cloud Functions, FCM, Android FCM service, member apps.
- **Trigger:** `createSOS`.
- **Preconditions:** recipient registered a push token; notification permission granted (Android 13+ runtime permission requested at the SOS task, PRD §11).
- **Postconditions:** one notification attempt per recipient token; tapping opens the incident's current state.
- **Out of scope:** guaranteed delivery; delivery to force-stopped apps.

## Rules and authorization

- Recipients: other members with Active participation (Proposed); tokens from `users/{uid}/pushTokens`.
- Message: high priority, dedicated high-importance SOS channel, data `{type: sos, roomId, incidentId}`; visible text names room and sender but no coordinates ([05 T-15](../../05-security-privacy-and-threat-model.md#4-stride-threats-and-mitigations)).
- Tap -> Navigation Compose deep link -> app always loads current RTDB state, including resolved (Stack §9.4).
- Invalid tokens reported by FCM are deleted.
- Notification-denied users see active incidents when they open the app (listener).

## Happy-path sequence

Notification attempt and tap-through to current incident state.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant OS as Android OS
    participant MA as Member app
    Fn->>DB: read pushTokens of active members except sender
    Fn->>FCM: send high priority, SOS channel, data roomId and incidentId
    alt token invalid
        FCM-->>Fn: unregistered
        Fn->>DB: delete users/uid/pushTokens/tokenKey
    end
    alt app foreground
        FCM-->>MA: onMessage, plus RTDB listener alert
    else background, locked, or closed normally
        FCM-->>OS: notification on SOS channel
        OS-->>MA: user taps, deep link roomId, incidentId
    else notifications denied or force-stopped
        Note over OS: not shown or not delivered
    end
    MA->>DB: load rooms/r/sos/incidentId (current state)
    DB-->>MA: active or already resolved
```

## Requirement-focused system architecture

Push is an extra channel; RTDB remains the source of truth on open.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Tokens[("RTDB: users/uid/pushTokens")]
        Sos[("RTDB: sos/incidentId")]
        FCM["FCM"]
    end
    subgraph Device["Member device"]
        Svc["FCM service + SOS channel"]
        Link["Deep link: Navigation Compose"]
        Detail["Incident screen"]
    end
    Tokens -->|"recipient tokens"| Create
    Create -->|"send"| FCM
    FCM -->|"notification"| Svc
    Svc -->|"tap"| Link
    Link -->|"open roomId, incidentId"| Detail
    Sos -->|"current state on open"| Detail
```

## State and data

- PUSH_TOKEN ([03 §3.1](../../03-data-model-and-erd.md#31-identity-and-devices)); SOS_INCIDENT. Delivery is not recorded as receipt; telemetry counts attempts only ([06 §11](../../06-reliability-performance-and-observability.md#11-observability-proposed)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Offline recipient | FCM may deliver later; app shows active SOS on reconnect |
| OEM battery manager delays or drops | Recorded in S4; users guided to exempt the app |
| Duplicate notification | Opens the same incident; one state (PRD §13) |
| Recipient left room | Not targeted; if tapped, read denied -> "no longer in room" |

## Interfaces and contracts

- FCM send in `createSOS`; `registerPushToken` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-25** (direct): SOS exercised in foreground, background, screen-locked, normally closed, offline, and notification-denied states; delivered notification opens the correct current incident; failures recorded accurately.
- S4 record: per state and device (stock Android + Xiaomi/Oppo/Vivo); force-stopped expected to fail.

## Open questions and feasibility gates

- S4; notification text content (Proposed).


---

# SOS-08 — Multiple incidents; one notification attempt each

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Keep incidents independent, including local dismissals and resolution. Send one notification attempt per other active member for each newly accepted incident. Retried creates and details updates do not generate duplicates. Resolving one incident cannot clear another sender marker.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-08 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "Multiple incidents may be active at once, each tracked separately. Each member receives one notification attempt per incident; there are no automatic repeat alerts in version 1." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** two emergencies at once are both visible and handled independently.
- **Actors:** senders, Cloud Functions, FCM, members.
- **Trigger:** more than one `createSOS` while others are active.
- **Preconditions:** Active participation.
- **Postconditions:** each incident has its own record, responses, and status; each member gets one push attempt per incident.
- **Out of scope:** repeat or escalating alerts.

## Rules and authorization

- Incidents keyed by `incidentId`; no per-room limit (design for at least 3, PRD §11.1).
- Idempotent creation: create-if-absent transaction on the client incident ID; FCM sent only when the record is newly created, so retries do not resend.
- Responses and ending are per incident ([SOS-02](SOS-02.md), [SOS-05](SOS-05.md)).

## Happy-path sequence

Two senders create incidents; a retried create does not resend notifications.

```mermaid
sequenceDiagram
    participant S1 as Sender 1 app
    participant S2 as Sender 2 app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant MA as Member app
    S1->>Fn: createSOS(id1)
    Fn->>DB: Txn create sos/id1 if absent
    Fn->>FCM: one attempt per member (id1)
    S2->>Fn: createSOS(id2)
    Fn->>DB: Txn create sos/id2 if absent
    Fn->>FCM: one attempt per member (id2)
    S1->>Fn: createSOS(id1) retry
    Fn->>DB: Txn: already exists
    Fn-->>S1: id1 (no new notification)
    DB-->>MA: two active incidents, two markers
```

## Requirement-focused system architecture

Independent incident records with a create-once notification trigger.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        S1["Sender 1"]
        S2["Sender 2"]
        MA["Member: incident list and markers"]
    end
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Inc[("RTDB: sos/id1, sos/id2")]
        FCM["FCM"]
    end
    S1 -->|"createSOS id1"| Create
    S2 -->|"createSOS id2"| Create
    Create -->|"create if absent"| Inc
    Create -->|"notify only on create"| FCM
    Inc -->|"listener: all active"| MA
    FCM -->|"one attempt per incident"| MA
```

## State and data

- SOS_INCIDENT per `incidentId`; SOS_RESPONSE per incident and uid ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Create retried | No duplicate incident or push |
| FCM partial failure | Not retried automatically (one attempt rule); RTDB state shows on open |

## Interfaces and contracts

- `createSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-39** (direct): two simultaneous SOS incidents tracked separately.
- Emulator with FCM stub (labelled): send count equals recipients x incidents; retry adds zero.

## Open questions and feasibility gates

None identified from the source documents.


---

# SOS-09 — Activation location stored; live sender position shown

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Render the active sender location icon red until authorized resolution, even after local popup dismissal. Use fresh live room location, or the immutable activation point when live data is unavailable/stale. Missing coordinates must be labelled unavailable. The present map is illustrative; real geographic rendering and navigation require provider integration. U-10 freshness remains TBD; the local threshold is not a production decision.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-09 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "An incident stores the sender's location at activation. While it is active, the map shows the sender's live position from room location sharing." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** helpers know where the emergency started and where the sender is now.
- **Actors:** member apps, RTDB.
- **Trigger:** incident Active.
- **Preconditions:** activation location captured ([SOS-01](SOS-01.md)).
- **Postconditions:** SOS marker at the sender's live position while the sender shares location; activation point retained.
- **Out of scope:** location history.

## Rules and authorization

- `activationLocation` written once by `createSOS`; immutable.
- Live position = `locations/{senderUid}` (latest only), available only while the sender is an Active participant sharing location.
- If live position is missing or stale, the map shows the activation point (and last-known age). Display of both pins is **Proposed**.
- No additional location data is collected for SOS.

## Happy-path sequence

Map combines the stored activation point with live updates.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant MA as Member app
    participant SL as Sender TripLocationService
    Fn->>DB: sos/id activationLocation (once)
    DB-->>MA: incident active with activationLocation
    loop while sender shares location
        SL->>DB: locations/senderUid
        DB-->>MA: live position
        MA->>MA: SOS marker at live position, activation pin kept
    end
    alt live position missing or stale
        MA->>MA: SOS marker at activation point with age label
    end
```

## Requirement-focused system architecture

Two location sources feed one SOS marker.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Inc[("RTDB: sos/id.activationLocation")]
        Live[("RTDB: locations/senderUid")]
    end
    subgraph Sender["Sender device"]
        SL["TripLocationService"]
    end
    subgraph Device["Member device"]
        VM["SOS map ViewModel"]
        Map["Navigation SDK map: SOS marker"]
    end
    SL -->|"live writes while active"| Live
    Inc -->|"fixed activation point"| VM
    Live -->|"live position"| VM
    VM -->|"marker and fallback pin"| Map
```

## State and data

- SOS_INCIDENT `activationLocation`; LATEST_LOCATION for sender ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Sender offline | Last-known live position with age, plus activation pin |
| Sender left room | Live record deleted (ADR-07); activation pin only ([SOS-10](SOS-10.md)) |
| Incident ended | SOS marker removed |

## Interfaces and contracts

- `sos` and `locations` listeners ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-39** (direct): the sender's live position is shown.
- Device: sender moves after SOS; marker follows; activation point unchanged.

## Open questions and feasibility gates

- Stale threshold [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns).


---

# SOS-10 — Incident survives the sender leaving

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Leaving or disconnecting does not settle SOS. Keep the active incident and available last-known/activation marker for remaining room members. Preserve the confirmed-host fallback and existing rejoin-first interpretation for departed senders.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-10 |
| Category | Emergency SOS |
| PRD source | §6.9; §16 D-09 |
| Requirement text | "If the sender leaves the room, the incident remains active and visible. The host can end it with extra confirmation." |
| Status | **Adopted default.** Sender's own resolution after leaving: [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

## Purpose and scope

- **User need:** an emergency is not lost because the sender left or was disconnected from the room.
- **Actors:** sender, host, Cloud Functions.
- **Trigger:** sender calls `leaveRoom` with an active incident.
- **Preconditions:** incident Active.
- **Postconditions:** incident unchanged and visible to active members; host can end it with confirmation.
- **Out of scope:** ending incidents on leave.

## Rules and authorization

- `leaveRoom` touches only participation, own location, and own presence (ROOM-12, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); never `sos`.
- After leaving, the sender cannot read the room ([ROOM-12](../Convoy%20room%20entry%20and%20membership/ROOM-12.md)); to resolve it themselves they rejoin without checks (**Proposed**, [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Host ending uses `endSOS` with `hostConfirmed: true` ([SOS-05](SOS-05.md)).

## Happy-path sequence

Sender leaves; incident persists; host ends it with confirmation.

```mermaid
sequenceDiagram
    participant SA as Sender app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant MA as Member app
    participant HA as Host app
    SA->>Fn: leaveRoom(roomId)
    Fn->>DB: participants/sender left, delete locations/sender
    Note over DB: sos/id status active (untouched)
    DB-->>MA: incident still active, activation pin shown
    alt host ends
        HA->>HA: End SOS, confirm again
        HA->>Fn: endSOS(id, resolved, hostConfirmed true)
        Fn->>DB: Txn active to resolved, endedByRole host
    else sender rejoins and resolves (U-05)
        SA->>Fn: rejoinRoom then endSOS(id, resolved)
        Fn->>DB: Txn active to resolved, endedByRole sender
    end
    DB-->>MA: final status
```

## Requirement-focused system architecture

Leave path and incident path are disjoint.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        SA["Sender app"]
        HA["Host app: End SOS with confirmation"]
        MA["Member apps"]
    end
    subgraph GCP["Trusted backend"]
        Leave["Cloud Functions: leaveRoom"]
        EndCmd["Cloud Functions: endSOS"]
        Part[("RTDB: participants, locations")]
        Sos[("RTDB: sos/id")]
    end
    SA -->|"leave"| Leave
    Leave -->|"left, delete own location"| Part
    Leave -.->|"never touches"| Sos
    HA -->|"endSOS hostConfirmed"| EndCmd
    EndCmd -->|"final status"| Sos
    Sos -->|"visible while active"| MA
```

## State and data

- SOS_INCIDENT unchanged by PARTICIPATION changes ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Host offline | Incident stays active until host returns, sender rejoins and resolves, or room ends |
| Sender rejoins | Can resolve as sender (Proposed) |

## Interfaces and contracts

- `leaveRoom` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)); `endSOS` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-39** (direct): the sender leaving keeps the incident active and the host can end it.
- Emulator: leave with active incident; status unchanged; host end with flag succeeds.

## Open questions and feasibility gates

- [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns).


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
| U-05 | Can an SOS sender with Left participation still resolve own SOS? | SOS-05, SOS-10 vs ROOM-12 | Decision required | Sender who left cannot read the incident; resolution path unclear | Sender rejoins (no checks, ROOM-05) then ends; host can always end with confirmation | Owner confirmation | Owner | M3 |
| U-08 | SOS emergency type list | SOS-01 | Decision required | Type selector cannot be finalized | Short fixed list (values **TBD** by owner) plus "Other" | Owner | Owner | M3 |
| U-09 | Push notification on SOS resolution | SOS-06, SOS-08 | Proposed | Members with app closed learn resolution only on next open | v1: RTDB status only; notification opens current state | Owner confirmation | Owner | M3 |
| U-10 | Stale-location display threshold | LOC-03, PRD §11 | TBD | "Last updated" state lacks a cut-off | Measure update gaps in M1; choose threshold from data | Device measurements | Eng | M1 |

### Proposed architecture decisions

| ID | Decision | Rationale | Affected |
| --- | --- | --- | --- |
| ADR-07 | `leaveRoom` deletes the leaver's `locations/{uid}` and `presence/{uid}` | Privacy; a left member should not appear live on others' maps | ROOM-12, LOC-01 |
| ADR-09 | Votes, SOS responses, join requests, and verified memberships keyed by `uid` | Natural idempotency on retry (Stack §6) | VOTE-03, SOS-02, ROOM-03 |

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
