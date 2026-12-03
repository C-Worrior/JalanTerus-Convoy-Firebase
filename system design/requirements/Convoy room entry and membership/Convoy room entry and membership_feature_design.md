# Convoy room entry and membership — feature design (ROOM-01 to ROOM-12)

Feature-level view of the whole room capability: one end-to-end sequence and one architecture diagram covering every room requirement. Detailed per-requirement designs are in this folder: [ROOM-01](ROOM-01.md) · [ROOM-02](ROOM-02.md) · [ROOM-03](ROOM-03.md) · [ROOM-04](ROOM-04.md) · [ROOM-05](ROOM-05.md) · [ROOM-06](ROOM-06.md) · [ROOM-07](ROOM-07.md) · [ROOM-08](ROOM-08.md) · [ROOM-09](ROOM-09.md) · [ROOM-10](ROOM-10.md) · [ROOM-11](ROOM-11.md) · [ROOM-12](ROOM-12.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Convoy room entry and membership |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.2; rules 1-2 in §5.1; §8 state model; §9; §13; §16 D-01, D-03, D-10 |
| Stack source | [Stack.md](../../../Stack.md) §5 (room commands), §6 (RTDB paths, Rules, discovery), §8 (proximity thresholds) |
| Overall status | Confirmed core capability; ROOM-07 to ROOM-12 are adopted defaults |

| ID | Requirement (PRD wording, shortened only where marked) | Status |
| --- | --- | --- |
| ROOM-01 | Allow a host to create a room and users to find or access it through nearby discovery, a room code, or an invitation link. Invitation links use Android App Links on a project-controlled domain, with a custom-scheme fallback. Firebase Dynamic Links must not be used. A link opens the app only if it is installed. | Confirmed |
| ROOM-02 | Enforce distance of at most 100 metres from the host for every first-time entrant. Show a clear move-closer message when the requirement is not met. | Confirmed |
| ROOM-03 | Support host approval of individual requests and Accept All for pending requests. | Confirmed |
| ROOM-04 | Support Approval Required, Anyone with the Link, and Link Access Disabled invitation settings. The first two retain first-join proximity enforcement; disabling links stops new link-based entry. | Confirmed; channel semantics U-01 |
| ROOM-05 | Persist verified membership for that room. Returning members do not repeat proximity validation or approval. | Confirmed; removal DR-01 |
| ROOM-06 | Restore current room information after reconnection. Verification for one room must not authorize first entry into another. | Confirmed |
| ROOM-07 | Nearby discovery runs only through trusted backend lookup; returns room name, code, host display name for Active rooms whose host is within about 200 m; never host coordinates; index unreadable by clients. | Adopted default |
| ROOM-08 | A room is Active or Ended. Host can end it any time; it ends automatically after 24 hours without member presence or location activity. Ending deletes shared data including verified memberships. | Adopted default |
| ROOM-09 | No host transfer in v1. If the host leaves or disconnects the room continues; timed rounds still close; host-only actions wait; UI shows host offline. Only End Room ends the room. | Adopted default |
| ROOM-10 | First-join validation needs host and entrant fixes no older than 30 s, accuracy 50 m or better, distance at most 100 m; otherwise a retry state. Thresholds are configurable constants. | Adopted default |
| ROOM-11 | Google Sign-In through Firebase Authentication before any room or Co-Pilot action; stable user ID for verification and vote deduplication. | Adopted default; recovery DR-02 |
| ROOM-12 | A member who leaves has Left status and cannot read live locations, route, rounds, or SOS until they rejoin; rejoin uses verification, no proximity or approval. | Adopted default |

## Purpose and scope

- **User need:** a host gathers people at the meeting point; only people physically there can join for the first time; once verified, members can drop out, lose signal, or leave and come back without repeating checks; trip data disappears when the trip ends.
- **Actors:** host; entrant (first-time joiner); returning member; Firebase Auth; Cloud Functions (`rooms` and `maintenance` handlers); Security Rules; Cloud Scheduler; Firebase Hosting (App Links); Cloud Storage (deletion of AI audio at room end).
- **Triggers:** first room action (sign-in); Create Room; settings change; Nearby Rooms / code / link; host Approve / Accept All; Leave / Rejoin; reconnect or app launch; host disconnect; End Room or 24 h inactivity.
- **Preconditions:** Google account; location permission; host's TripLocationService writing a fresh fix at the meeting point (Assumption A-03).
- **Postconditions:** an Active room whose verified members, participation, and presence are stored separately; read access tied to Active participation; all room data deleted at end.
- **Out of scope:** host transfer; host removal of verified members (DR-01, not designed); deferred deep links for uninstalled apps; proving location truth (spoofing limit, DR-10); Co-Pilot access (separate root).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Every callable needs a verified Firebase ID token; identity = `auth.uid`; client-supplied IDs ignored. Solo navigation needs no sign-in (Assumption). | ROOM-11 | Cloud Functions guards, Rules |
| R2 | Any signed-in user can create a room and becomes host; `meta.hostUid` never changes. | ROOM-01, ROOM-09 | `createRoom` |
| R3 | Room code unique among Active rooms (format TBD). Link = `https://{AppLinksDomain}/r/{inviteToken}` with a custom-scheme fallback; token separate from code (**Proposed**, ADR-02). | ROOM-01, ROOM-04 | `createRoom`, `updateRoomSettings` |
| R4 | First join from **any** channel requires both fixes to pass: age ≤ 30 s (entrant `ageMs` from monotonic clock, host `now − ts` server time), accuracy ≤ 50 m, not mock; then distance ≤ 100 m (inclusive). Host fix is read from RTDB, never taken from the entrant. Response does not reveal distance (Proposed). | ROOM-02, ROOM-10 | `requestJoin` + `lib/geo` |
| R5 | Entry settings: Approval Required = proximity + approval; Anyone with the Link = proximity only; Link Access Disabled = link entry rejected. Per-channel behaviour for code/discovery per **Proposed** U-01. Only the host changes settings. | ROOM-04 | `updateRoomSettings`, `requestJoin` |
| R6 | Only the host approves; approval does not repeat proximity (U-26); Accept All approves requests pending when read. | ROOM-03 | `approveJoin`, `acceptAll` + `requireHost` |
| R7 | Discovery: backend-only index, geohash ranges + true distance ≤ about 200 m, re-check host's live fix (exclude stale, U-13); returns name, code, host name only. Index `.read/.write: false`. | ROOM-07 | `findNearbyRooms`, Rules |
| R8 | Verified membership persists through leave, distance, disconnect; deleted only at room end. `rejoinRoom` checks verification only; `requestJoin` by a verified user short-circuits. Verification in room A never helps in room B. | ROOM-05, ROOM-06 | `rejoinRoom`, `requestJoin` |
| R9 | Reads of `meta`, `locations`, `presence`, `route`, `proposals`, `rounds`, `sos`, `sosResponses`, `music`, `voice`, `aiSessions` require participation `active`. Leaving sets Left and deletes own location/presence (**Proposed**, ADR-07); never touches verification, votes, eligibility, or SOS. | ROOM-12 | Rules, `leaveRoom` |
| R10 | Disconnect changes only presence. On launch the app restores rooms from `userRooms/{uid}`. | ROOM-06 | App, RTDB `onDisconnect` |
| R11 | Host offline: room continues; deadlines are server-side; host-only commands stay `requireHost`; UI shows host offline from presence or Left participation. | ROOM-09 | Presence + server tasks |
| R12 | End: host `endRoom` or hourly sweep when inactivity ≥ 24 h (inactivity = latest of `lastActivityAt`, newest location `ts`, newest presence change, U-03). Two-phase: set `status = ended`, then idempotent delete of room subtree, indexes, `userRooms` entries, Storage folder (ADR-08). | ROOM-08 | `endRoom`, `sweepExpiredRooms` |

## Happy-path sequence

One room lifecycle covering all twelve requirements, from sign-in to deletion.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant EA as Entrant or member app
    participant AU as Firebase Auth
    participant HS as Firebase Hosting
    participant Fn as Cloud Functions
    participant DB as RTDB with Rules
    participant SC as Cloud Scheduler
    participant ST as Cloud Storage
    Note over HA,AU: ROOM-11 sign in before any room action
    HA->>AU: Google credential via Credential Manager
    AU-->>HA: uid, ID token
    EA->>AU: Google credential
    AU-->>EA: uid, ID token
    Note over H,DB: ROOM-01 and ROOM-04 create the room and choose entry setting
    H->>HA: Create Room(name, entry setting)
    HA->>Fn: createRoom(name, entryMode, fix)
    Fn->>DB: meta, roomCodes, roomInvites, discoveryIndex, host verifiedMembers, participants, userRooms
    Fn-->>HA: roomId, code, inviteLink
    HA->>DB: own location writes at meeting point (LOC-01)
    Note over EA,Fn: ROOM-07 discovery, or code, or link
    alt nearby discovery
        EA->>Fn: findNearbyRooms(fix)
        Fn->>DB: geohash ranges, host live fix re-check
        Fn-->>EA: name, code, host display name (no coordinates)
    else room code
        EA->>EA: user types code
    else invitation link
        EA->>HS: App Link verification (assetlinks.json)
        HS-->>EA: app opens with inviteToken
    end
    Note over EA,DB: ROOM-10 and ROOM-02 first-join validation
    EA->>Fn: requestJoin(roomRef, via, fix with ageMs, isMock)
    Fn->>DB: resolve room, read verifiedMembers/uid, locations/hostUid
    alt fix stale, inaccurate, or mock
        Fn-->>EA: LOCATION_STALE, LOCATION_INACCURATE, LOCATION_MOCK, or HOST_LOCATION_UNAVAILABLE
    else distance over 100 m
        Fn-->>EA: TOO_FAR, move closer
    else link used while links disabled
        Fn-->>EA: LINKS_DISABLED
    else valid and approval required
        Fn->>DB: joinRequests/uid pending
        Fn-->>EA: pending
        Note over H,DB: ROOM-03 host approval
        H->>HA: Approve or Accept All
        HA->>Fn: approveJoin(uid) or acceptAll
        Fn->>DB: verifiedMembers, participants active, userRooms, request approved
    else valid and no approval needed
        Fn->>DB: verifiedMembers, participants active, userRooms
        Fn-->>EA: verified
    end
    Note over EA,DB: ROOM-12 and ROOM-05 leave, lose access, rejoin from far away
    EA->>Fn: leaveRoom(roomId)
    Fn->>DB: participants left, delete own location and presence
    EA->>DB: read rooms/r/locations
    DB-->>EA: PERMISSION_DENIED
    EA->>Fn: rejoinRoom(roomId) from 5 km away
    Fn->>DB: verifiedMembers/uid exists, participants active
    Note over EA,DB: ROOM-06 reconnect restores state, other rooms need full checks
    EA->>DB: reconnect, presence connected, re-register onDisconnect
    DB-->>EA: current meta, route version, active round, SOS
    EA->>Fn: requestJoin(room B, fix)
    Fn-->>EA: full first-join checks for room B
    Note over HA,DB: ROOM-09 host offline, room continues
    HA--xDB: connection lost, onDisconnect presence disconnected
    DB-->>EA: host offline banner, host-only actions disabled
    Note over HA,ST: ROOM-08 end by host or by 24 h inactivity
    alt host ends room
        H->>HA: End Room
        HA->>Fn: endRoom(roomId)
    else no activity for 24 h
        SC->>Fn: sweepExpiredRooms (hourly)
        Fn->>DB: enumerate discoveryIndex keys, read activity timestamps
    end
    Fn->>DB: meta/status ended
    DB-->>EA: Room ended
    Fn->>DB: delete room subtree, roomCodes, roomInvites, discoveryIndex, userRooms entries
    Fn->>ST: delete rooms/roomId folder
```

## Requirement-focused system architecture

Whole room slice: two device roles, the trusted room handlers, backend-only indexes, and the Rules that tie reads to Active participation.

```mermaid
flowchart LR
    subgraph Device["Devices (untrusted)"]
        HA["Host app: create, settings, approve, end"]
        EA["Entrant or member app: discover, join, leave, rejoin, restore"]
        LocSvc["TripLocationService: own location, presence"]
        CM["Credential Manager"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        AU["Firebase Auth"]
        Rooms["Cloud Functions: rooms (createRoom, updateRoomSettings, findNearbyRooms, requestJoin, approveJoin, acceptAll, leaveRoom, rejoinRoom, endRoom)"]
        Maint["Cloud Functions: sweepExpiredRooms"]
        Geo["lib/geo, geofire-common: freshness, accuracy, distance"]
        Rules["Security Rules: active-member reads, owner writes"]
        Meta[("RTDB: meta, joinRequests, verifiedMembers, participants")]
        Live[("RTDB: locations, presence")]
        Idx[("RTDB: roomCodes, roomInvites, discoveryIndex (backend only)")]
        UR[("RTDB: userRooms/uid")]
        Sched["Cloud Scheduler: hourly"]
        ST[("Cloud Storage: rooms/r/ai")]
        HS["Firebase Hosting: assetlinks.json"]
    end
    CM -->|"Google credential"| AU
    AU -->|"uid, ID token"| EA
    HA -->|"room commands with ID token"| Rooms
    EA -->|"join, leave, rejoin with ID token"| Rooms
    LocSvc -->|"own location and presence"| Rules
    Rules -->|"valid writes"| Live
    Rooms -->|"fix checks"| Geo
    Live -->|"host fix"| Rooms
    Rooms -->|"room, membership, requests"| Meta
    Rooms -->|"code, invite token, geohash"| Idx
    Rooms -->|"restore entries"| UR
    Sched -->|"trigger"| Maint
    Idx -->|"Active room keys"| Maint
    Live -->|"activity timestamps"| Maint
    Maint -->|"status ended, delete"| Meta
    Maint -->|"delete audio folder"| ST
    Meta -->|"reads only when active"| Rules
    Rules -->|"room state listeners"| EA
    UR -->|"owner read: rooms to restore"| EA
    HS -.->|"App Link verification"| EA
```

## State and data

| Entity | Path | Kind | Writer | Lifecycle | Requirement |
| --- | --- | --- | --- | --- | --- |
| USER | Firebase Auth `uid` | Canonical | Firebase Auth | Account lifetime; recovery DR-02 | ROOM-11 |
| ROOM (meta): `name`, `code`, `hostUid`, `hostDisplayName`, `settings.entryMode`, `inviteLink`, `status`, `createdAt`, `lastActivityAt`, `activeRoundId` | `rooms/{r}/meta` | Canonical | Cloud Functions | Active -> Ended -> deleted | ROOM-01, 04, 08, 09 |
| ROOM_CODE / INVITE_LINK / DISCOVERY_ENTRY | `roomCodes/{code}`, `roomInvites/{token}`, `discoveryIndex/{r}` | Derived, backend-only | Cloud Functions | Deleted at end (invite also when links disabled) | ROOM-01, 04, 07 |
| JOIN_REQUEST: `status`, `via`, entrant fix, `distanceM` | `rooms/{r}/joinRequests/{uid}` | Canonical | Cloud Functions | Until room end | ROOM-02, 03, 10 |
| VERIFIED_MEMBER | `rooms/{r}/verifiedMembers/{uid}` | Canonical | Cloud Functions | Survives leave/disconnect; deleted at end | ROOM-05 |
| PARTICIPATION: `status` active/left, `role`, `displayName` | `rooms/{r}/participants/{uid}` | Canonical | Cloud Functions | Active <-> Left | ROOM-12 |
| PRESENCE / LATEST_LOCATION | `rooms/{r}/presence/{uid}`, `locations/{uid}` | Ephemeral | Owner (Rules) | Removed on leave (Proposed) and end | ROOM-06, 09, 10 |
| USER_ROOM: `name`, `verifiedAt` | `userRooms/{uid}/{r}` | Derived restore list | Cloud Functions | Deleted at end | ROOM-05, 06 |

State machines (PRD §8): Room Active -> Ended; Membership Unverified -> Pending Approval -> Verified; Participation Active <-> Left; Presence Connected <-> Disconnected — each held in a separate record so presence cleanup never removes verification. Entity detail: [03 §3.2](../../03-data-model-and-erd.md#32-room-and-membership); retention: [03 §7](../../03-data-model-and-erd.md#7-retention-and-deletion).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Sign-in cancelled / no account | ROOM-11 | Room and Co-Pilot disabled; Solo available | Signed out |
| `createRoom` retried | ROOM-01 | Client request ID returns the same room (Proposed) | One room |
| Code collision | ROOM-01 | Regenerate inside `createRoom` | Unique code |
| Entrant fix stale/inaccurate/mock | ROOM-10 | Specific `LOCATION_*` retry state | No membership change |
| Host fix missing/stale (host app stopped) | ROOM-02, 10 | `HOST_LOCATION_UNAVAILABLE`; ask host to keep app open / exempt battery | No membership change |
| Entrant over 100 m | ROOM-02 | `TOO_FAR`, move-closer message | No membership change |
| Old or disabled link | ROOM-04 | `LINKS_DISABLED` / `ROOM_NOT_FOUND` | Unchanged |
| `requestJoin` / approve retried | ROOM-02, 03 | Idempotent: existing pending/verified returned | Single record per uid |
| Host offline with pending requests | ROOM-03, 09 | Requests stay pending | Pending |
| No discovery results / host moved | ROOM-07 | Empty list, offer code; host re-indexes via settings | Unchanged |
| Code or discovery scanning | ROOM-01, 07 | Rate limits Decision required (DR-05) | — |
| Reconnect during open round | ROOM-06 | Vote only if on frozen list and before `expiresAt` | RTDB state |
| Rejoin or open after room ended | ROOM-05, 08 | `ROOM_NOT_FOUND`; "room ended or not available" (U-14) | Deleted |
| Partial deletion / sweep failure | ROOM-08 | Idempotent re-run; worst case end about 25 h after last activity | Status ended |
| Leaver on a frozen voter list or with active SOS | ROOM-12 | Still eligible; SOS stays active (U-05, U-06) | Unchanged |
| Spoofed coordinates | ROOM-02 | Not detectable in general; documented limit (DR-10) | — |

## Interfaces and contracts

| Command / interface | Caller | Key checks | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| Firebase Auth Google sign-in | App | — | `AUTH_REQUIRED` on callables without token | ROOM-11 |
| `createRoom(name, entryMode, fix)` | Any signed-in user | Fix valid | `LOCATION_*` | ROOM-01 |
| `updateRoomSettings(roomId, entryMode?, fix?)` | Host | `requireHost` | `NOT_HOST`, `ROOM_ENDED` | ROOM-04, 07 |
| `findNearbyRooms(fix)` | Signed-in user | Fix valid; ≤ about 200 m; host live fix | `LOCATION_*`, `RATE_LIMITED` | ROOM-07 |
| `requestJoin(roomRef, via, fix)` | Signed-in user | Verified short-circuit; ROOM-10 fixes; ≤ 100 m; entry setting | `ROOM_NOT_FOUND`, `LINKS_DISABLED`, `TOO_FAR`, `LOCATION_*`, `HOST_LOCATION_UNAVAILABLE` | ROOM-01, 02, 04, 06, 10 |
| `approveJoin(roomId, uid)`, `acceptAll(roomId)` | Host | `requireHost`; idempotent | `NOT_HOST`, `ROOM_ENDED` | ROOM-03 |
| `leaveRoom(roomId)` / `rejoinRoom(roomId)` | Member | Verified for rejoin | `NOT_VERIFIED`, `ROOM_NOT_FOUND` | ROOM-05, 12 |
| `endRoom(roomId)` / `sweepExpiredRooms` (scheduled) | Host / scheduler | `requireHost` / 24 h inactivity | `NOT_HOST` | ROOM-08 |
| Presence write + `onDisconnect` | Owner | Rules | `PERMISSION_DENIED` | ROOM-06, 09 |
| Hosting `/.well-known/assetlinks.json` | Android OS | Release signing fingerprints | — | ROOM-01 |

Full contracts: [04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle), [04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join), [04 §11](../../04-interfaces-and-command-contracts.md#11-maintenance), [04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| ROOM-01 | AT-02 | Emulator: `createRoom` writes all records, code unique; device: App Link and custom-scheme fallback |
| ROOM-02 | AT-02 | Unit: haversine at 99/100/101 m; emulator: link entrant at 101 m denied, host fix absent; device: phones at meeting point and about 200 m away |
| ROOM-03 | AT-03; supporting AT-27 | Emulator: Accept All with three pending, mid-command arrival stays pending, non-host denied |
| ROOM-04 | AT-03 | Emulator: setting x channel matrix once U-01 confirmed; old token rejected |
| ROOM-05 | AT-04 | Emulator: rejoin with links disabled succeeds; unverified gets `NOT_VERIFIED`; device: rejoin far away |
| ROOM-06 | AT-04 | Emulator: offline/online restores route version; room B gets full checks; device: airplane-mode toggle, restore time recorded (TBD) |
| ROOM-07 | AT-28 | Unit: geohash bounds; Rules: index denied; emulator: ended room and stale-host room absent |
| ROOM-08 | AT-29 | Emulator: sweep at 23 h 59 m keeps, 24 h ends; location-only activity keeps room; Storage folder removed |
| ROOM-09 | AT-30 | Emulator: host disconnected, task finalizes, member `endVote` rejected; device: host airplane mode |
| ROOM-10 | AT-31; supporting AT-02 | Unit: 30 s / 50 m boundaries, mock; Rules: client `ts` or `mock: true` rejected; device: mock-location app |
| ROOM-11 | AT-32 | Auth emulator: unauthenticated callable rejected; device: reinstall keeps UID and rooms |
| ROOM-12 | AT-33 | Rules: each subtree denied for Left, allowed for Active; emulator: location removed on leave |

## Open questions and feasibility gates

- [U-01](../../09-decisions-and-open-questions.md#newly-identified-unknowns) entry-channel semantics and who may share links; [U-20](../../09-decisions-and-open-questions.md#newly-identified-unknowns) decline/expiry of pending requests; [U-26](../../09-decisions-and-open-questions.md#newly-identified-unknowns) proximity at approval time.
- [U-03](../../09-decisions-and-open-questions.md#newly-identified-unknowns) inactivity detection; [U-13](../../09-decisions-and-open-questions.md#newly-identified-unknowns) discovery with stale host fix; [U-14](../../09-decisions-and-open-questions.md#newly-identified-unknowns) room-ended UX; [U-19](../../09-decisions-and-open-questions.md#newly-identified-unknowns) mock reporting; [U-22](../../09-decisions-and-open-questions.md#newly-identified-unknowns) backups vs deletion; [U-24](../../09-decisions-and-open-questions.md#newly-identified-unknowns) route origin with host offline; [U-05](../../09-decisions-and-open-questions.md#newly-identified-unknowns), [U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns) leaver's SOS and vote.
- [DR-01](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) host removal of members; [DR-02](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) identity recovery; [DR-05](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) rate limits; [DR-10](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) spoofing accepted as a limit.
- [C-02](../../09-decisions-and-open-questions.md#conflicts-between-sources) PRD §13 still calls thresholds undecided.
- [ADR-02](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) invite token, [ADR-03](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) server timestamps, [ADR-04](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) sweep enumeration, [ADR-07](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) delete location on leave, [ADR-08](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) two-phase end.
- App Links domain, room code format, and Firebase project names TBD ([07](../../07-deployment-and-environments.md)); S5 for task timing when host is offline.
