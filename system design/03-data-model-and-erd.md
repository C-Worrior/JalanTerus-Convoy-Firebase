# 03 — Data model and ERD

Back to [README](README.md). Sources: [PRD §8-9](../JalanTerus-PRD.md), [Stack §6](../Stack.md). Paths follow the Stack's illustrative layout. Field names are **Proposed** unless the Stack names them; field types in the ERD are indicative logical types, not a schema. RTDB is a JSON tree: it does **not** enforce foreign keys, uniqueness, or cascades. All referential integrity below is maintained by Cloud Functions code and Security Rules.

## 1. Conceptual ERD (whole application)

```mermaid
erDiagram
    USER ||--o{ PUSH_TOKEN : registers
    USER ||--o{ USER_ROOM : "restores via"
    USER ||--o{ ROOM : hosts
    ROOM ||--o{ USER_ROOM : "listed in"
    ROOM ||--|| ROOM_CODE : "resolved by"
    ROOM ||--o| INVITE_LINK : "reachable by"
    ROOM ||--o| DISCOVERY_ENTRY : "indexed by"
    ROOM ||--o{ JOIN_REQUEST : receives
    USER ||--o{ JOIN_REQUEST : submits
    ROOM ||--o{ VERIFIED_MEMBER : verifies
    USER ||--o{ VERIFIED_MEMBER : "verified as"
    ROOM ||--o{ PARTICIPATION : tracks
    ROOM ||--o{ PRESENCE : tracks
    ROOM ||--o{ LATEST_LOCATION : holds
    ROOM ||--o| SHARED_ROUTE : "has current"
    ROOM ||--o{ PROPOSAL : collects
    PROPOSAL ||--o| ROUND : "decided by"
    ROUND ||--|{ ELIGIBLE_VOTER : freezes
    ROUND ||--o{ VOTE : counts
    ELIGIBLE_VOTER ||--o| VOTE : casts
    ROUND ||--o| HOST_DECISION : "may receive"
    ROUND ||--o| SHARED_ROUTE : "publishes version"
    ROOM ||--o{ AI_SESSION : hosts
    AI_SESSION ||--o{ AI_MESSAGE : contains
    AI_MESSAGE ||--o| SPEECH_OBJECT : "voiced by"
    AI_SESSION ||--o{ PLACE_RECOMMENDATION : produces
    PLACE_RECOMMENDATION ||--o| PROPOSAL : "submitted as"
    ROOM ||--o| MUSIC_STATE : has
    ROOM ||--o| VOICE_STATE : has
    VOICE_STATE ||--o{ SPEAKING_EXCEPTION : tracks
    ROOM ||--o{ SOS_INCIDENT : has
    SOS_INCIDENT ||--o{ SOS_RESPONSE : receives
    USER ||--o{ SOS_INCIDENT : sends
    USER ||--o{ COPILOT_SESSION : drives
    COPILOT_SESSION ||--o| JOIN_TOKEN : "has current"
    COPILOT_SESSION ||--o{ COPILOT_PROPOSAL : collects
    COPILOT_SESSION ||--o| COPILOT_ROUTE : shows
```

Relationships Mermaid cannot express precisely:

- `ROUND ||--o| SHARED_ROUTE`: a round publishes **at most one** route version, and only if Approved and the route version still equals `baseRouteVersion`. The route also has versions from `setInitialRoute` with no round.
- `ELIGIBLE_VOTER ||--o| VOTE`: a vote may exist only for a `uid` present in the frozen list; enforced by the backend in a transaction, not by structure.
- `COPILOT_SESSION ||--o| COPILOT_SLOT`: the single co-pilot is an attribute (`copilotUid`) of the session, not a separate entity; at most one at any time.
- `HOST_DECISION` exists only when the round was AwaitingHost.
- `USER` is a Firebase Auth identity; no `users/{uid}` profile record is required beyond push tokens.

## 2. Logical-to-physical mapping

| Entity | Physical location (key) | Client read | Client write | Canonical / derived |
| --- | --- | --- | --- | --- |
| USER | Firebase Auth (`uid`) | own | via Auth | Canonical |
| PUSH_TOKEN | `users/{uid}/pushTokens/{tokenKey}` | owner | owner | Canonical |
| ROOM | `rooms/{roomId}/meta` | active members | backend | Canonical |
| ROOM_CODE | `roomCodes/{code}` | none | backend | Derived index |
| INVITE_LINK | `roomInvites/{inviteToken}` (Proposed, [ADR-02](09-decisions-and-open-questions.md#proposed-architecture-decisions)) | none | backend | Derived index |
| DISCOVERY_ENTRY | `discoveryIndex/{roomId}` | none | backend | Derived index |
| JOIN_REQUEST | `rooms/{r}/joinRequests/{uid}` | host; requester own | backend | Canonical |
| VERIFIED_MEMBER | `rooms/{r}/verifiedMembers/{uid}` | active members; own | backend | Canonical |
| PARTICIPATION | `rooms/{r}/participants/{uid}` | active members; own | backend | Canonical |
| PRESENCE | `rooms/{r}/presence/{uid}` | active members | owner while active | Ephemeral |
| LATEST_LOCATION | `rooms/{r}/locations/{uid}` | active members | owner while active | Ephemeral, latest only |
| USER_ROOM | `userRooms/{uid}/{roomId}` | owner | backend | Derived (restore list) |
| SHARED_ROUTE | `rooms/{r}/route` | active members | backend | Canonical |
| PROPOSAL | `rooms/{r}/proposals/{proposalId}` | active members | backend | Canonical |
| ROUND | `rooms/{r}/rounds/{roundId}/meta` | active members | backend | Canonical |
| ELIGIBLE_VOTER | `rooms/{r}/rounds/{roundId}/eligibleVoters/{uid}` | active members | backend | Canonical, immutable after open |
| VOTE | `rooms/{r}/rounds/{roundId}/votes/{uid}` | active members ([U-07](09-decisions-and-open-questions.md#newly-identified-unknowns)) | backend | Canonical |
| HOST_DECISION | field `hostDecision` in round meta | active members | backend | Canonical |
| AI_SESSION / AI_MESSAGE / PLACE_RECOMMENDATION | `rooms/{r}/aiSessions/{sessionId}` | active members | backend | Canonical |
| SPEECH_OBJECT | Cloud Storage `rooms/{roomId}/ai/{sessionId}/{messageId}.{ext}`; path in message | signed URL only | backend | Derived media |
| MUSIC_STATE | `rooms/{r}/music` | active members | host only | Mirror of host device state |
| VOICE_STATE / SPEAKING_EXCEPTION | `rooms/{r}/voice` | active members | backend | Canonical for permissions |
| SOS_INCIDENT | `rooms/{r}/sos/{incidentId}` | active members | backend | Canonical |
| SOS_RESPONSE | `rooms/{r}/sosResponses/{incidentId}/{uid}` | active members | backend | Canonical |
| COPILOT_SESSION | `copilotSessions/{s}/meta` | driver, current co-pilot | backend | Canonical |
| JOIN_TOKEN | `copilotSessions/{s}/joinToken` | none | backend | Canonical secret |
| COPILOT_PROPOSAL | `copilotSessions/{s}/proposals/{p}` | driver, co-pilot | backend | Canonical |
| COPILOT_ROUTE | `copilotSessions/{s}/route` | driver, co-pilot | driver only | Mirror of driver navigation |

"Active member" = `rooms/{r}/participants/{auth.uid}/status == 'active'` (Stack §6). The Admin SDK bypasses Rules; every "backend" write is `.write: false` for clients.

## 3. Entities by domain

### 3.1 Identity and devices

| Entity | Key | Important attributes | Owner | Lifecycle / retention | Constraints |
| --- | --- | --- | --- | --- | --- |
| USER | `uid` | display name and photo from Google profile | Firebase Auth | Account lifetime; recovery after account loss is **Decision required** ([DR-02](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) | Stable across reinstall (AT-32) |
| PUSH_TOKEN | `tokenKey` | `token`, `createdAt` | user | Removed when FCM reports invalid, or on sign-out (Proposed) | **Proposed deviation:** key is a hash of the token and the token is a value, because RTDB keys cannot contain `.`, `#`, `$`, `[`, `]`, `/`; the Stack shows the token as the key |

### 3.2 Room and membership

| Entity | Key | Important attributes | Lifecycle | Constraints |
| --- | --- | --- | --- | --- |
| ROOM (meta) | `roomId` (push ID) | `name`, `code`, `hostUid`, `hostDisplayName`, `settings.entryMode` (`approvalRequired`, `anyoneWithLink`, `linkDisabled`), `inviteLink`, `status` (`active`, `ended`), `createdAt`, `lastActivityAt`, `activeRoundId` | Active until host `endRoom` or 24 h inactivity; Ended triggers deletion (ROOM-08) | `activeRoundId` changed only by transaction (VOTE-11); no host transfer (ROOM-09) |
| ROOM_CODE | `code` | `roomId` | Deleted at room end | Unique; generated with collision retry; format and length **TBD** |
| INVITE_LINK | `inviteToken` | `roomId` | Deleted when links disabled or room ends (Proposed) | Random, unguessable; distinguishes link entry from code entry ([U-01](09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| DISCOVERY_ENTRY | `roomId` | `geohash`, `lat`, `lng`, `updatedAt` | Written at `createRoom`, rewritten by `updateRoomSettings`, deleted at end | Never readable by clients (ROOM-07); index on `geohash` (Proposed) |
| JOIN_REQUEST | `uid` | `status` (`pending`, `approved`), `requestedAt`, `displayName`, `via` (`discovery`, `code`, `link`), entrant fix `{lat, lng, accuracy, ageMs}`, `distanceM` | Kept until room end (Proposed) | One per user per room; repeat `requestJoin` is idempotent |
| VERIFIED_MEMBER | `uid` | `verifiedAt`, `via` | Survives leave, distance, disconnect; deleted only at room end (ROOM-05, ROOM-08) or by a removal policy (**Decision required** [DR-01](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) | Room-specific; never authorizes another room (ROOM-06) |
| PARTICIPATION | `uid` | `status` (`active`, `left`), `role` (`host`, `member`), `displayName`, `updatedAt` | Active <-> Left; deleted at room end | Controls read access (ROOM-12) |
| PRESENCE | `uid` | `state` (`connected`, `disconnected`), `lastChanged` (server time) | Client `onDisconnect` sets disconnected | Never modifies membership or eligibility |
| LATEST_LOCATION | `uid` | `lat`, `lng`, `heading`, `accuracy`, `ts` (server timestamp, [ADR-03](09-decisions-and-open-questions.md#proposed-architecture-decisions)), `mock` (must be false) | Overwritten every update; removed on leave (Proposed [ADR-07](09-decisions-and-open-questions.md#proposed-architecture-decisions)) and at room end | Latest only, no history (PRD §9) |
| USER_ROOM | `uid/roomId` | `name`, `verifiedAt` | Written at verification; deleted at room end | Lets the app restore rooms on launch without reading `rooms/` |

### 3.3 Route and decisions

| Entity | Key | Important attributes | Lifecycle | Constraints |
| --- | --- | --- | --- | --- |
| SHARED_ROUTE | singleton per room | `version`, `routeId`, `destination {placeId, name, lat, lng}`, `stops[] {placeId, name, lat, lng}` ordered, `origin {lat, lng}`, `polyline`, `etaSec`, `distanceM`, `travelMode` (`DRIVE`, `TWO_WHEELER`), `routeToken?`, `computedAt`, `sourceRoundId?` | Version increments by 1 per publication | Written only by transaction checking `version == baseRouteVersion` (Stack §7); NAV-05 |
| PROPOSAL | `proposalId` | `source` (`member`, `ai`), `proposerUid?`, `aiSessionId?`, `change {type, place}`, `createdAt`, `roundId` | Room lifetime | `change.type` set is Proposed: `setDestination`, `addStop`, `removeStop` ([U-12](09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| ROUND | `roundId` | `proposalId`, `status` (`open`, `approved`, `rejected`, `awaitingHost`, `kept`), `mode` (`timed`, `free`), `durationSec`, `openedAt`, `expiresAt`, `closedAt`, `closedBy` (`deadline`, `host`), `tally {accept, reject}`, `baseRouteVersion`, `awaitingHostExpiresAt?`, `applyStatus?` (`applying`, `applied`, `applyFailed`), `applyAttempts`, `appliedRouteVersion?` | Closes once; history kept until room end | One active (open or awaitingHost) per room; `durationSec` 15-120, default 30 |
| ELIGIBLE_VOTER | `uid` | `true` | Written once at open | Snapshot of verified members with active participation at open (VOTE-02) |
| VOTE | `uid` | `choice` (`accept`, `reject`), `acceptedAt` (server) | Immutable once written (VOTE-03) | At most one per uid per round; retry with same choice is a no-op; different choice rejected |
| HOST_DECISION | round field | `decision` (`approve`, `keep`), `decidedAt`, `decidedBy` | Once | Only from awaitingHost before `awaitingHostExpiresAt` (VOTE-08, VOTE-12) |

### 3.4 AI assistant

| Entity | Key | Important attributes | Lifecycle | Constraints |
| --- | --- | --- | --- | --- |
| AI_SESSION | `sessionId` | `status` (`active`, `closed`), `startedBy`, `stage` (`category`, `preferences`, `recommended`), `createdAt` | Active until closed or room end; one active per room is Proposed ([U-11](09-decisions-and-open-questions.md#newly-identified-unknowns)) | Category asked before preferences (AI-02) |
| AI_MESSAGE | `messageId` under session | `author` (`member`, `assistant`), `authorUid?`, `text`, `createdAt`, `speechPath?` | Deleted at room end | Text is canonical; speech optional per message |
| PLACE_RECOMMENDATION | `recommendationId` under session | `placeId` (from Places), `name`, `description` (from model, labelled), verified place fields only from Places, `proposalId?`, `roundId?` | Deleted at room end | Must have a resolvable `placeId` before proposal (AI-09) |
| SPEECH_OBJECT | Storage object path | audio bytes; format **TBD** (S2) | Generated once per assistant message; folder deleted at room end | No client Storage access; signed URL lifetime **TBD** |

### 3.5 Music, voice, SOS, Co-Pilot

| Entity | Key | Important attributes | Lifecycle | Constraints |
| --- | --- | --- | --- | --- |
| MUSIC_STATE | singleton per room | `playlistUrl`, `trackName`, `artistName`, `isPlaying`, `updatedAt` | Deleted at room end | No tokens or account data (MUSIC-05, PRD §9) |
| VOICE_STATE | singleton per room | `enabled`, `muteAll`, `exceptions/{sessionKey}: true`, `livekitRoomName` | Deleted at room end | Effective member publish permission = enabled AND (NOT muteAll OR exceptions non-empty) ([ADR-05](09-decisions-and-open-questions.md#proposed-architecture-decisions)) |
| SOS_INCIDENT | `incidentId` | `senderUid`, `senderName`, `type` (list **TBD** [U-08](09-decisions-and-open-questions.md#newly-identified-unknowns)), `activationLocation {lat, lng, accuracy, ts}`, `status` (`active`, `resolved`, `cancelled`), `createdAt`, `endedAt?`, `endedBy?`, `endedByRole?` (`sender`, `host`) | Active until sender or host ends; never by time or disconnect; deleted at room end | Multiple concurrent per room (SOS-08) |
| SOS_RESPONSE | `incidentId/uid` | `seenAt?`, `helpingAt?`, `navigatingAt?` | Deleted at room end | Responses never change incident status |
| COPILOT_SESSION | `sessionId` | `driverUid`, `copilotUid?`, `status` (`openSlot`, `occupied`, `ended`), `tokenVersion`, `createdAt` | Retention after End **TBD** ([U-04](09-decisions-and-open-questions.md#newly-identified-unknowns)) | At most one co-pilot |
| JOIN_TOKEN | singleton per session | random token | Cleared on claim and on end; reissued when slot frees (CP-07) | Never client-readable |
| COPILOT_PROPOSAL | `proposalId` | `proposerUid`, `change`, `status` (`pending`, `approved`, `declined`, `superseded`), `createdAt`, `decidedAt?` | Session lifetime | Applies only after driver tap (CP-04) |
| COPILOT_ROUTE | singleton per session | `destination`, `stops[]`, `version`, `updatedAt` | Session lifetime | Written by driver app only |

### 3.6 Device-local state (never shared)

SOS popup dismissal (SOS-04); member's music listening choice and group-music mute (MUSIC-03); AI audio mute (AI-08); personal Navigation SDK session including recovery, private, and SOS navigation (NAV-03, NAV-04); individual microphone choice (also reflected as LiveKit track mute); pending-command UI state; Spotify host tokens (host phone only).

## 4. Atomicity, idempotency, and uniqueness

| Operation | Mechanism (Proposed) | Guarantees |
| --- | --- | --- |
| Claim active round | Transaction on `rooms/{r}/meta/activeRoundId`: null -> roundId | One active round (VOTE-11); loser gets `ROUND_BUSY` with current id |
| Cast vote / finalize | Both run transactions on `rooms/{r}/rounds/{roundId}` (meta + eligibleVoters + votes, at most ~20 voters) | Votes and finalization serialize; no vote accepted after status leaves `open` or after `expiresAt` |
| Publish route | Transaction on `rooms/{r}/route`: write only if `version == baseRouteVersion`, then `version + 1` | No overwrite of a newer route; repeated apply for a round is a no-op |
| Release round slot | Transaction on `activeRoundId`: roundId -> null only if equal | Late/duplicate tasks cannot clear a newer round |
| Claim Co-Pilot slot | Transaction on `copilotSessions/{s}`: token matches, `copilotUid` null, not ended -> set uid, clear token | One co-pilot; used token cannot reclaim (CP-07) |
| End SOS | Transaction on `sos/{id}`: active -> resolved/cancelled | Single final status |
| Verify member | Multi-path update: `verifiedMembers`, `participants`, `userRooms`, `joinRequests` | Repeat request returns existing result |
| End room | Phase 1 set `meta/status = ended`; phase 2 multi-path delete of room subtree, `roomCodes`, `roomInvites`, `discoveryIndex`, members' `userRooms` entries; then delete Storage folder ([ADR-08](09-decisions-and-open-questions.md#proposed-architecture-decisions)) | Idempotent; re-run completes partial deletes |

## 5. Listener boundaries and query patterns

- Clients subscribe per subtree: `meta`, `participants`, `presence`, `locations`, `route`, the active round (`rounds/{activeRoundId}`), `sos`, `sosResponses`, `music`, `voice`, the active AI session. They never listen to `rooms/` or `copilotSessions/` as a whole (Stack §6). Reading `rooms/{r}` in one listener would fail anyway, because `joinRequests` has narrower rules.
- The host additionally listens to `joinRequests`.
- Round history: listen to the active round by id; show recent outcomes with a bounded query (`limitToLast`, Proposed).
- `discoveryIndex` is queried only by the backend with geofire-common geohash ranges (`.indexOn: ["geohash"]`, Proposed), then filtered by true distance (about 200 m) and the host's live fix ([U-13](09-decisions-and-open-questions.md#newly-identified-unknowns)).
- `sweepExpiredRooms` enumerates Active rooms through `discoveryIndex` keys (one per Active room) rather than reading `rooms/` ([ADR-04](09-decisions-and-open-questions.md#proposed-architecture-decisions)). Inactivity = now minus the latest of `meta/lastActivityAt`, newest `locations/*/ts`, newest `presence/*/lastChanged` ([U-03](09-decisions-and-open-questions.md#newly-identified-unknowns)).

## 6. Deliberate denormalization

| Copy | Of | Why | Kept consistent by |
| --- | --- | --- | --- |
| `meta.code`, `roomCodes/{code}` | room code | Lookup by code without scanning rooms | `createRoom`, `endRoom` |
| `participants/{uid}.displayName`, `meta.hostDisplayName` | Google profile name | Markers and discovery results without reading profiles | Set at verification; not updated (Assumption) |
| `userRooms/{uid}/{roomId}.name` | room name | Restore list readable by a Left member who cannot read `meta` | `requestJoin`, `approveJoin`, `endRoom` |
| `round.tally` | count of votes | Readable outcome without client tallying | Finalization transaction |
| `discoveryIndex/{roomId}` lat/lng | host location at index time | Backend-only proximity search | `createRoom`, `updateRoomSettings` |

## 7. Retention and deletion

| Data | Retention | Source |
| --- | --- | --- |
| Locations | Latest only; removed on leave (Proposed) and at room end | PRD §9 Adopted default |
| All room-scoped data, verified memberships, AI text and audio | Deleted when room ends | ROOM-08 |
| Walkie-Talkie audio | Never recorded | PRD §9 |
| Push tokens | Until invalid or sign-out | Stack §9.4 |
| Co-Pilot sessions | **TBD** ([U-04](09-decisions-and-open-questions.md#newly-identified-unknowns)); Proposed: delete at `endCopilot` | — |
| Analytics | **Decision required** ([DR-08](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) | PRD §9 |

Backups: the sources do not specify RTDB backups. Enabling automated backups would retain room data beyond room end and conflict with the deletion default unless backup retention is bounded; treat as **Decision required** if proposed ([U-22](09-decisions-and-open-questions.md#newly-identified-unknowns)).
