# JalanTerus: Technology Stack and AI Implementation Guide

| Field | Value |
| --- | --- |
| Version | 1.1 |
| Prepared | 3 December 2026, Asia/Kuala_Lumpur; revised 3 December 2026 to match PRD 1.1 adopted defaults |
| Product requirements | [JalanTerus-PRD.md](JalanTerus-PRD.md) |
| Platform | Native Android |
| Purpose | Explain the recommended stack, component responsibilities, implementation boundaries, and validation work to developers and AI coding assistants. |
| Status | Recommended technical baseline, accepted for documentation; provider integrations and deployment configuration still require validation. |

## 1. Read this before implementing

Read the PRD for product behaviour and this file for the recommended technical approach. Follow applicable repository instructions and the owner's latest explicit decisions. This document does not replace the PRD or authorize a change in product scope.

Suggested function names, folders, and database paths below are design examples. They are not existing code or mandatory provider APIs. Adapt them to an existing project rather than creating duplicate infrastructure.

The core recommendation is:

> Build the Android app with Kotlin and Jetpack Compose. Use Firebase Authentication (Google Sign-In) and Realtime Database for identity and shared state, TypeScript Cloud Functions for trusted operations, Cloud Tasks for voting deadlines, Cloud Storage for generated AI speech, Google navigation/place services for travel, ILMU for AI, and Spotify for host music control. Use LiveKit for optional group voice. Host the database and backend in asia-southeast1.

No application code, cloud resources, or provider accounts are created by this document. Exact SDK versions, account entitlements, billing, and supported devices must be checked during setup.

## 2. Technology decisions at a glance

| Layer | Recommended choice | Responsibility | Scope |
| --- | --- | --- | --- |
| Development environment | Android Studio | Android development, builds, emulator, and device debugging | Required |
| Android language | Kotlin | Application logic and Android services | Required |
| UI | Jetpack Compose + Material 3 | Screens, map containers, voting cards, room controls, AI chat, and SOS | Required |
| UI state | ViewModel + Coroutines + StateFlow | Lifecycle-aware state and asynchronous work | Required |
| Screen routing | Navigation Compose | Screen graph plus deep links for SOS notifications and room invitations | Required |
| Android architecture | UI and repository layers | Keep UI separate from Firebase, location, and provider integration code | Recommended baseline |
| In-app navigation | Google Navigation SDK for Android | Map layer, route guidance, and navigation lifecycle | Core; validate route behaviour |
| Place search | Google Places SDK for Android; backend Places API (New) Text Search | Search, autocomplete, place identity, and AI recommendation grounding (AI-09) | Core |
| Convoy route planning | Google Routes API | Generate the selected route and route token where supported | Core; prototype with Navigation SDK |
| Device location | Fused Location Provider + Android location foreground service | Active-trip position and heading updates | Core |
| Identity | Firebase Authentication with Google Sign-In through Android Credential Manager | Stable user IDs for membership, roles, and votes | Required (ROOM-11) |
| Shared state | Firebase Realtime Database, abbreviated RTDB, region asia-southeast1 | Rooms, membership, locations, routes, voting, Co-Pilot, and SOS state | Primary database |
| Access enforcement | RTDB Security Rules + backend checks | Authorize reads/writes and trusted state changes | Required |
| Backend | Cloud Functions for Firebase (2nd gen) using TypeScript, region asia-southeast1 | Trusted commands and external API orchestration | Required; needs the Blaze billing plan to deploy |
| Deadline processing | Cloud Tasks through Firebase task queue functions | Vote finalization at expiresAt and Awaiting Host expiry after 2 minutes | Required for reliable expiry |
| Periodic jobs | Scheduled functions (Cloud Scheduler) | Hourly sweep that ends rooms inactive for 24 hours and deletes their data | Required (ROOM-08) |
| Secrets | Cloud Secret Manager through Functions secret parameters | ILMU, LiveKit, and server-side Google API keys | Required |
| Generated media | Cloud Storage for Firebase, backend-only access | Store AI speech audio once per message; clients receive short-lived signed URLs | Required for AI-08 |
| Discovery geohash | geofire-common (backend) | Geohash encoding and range queries for nearby room discovery | Required (ROOM-07); verify current version |
| Invitation links | Android App Links on a domain served by Firebase Hosting (`assetlinks.json`), custom-scheme fallback | Open room invitations in the app | Required; Firebase Dynamic Links is discontinued |
| Device integrity | Play Integrity API | Reduce tampered clients and location spoofing on room entry | Optional; does not fully prevent spoofing |
| Notifications | Firebase Cloud Messaging, abbreviated FCM | SOS notification attempts and incident deep links | Core |
| AI | ILMU runtime API | Preference conversation, destination recommendations, speech input/output | Core; account/model validation required |
| Music | Spotify Web API + Android App Remote | Host playlist operations and Spotify playback control | Core intent; cross-phone listening is integration-gated |
| QR scanning | Google Code Scanner | Scan Co-Pilot session QR codes | Core |
| QR generation | ZXing core, if needed | Generate a QR image from the session join payload | Small supporting dependency |
| Group voice | LiveKit Cloud + Android SDK | Optional Walkie-Talkie group call and speaking permissions | Optional after core features |
| Local backend testing | Firebase Local Emulator Suite | Exercise supported Firebase services and rules without using production data | Recommended |
| Backend tests | Node built-in test runner (`node:test`) + `@firebase/rules-unit-testing` | Pure business-rule tests (tally, proximity, deadlines) and Security Rules tests against the emulator | Required |

Start with one shared database: RTDB. Cloud Storage holds only generated AI audio files, not application state. Add Firestore or a local database only for a demonstrated requirement. Likewise, add an Android HTTP library only where SDK/callable-function APIs do not cover the selected integration. Keep the first implementation small.

References: [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations), [Firebase database comparison](https://firebase.google.com/docs/database/rtdb-vs-firestore), [Firebase Emulator Suite](https://firebase.google.com/docs/emulator-suite).

## 3. How the components connect

```mermaid
flowchart TD
    App[Android app: Kotlin and Compose] --> Auth[Firebase Authentication]
    App -->|Permitted own location and presence writes| DB[Realtime Database]
    DB -->|Shared state listeners| App
    App -->|Authenticated commands| Backend[TypeScript Cloud Functions]
    Backend -->|Validate and publish| DB
    Backend --> AI[ILMU runtime API]
    Backend --> Routes[Places and Routes services]
    Backend --> Tasks[Cloud Tasks]
    Tasks -->|Retry-safe finalization| Backend
    Scheduler[Cloud Scheduler] -->|Hourly room expiry sweep| Backend
    Backend --> Secrets[Secret Manager]
    Backend --> Storage[Cloud Storage: AI speech]
    Storage -->|Signed URL playback| App
    Backend --> FCM[Firebase Cloud Messaging]
    FCM -->|SOS notification attempts| App
    App --> Nav[Google Navigation and Places SDKs]
    App --> Spotify[Spotify authorization and App Remote]
    App --> Voice[Optional LiveKit audio room]
    Hosting[Firebase Hosting: assetlinks.json] -.->|App Link verification| App
```

Android owns presentation, local navigation, and device interactions. RTDB synchronizes shared state. Trusted backend code owns permissions and authoritative decisions. Provider SDKs do not automatically implement JalanTerus business rules.

LiveKit participant-token generation and administrative operations belong on the backend. Spotify authorization uses a supported OAuth design; the diagram does not imply that host tokens are shared with members.

## 4. Android application structure

Use ViewModels to expose screen state and repositories to hide Firebase and provider details. Compose screens should not calculate authoritative voting results or write privileged shared state directly.

Suggested single-module organization:

```text
JalanTerus/
  settings.gradle.kts
  build.gradle.kts
  gradle/libs.versions.toml
  app/build.gradle.kts
  app/src/main/AndroidManifest.xml
  app/src/main/java/<application-package>/
    JalanTerusApp.kt          Application, Firebase init
    MainActivity.kt           Compose host, Navigation Compose graph, deep links
    core/
      model/                  Shared client models (Room, Member, LocationFix, Route, Round, Sos...)
      location/               TripLocationService (location foreground service), mock-fix detection
      navigation/             Navigation SDK view wrapper, member markers, route drawing
      push/                   FCM service, token registration, notification channels
    data/                     One repository per area: Auth, Room, Location, Vote,
                              Copilot, Sos, Assistant, Music, Voice
    feature/
      home/  solo/  convoy/  voting/  copilot/  assistant/  music/  sos/
      voice/                  Optional group-call feature
    ui/
      components/             Large tap targets, countdown, vote card, SOS banner
      theme/

functions/
  package.json, tsconfig.json
  src/
    index.ts                  Exports all handlers
    rooms.ts                  Room, discovery, join, membership, lifecycle commands
    voting.ts                 Proposal, round, vote, finalize, fallback, route apply
    copilot.ts                Session, token, slot claim, proposals, revocation
    sos.ts                    Incidents, responses, resolution, FCM sends
    assistant.ts              ILMU conversation, Places grounding, speech generation
    music.ts                  Host music state helpers (no host tokens stored)
    voice.ts                  Optional LiveKit tokens and permissions
    lib/
      auth.ts                 requireAuth, requireActiveMember, requireHost, requireDriver
      geo.ts                  Distance, freshness/accuracy checks, geohash helpers (pure)
      tally.ts                Most-votes-wins tally (pure)
      routes.ts               Routes API client
      ilmu.ts                 ILMU client
  test/
    geo.test.ts  tally.test.ts               Pure business-rule tests
    rules.test.ts                            Security Rules tests on the emulator
    rooms.test.ts  voting.test.ts  copilot.test.ts  sos.test.ts   Emulator integration tests
database.rules.json
storage.rules                 Deny all client access
firebase.json                 Emulators: auth, database, functions, storage, hosting
hosting/.well-known/assetlinks.json
```

This is a proposed layout, not an instruction to scaffold everything immediately. Introduce folders when they contain real functionality. If a template uses dependency injection, keep it consistent; Hilt is not a separate requirement to add to an otherwise simple working project.

### SDK and dependency handling

- Choose supported stable versions from the official setup guides at implementation time.
- Record versions in the project's Gradle version catalog if one is used.
- Use the Firebase Android BoM to coordinate supported Firebase dependency versions.
- Check sample code dates and dependency compatibility rather than copying entire old Gradle files.
- Confirm minimum Android version against all selected SDKs and the intended device matrix.
- Navigation SDK contains a map layer. Do not accidentally pull the separate Maps SDK into that app through a default map wrapper dependency.

References: [Firebase Android dependencies and BoM](https://firebase.google.com/docs/android/learn-more), [Navigation SDK overview](https://developers.google.com/maps/documentation/navigation/android-sdk/overview).

## 5. Client and backend responsibility boundaries

### Android client responsibilities

- Render room, route, vote, connection, music, AI, and SOS states.
- Collect user actions and send authenticated commands.
- Perform QR scanning, permission requests, local navigation, and audio choices.
- Publish the signed-in user's permitted location/presence updates.
- Display a countdown using the backend's deadline.
- Distinguish a pending request from a backend-accepted vote or applied route.
- Restore shared state after reconnection and preserve button/text alternatives.

### Trusted backend responsibilities

- Derive identity from verified authentication, not a client-supplied user ID.
- Validate room membership, host permissions, and Co-Pilot driver permissions.
- Apply first-join eligibility and approval rules.
- Freeze voter lists, validate votes, enforce deadlines, and finalize outcomes.
- Atomically assign one Co-Pilot slot and revoke access on leave/removal/end.
- Apply only authorized route changes and maintain route ordering/versioning.
- Validate SOS resolution authority and send notification requests.
- Call ILMU and protected external services using backend-held credentials.
- Issue LiveKit access tokens and enforce participant permissions if voice ships.

Do not invoke a Cloud Function for every 3-5-second location update. Permit narrowly scoped own-location writes through Security Rules. Use backend commands for state changes that require role checks or coordinated decisions.

Illustrative logical commands:

| Area | Example commands | Required checks |
| --- | --- | --- |
| Room | createRoom, findNearbyRooms, requestJoin, approveJoin, acceptAll, updateRoomSettings, leaveRoom, rejoinRoom, endRoom | Identity, fresh/accurate/non-mock fixes and 100 m for first verification, entry setting, host authority, verified membership for rejoin |
| Initial route | setInitialRoute | Host only, and only when the room has no route yet (VOTE-10) |
| Voting | startVote, castVote, endVote, finalizeVote (task), expireAwaitingHost (task) | Active membership, one active round (busy otherwise), duration 15-120 s, frozen electorate, one counted vote, deadline, host-only early closure |
| Fallback | resolveInconclusiveVote | Host identity, round actually Awaiting Host and not expired |
| Route | applyApprovedRoute (internal), retryRouteApply | Approved decision, current route version, successful calculation; retry by host or backend |
| Co-Pilot | createCopilotSession, joinCopilot, proposeCopilotChange, approveCopilotChange, leaveCopilot, removeCopilot, endCopilot | Valid unused join token, atomic slot claim, driver-tap approval, revocation, token reissue |
| AI | sendAssistantMessage, getAssistantSpeech | Active membership, category-first flow, Places-resolved place ID, signed URL for audio |
| SOS | createSOS, respondToSOS, endSOS | Active membership, sender/host resolution permission, host confirmation flag |
| Push | registerPushToken (direct owner write is also acceptable) | Owner only |
| Maintenance | sweepExpiredRooms (scheduled) | Room inactive for 24 hours |
| Voice | issueVoiceToken, updateSpeakingPermissions | Room access, host controls, temporary session permissions |

These are application operations, not SDK methods. They may be grouped into fewer deployed handlers. Do not generate a separate microservice for every example name.

References: [RTDB Security Rules](https://firebase.google.com/docs/database/security), [RTDB writes and transactions](https://firebase.google.com/docs/database/android/read-and-write).

## 6. RTDB state design

Use separate records for verified membership, current participation, and online presence. A disconnected or departed user's verified room membership must not disappear as a side effect of presence cleanup.

Illustrative logical paths:

```text
rooms/{roomId}/meta                        name, code, hostUid, settings, status, createdAt, lastActivityAt, activeRoundId
rooms/{roomId}/joinRequests/{uid}
rooms/{roomId}/verifiedMembers/{uid}
rooms/{roomId}/participants/{uid}          status: active | left
rooms/{roomId}/presence/{uid}
rooms/{roomId}/locations/{uid}             lat, lng, heading, accuracy, ts (latest only, no history)
rooms/{roomId}/route                       version, destination, stops, origin, polyline, eta, routeToken?
rooms/{roomId}/proposals/{proposalId}
rooms/{roomId}/rounds/{roundId}/meta       status, mode, durationSec, openedAt, expiresAt, outcome, applyStatus
rooms/{roomId}/rounds/{roundId}/eligibleVoters/{uid}
rooms/{roomId}/rounds/{roundId}/votes/{uid}
rooms/{roomId}/sos/{incidentId}
rooms/{roomId}/sosResponses/{incidentId}/{uid}
rooms/{roomId}/music
rooms/{roomId}/voice
rooms/{roomId}/aiSessions/{sessionId}      messages, recommendation (placeId), speech paths

roomCodes/{code}                           roomId (backend only)
discoveryIndex/{roomId}                    geohash, lat, lng (backend only)
userRooms/{uid}/{roomId}                   rooms the user is verified in, for restore on launch
users/{uid}/pushTokens/{token}

copilotSessions/{sessionId}/meta           driverUid, copilotUid, status
copilotSessions/{sessionId}/joinToken      backend only
copilotSessions/{sessionId}/route          driver's active navigation
copilotSessions/{sessionId}/proposals/{proposalId}
```

Clients subscribe only to the specific room's subtrees they need, never to `rooms/` or `copilotSessions/` as a whole.

### Security Rules matrix

"Active member" means `rooms/{roomId}/participants/{auth.uid}/status == 'active'`. Every write listed as backend is `.write: false` for clients; the Admin SDK bypasses rules.

| Path | Client read | Client write |
| --- | --- | --- |
| `rooms/{r}/meta` | Active members | Backend |
| `rooms/{r}/joinRequests/{uid}` | Host, and the requester for their own entry | Backend |
| `rooms/{r}/verifiedMembers`, `participants` | Active members; a user can read their own entries | Backend |
| `rooms/{r}/presence/{uid}` | Active members | Own `uid` only, and only while an active member |
| `rooms/{r}/locations/{uid}` | Active members | Own `uid` only, while an active member; validate fields and `ts` close to `now` |
| `rooms/{r}/route`, `proposals`, `rounds` (including `votes`) | Active members | Backend |
| `rooms/{r}/sos`, `sosResponses` | Active members | Backend |
| `rooms/{r}/music` | Active members | Host only (track metadata mirrored from App Remote) |
| `rooms/{r}/voice`, `aiSessions` | Active members | Backend |
| `roomCodes`, `discoveryIndex` | None | Backend |
| `userRooms/{uid}` | Owner | Backend |
| `users/{uid}/pushTokens` | Owner | Owner |
| `copilotSessions/{s}/meta`, `proposals` | Driver and current co-pilot | Backend |
| `copilotSessions/{s}/route` | Driver and current co-pilot | Driver only |
| `copilotSessions/{s}/joinToken` | None | Backend |

The schema is proposed and must be evaluated for RTDB listener scope, indexing, and transactions. Avoid subscribing every device to an unnecessarily large root containing all rooms or historic events.

### Data boundaries to preserve

- Verified membership authorizes returning to that particular room; it is distinct from active participation and a round's voter snapshot.
- Presence updates reflect connectivity. They must not rewrite membership or voter eligibility.
- Votes are keyed by round and member, not added as anonymous push records that can duplicate on retry.
- Shared routes carry a version or equivalent ordering field. Personal recovery routes remain separate.
- SOS records remain active independently of dismissed screens and delivered notifications.
- Co-Pilot access is separate from convoy-room membership. Remembered membership cannot bypass a new QR scan.
- Music metadata is shared room state; host credentials are not.
- Discovery uses a backend-only geohash index. `findNearbyRooms` validates the caller's fix, queries geohash ranges with geofire-common, filters by true distance (about 200 m), and returns name, code, and host display name only. Host coordinates never leave the backend. The index entry is written at `createRoom` and rewritten by the host through `updateRoomSettings` (for example after moving to the meeting point); candidates are re-checked against the host's live location before being returned. No function runs per location write. The entry is removed when the room ends.

Reference: [RTDB offline and presence behaviour](https://firebase.google.com/docs/database/android/offline-capabilities).

## 7. Voting implementation contract

The PRD's most-votes-wins rule must not be replaced with a majority-of-all-members rule.

### Open a round

1. Validate that the proposer is an active member.
2. In one transaction on `rooms/{roomId}/meta/activeRoundId`, claim the room's single active-round slot. If it is taken, return busy with the current round ID (VOTE-11).
3. Record the proposed change and freeze the eligible voter IDs (current verified members with Active participation).
4. Store the selected mode, an authoritative opening time, and a finite expiresAt.
5. Default duration is 30 seconds; the proposer may select 15-120 seconds before opening.
6. For a member-created proposal, record that member's acceptance as their one vote. An AI-sourced proposal records no automatic vote (AI-07).
7. Schedule an idempotent finalizer through Cloud Tasks at expiresAt.

### Accept a vote

1. Verify the caller's identity and that the round is still open.
2. Check that the member belongs to the frozen voter list.
3. Reject a request received after the backend's deadline.
4. Persist at most one counted choice for that member in the round.
5. Treat retransmission as a retry, not another vote. A different choice after the first accepted vote is rejected (no vote editing, VOTE-03).
6. If the request arrives after expiresAt and the round is still Open, finalize it in the same call (lazy finalization) and return the closed result.

Departure or loss of connection does not invalidate an existing vote or remove eligibility. Eligible members may reconnect and vote before closure. Members outside the original list wait until the next round.

### Close and apply

- Timed mode closes at its deadline.
- Free Control lets only the host close earlier through DONE VOTE or End Voting; it still has a finite deadline.
- Accept greater than Reject approves. Reject greater than Accept rejects. Missing responses count towards neither.
- A tied or inconclusive result permits the host to approve or keep the current route.
- Host fallback does not permit overturning a clear rejection.
- On entering Awaiting Host, schedule a Cloud Task for 2 minutes later. If the host has not decided by then, record Kept and release the active-round slot (VOTE-12).
- Publish the replacement route only after an authorized decision and successful route calculation.
- Keep the previous valid route while calculation is pending or fails. Approval and route application are distinct states: Applying, Applied, Apply Failed (VOTE-13).
- Route publication is a transaction that writes `route` only if its version equals the version the decision was based on, then increments it. A repeated apply for the same round is a no-op.
- Release the active-round slot when the round reaches Rejected, Kept, Applied, or Apply Failed. Apply Failed retries reuse the approved decision; a retry is refused as obsolete if the route version has changed since approval.

Round finalization flow:

```mermaid
sequenceDiagram
    participant M as Member app
    participant F as Cloud Functions
    participant DB as RTDB
    participant T as Cloud Tasks
    participant R as Routes API
    M->>F: startVote(change, mode, duration)
    F->>DB: claim activeRoundId, freeze voters, expiresAt
    F->>T: enqueue finalizeVote at expiresAt
    M->>F: castVote(choice)
    F->>DB: write votes/{uid} if absent and now < expiresAt
    T->>F: finalizeVote (may be late or repeated)
    F->>DB: transaction: Open -> Approved/Rejected/AwaitingHost
    F->>R: compute route (if Approved)
    F->>DB: route version+1, applyStatus Applied, release slot
```

Required example: eight eligible voters, three Accept, two Reject, three absent means approval.

### Deadline precision

Cloud Tasks may dispatch late or retry an execution. Therefore, expiresAt controls whether votes are valid, independently of when the scheduled task runs. A delayed finalizer must not extend the voting window. A repeated finalizer must not apply a route twice. Lazy finalization in castVote and other room commands closes a round promptly even when the task is late; the task is the backstop for rooms where nobody acts. Clients show "Closing..." between expiresAt and the recorded outcome.

Do not use an Android countdown, an active host phone, or a minute-based scheduled job as the authority for a 30-second voting window.

References: [Firebase task queue functions](https://firebase.google.com/docs/functions/task-functions), [Cloud Tasks timing and duplicate execution](https://docs.cloud.google.com/tasks/docs/common-pitfalls).

## 8. Navigation, location, and room proximity

### Google integration

- Use Navigation SDK for the in-app navigation experience.
- Use Places SDK for user search and place details.
- Use backend Places requests where needed to ground AI suggestions.
- Use Routes API when preparing the selected shared route and investigating route-token handoff.
- Keep the room's canonical route distinct from the SDK's current individual guidance state.
- Do not publish an individual's reroute, recovery path, or SOS navigation as a convoy route change.
- The canonical route (NAV-05) is computed by the backend from the host's latest valid location through the ordered stops to the destination, with travel mode DRIVE or TWO_WHEELER. Each device sets the same destination and stops in the Navigation SDK. A device may use the stored route token only when it is near the route's origin; otherwise it navigates to the same waypoints without the token. Verify route-token constraints (supported travel modes, routing preference, waypoint support, token lifetime) in the official docs.
- Members who are not actively navigating, and the co-pilot, see the shared map with route polyline and member markers through the Navigation SDK's map without starting guidance. Confirm this is supported in spike S1.

Navigation SDK includes the map layer and cannot coexist with the separate Maps SDK. Compose can still host the chosen navigation view; validate the integration and transitive dependencies before adopting a wrapper.

**Exact shared-path gate:** Route tokens can help a navigator use a planned route, but starting position, road conditions, or rerouting can cause differences. Prove the path handoff on multiple devices and verify the SDK's token execution result. A shared destination or identical polyline drawing is not sufficient evidence of exact navigation conformity. Do not change the product's 100-metre entry rule to hide a route-token limitation.

References: [Navigation SDK](https://developers.google.com/maps/documentation/navigation/android-sdk/overview), [planned routes and route tokens](https://developers.google.com/maps/documentation/navigation/android-sdk/customize-route).

### Location and proximity

Use Fused Location Provider and the appropriate location foreground service during active trips. The target is approximately 3-5-second connected updates, subject to measured device conditions.

For first-time room entry, compare recent host and entrant locations against the 100-metre rule. Links and room codes do not bypass it. Missing, stale, or insufficiently accurate location must produce a clear retry state, not silently authorize entry.

Adopted thresholds (ROOM-10), as backend constants: `MAX_FIX_AGE_SEC = 30`, `MAX_ACCURACY_M = 50`, `MAX_JOIN_DISTANCE_M = 100`, `DISCOVERY_RADIUS_M = 200`. The entrant sends its fix with `requestJoin`; the backend reads the host's fix from `rooms/{roomId}/locations/{hostUid}`, so the host's app must run the location service at the meeting point. Fixes flagged as mock locations by Android are rejected on the client and reported to the backend; the backend rejects any fix that carries the mock flag.

**Spoofing limit:** both fixes are client-reported. A modified client or GPS-spoofing tool can defeat the rule. Play Integrity reduces this risk but does not remove it. Document the rule as enforced against honest clients only.

Verified members returning to the same room do not repeat proximity or host approval. This exemption does not apply to their first entry into another room.

References: [Fused Location Provider](https://developers.google.com/android/reference/com/google/android/gms/location/FusedLocationProviderClient), [Android location foreground services](https://developer.android.com/develop/background-work/services/fgs/service-types#location).

## 9. AI, music, voice, and SOS integration rules

### 9.1 ILMU assistant

The app needs a runtime inference integration. The owner's phrase ILMU Code identifies the intended provider family; verify the actual API access and model independently of coding-tool subscriptions.

Recommended pipeline:

```text
Voice input or typed preferences
  -> Speech recognition when voice is used
  -> Authenticated backend request
  -> ILMU asks category and gathers preferences
  -> Resolve recommendation to a real place
  -> Return readable name, description, and speech output
  -> Create one ordinary route proposal
  -> Vote once and apply only an approved result
```

Keep the ILMU key in backend-managed secrets. Do not embed it in the APK. AI output cannot grant permissions, skip voting, or write the shared route directly. Do not present invented opening hours, prices, or addresses as verified place data.

ILMU documents separate text, speech-to-text, and text-to-speech services. Validate the selected account/model, languages, latency, and how shared audio reaches members.

**Shared AI audio path (AI-08):** for each assistant message the backend calls ILMU text-to-speech once, saves the audio to Cloud Storage under the room's folder, and stores the path in `aiSessions`. Each device calls `getAssistantSpeech`, which checks active membership and returns a short-lived signed URL, then plays it unless the member muted AI audio. Storage Security Rules deny all direct client access. The room-expiry sweep deletes the folder. This path works with or without Walkie-Talkie.

**Speech input:** record on the device, upload through the authenticated backend call, and transcribe with ILMU speech-to-text. Confirm the accepted audio formats; Android's default recorders produce AAC/M4A, which may need conversion. Android's on-device speech recognizer is a fallback only if ILMU speech-to-text is unavailable.

References: [ILMU overview](https://docs.ilmu.ai/docs/getting-started/overview), [speech to text](https://docs.ilmu.ai/docs/api/speech-to-text), [text to speech](https://docs.ilmu.ai/docs/api/text-to-speech).

### 9.2 Spotify

Use Spotify Web API for supported playlist and player operations and Android App Remote to control the installed Spotify app. Use a supported mobile authorization flow such as Authorization Code with PKCE, without embedding a client secret in the APK.

Preserve these product rules:

- Only the host edits the shared playlist and controls shared playback.
- Members can choose to listen, mute group music, or use their own playlist.
- Members may request a song through available group voice, but only the host applies it.
- Exact cross-phone playback synchronization is not required.

**Cross-phone listening gate:** The transfer-playback endpoint requires Premium and supports one target device per request. App Remote is control, not a group broadcasting service. Validate the account/device design before claiming host-controlled listening on every member's phone. Never distribute host credentials or relay captured Spotify audio through LiveKit.

Showing a track title or shared playlist link is not automatically completion of the agreed listening experience. If a fallback is necessary, describe it and obtain product acceptance rather than silently changing scope.

**Adopted working design (MUSIC-06):** the host authorizes Spotify on their own phone, edits the shared playlist through the Web API, and controls playback through App Remote. The host app mirrors current track and play state into `rooms/{roomId}/music`. Members see that metadata and can open the shared playlist in their own Spotify app with their own account, or mute group music. Host tokens stay on the host's device. Spotify development mode limits API access to allow-listed test users; check the current limit and register each tester.

References: [Spotify Web API](https://developer.spotify.com/documentation/web-api), [Android SDK](https://github.com/spotify/android-sdk), [PKCE](https://developer.spotify.com/documentation/web-api/tutorials/code-pkce-flow), [transfer playback](https://developer.spotify.com/documentation/web-api/reference/transfer-a-users-playback).

### 9.3 Optional Walkie-Talkie and shared AI audio

Use LiveKit Cloud and its Android SDK if implementing the optional group call. Backend-issued participant access must reflect room membership and speaking permissions.

- Walkie-Talkie is an ordinary group call, without holding a button to speak.
- Mute All must prevent member self-unmute through enforced publishing permissions, not merely a UI icon.
- During voting/AI sessions, temporarily permit speaking without automatically activating microphones.
- Restore prior mute settings afterward; overlapping sessions must not restore restrictions prematurely.
- A user may stay muted and use buttons/text throughout.

Walkie-Talkie is optional, but the PRD still requires shared AI speech. If the group-call feature is absent or disabled, explicitly define the AI audio path and shared conversation behaviour. Do not count device-only text output as completed shared AI speech.

References: [LiveKit Android SDK](https://github.com/livekit/client-sdk-android), [participant management](https://docs.livekit.io/intro/basics/rooms-participants-tracks/participants/), [access tokens](https://docs.livekit.io/frontends/reference/tokens-grants/).

### 9.4 SOS and FCM

Persist an SOS incident in RTDB and use FCM to attempt notifications. Include the incident ID so a tap opens the current incident state, even if it has already been resolved.

Keep incident state separate from notification state and local popup dismissal. Seen, I Will Help, and Navigate to Member do not resolve an incident. Only the sender or host can end it; host action requires the additional confirmation in the PRD. Disconnection and elapsed time do not end it.

Test foreground, background, screen-locked, normally closed, offline, and notification-denied cases. FCM is not proof of receipt or acknowledgement, and an RTDB write alone is not a complete notification implementation.

Implementation notes: send high-priority messages on a dedicated high-importance SOS notification channel; carry `roomId` and `incidentId` so the Navigation Compose deep link opens the incident; on open, always load current state from RTDB. Push tokens live at `users/{uid}/pushTokens` and stale tokens are removed when FCM reports them invalid. A force-stopped app does not receive messages on Android, and OEM battery managers can delay or drop them; include such a device in testing.

Reference: [FCM Android reception](https://firebase.google.com/docs/cloud-messaging/android/receive-messages).

## 10. Co-Pilot connection and access

Use Google Code Scanner for scanning the session QR. ZXing core is an optional small dependency for generation; do not adopt the old standalone ZXing scanner app as the app's scanning solution.

Treat a QR as a session-join credential that the backend validates. Showing or hiding a QR in the UI is not sufficient enforcement.

1. The driver opens a separate Co-Pilot session from Solo Mode.
2. One passenger scans the QR and claims the single slot atomically.
3. Further claims fail while occupied, even if someone has a screenshot of the code.
4. The co-pilot sends a proposed navigation change.
5. The driver taps Approve before it is applied.
6. Voluntary leave, driver removal, or session termination ends access.
7. Any subsequent connection requires another QR scan. Convoy verification cannot replace it.

Adopted policy (CP-07, CP-08):

- The QR payload is `sessionId` plus a random single-use join token. The token is stored only at `copilotSessions/{sessionId}/joinToken`, which clients cannot read.
- `joinCopilot` runs one transaction: the token matches, the slot is empty, the session is not ended; then it sets `copilotUid`, clears the token, and returns.
- When the slot becomes free (leave or removal), the backend generates a new token and the driver's screen shows the new QR.
- `endCopilot` sets the session to Ended and clears the token.
- A temporary network drop changes nothing; the co-pilot keeps the slot until explicit leave, removal, or end.
- Every co-pilot command checks `copilotUid == auth.uid` on the backend, so a removed co-pilot's old commands fail.

References: [Google Code Scanner](https://developers.google.com/ml-kit/vision/barcode-scanning/code-scanner), [ZXing core](https://github.com/zxing/zxing).

## 11. Configuration and development readiness

| Area | Configuration to establish |
| --- | --- |
| Android | Application ID, signing fingerprints, supported versions/devices, and runtime permission flows |
| Google Maps Platform | Enabled Navigation/Places/Routes services, appropriate restricted credentials, supported regions/modes, quota and billing readiness |
| Firebase | Blaze plan, project registration, Android config with SHA-1/SHA-256, Google sign-in provider, RTDB instance in asia-southeast1, rules, Functions region asia-southeast1 and Node runtime, Cloud Storage bucket, Hosting for `assetlinks.json`, FCM, task queue configuration |
| ILMU | Runtime access, model choice, backend secret, speech access, and usage limits |
| Spotify | Registered app, approved redirect setup, OAuth scopes, eligible test accounts/devices, and validated listening design |
| LiveKit, if included | Cloud project, backend-held credentials, room/token policy, and audio publishing permissions |
| Local testing | Firebase emulators for supported components plus real-device provider and background-operation tests |

Do not assume every service is free or enabled by creating a Firebase project. Confirm the chosen accounts, required billing configuration, and quotas before deploying. Do not change account settings or create paid resources solely because this checklist exists.

Keep privileged provider secrets in backend-managed secret configuration. Never commit actual credentials, service-account keys, or host Spotify tokens. Mobile API credentials must be restricted appropriately; they are not a substitute for backend authorization.

References: [Cloud Functions environment and secret configuration](https://firebase.google.com/docs/functions/config-env), [Firebase Emulator Suite](https://firebase.google.com/docs/emulator-suite).

## 12. Official starter repositories

Use these selectively. They are component examples and templates, not a ready-made JalanTerus application. Repository pages were reviewed during the stack recommendation; successful local builds have not been claimed.

| Repository | How to use it | Important note |
| --- | --- | --- |
| [Android Architecture Templates](https://github.com/android/architecture-templates) | Start from the base branch for a small Kotlin/Compose app. | Main documents the templates. The base template includes example/local-database code that is not automatically required by JalanTerus. |
| [Google Navigation samples](https://github.com/googlemaps-samples/android-navigation-samples) | Learn navigation setup, views, lifecycle, and guidance. | Does not implement convoy synchronization for you. |
| [Google Places Android demos](https://github.com/googlemaps-samples/android-places-demos) | Adapt search, autocomplete, and place-detail examples. | Configure the selected APIs and credentials. |
| [Firebase Android Quickstarts](https://github.com/firebase/quickstart-android) | Reference auth, database, messaging, and functions examples. | Select needed samples; do not add every Firebase product. |
| [Firebase Functions samples](https://github.com/firebase/functions-samples) | Reference trusted functions, task queues, and backend patterns. | Prefer current Node/TypeScript patterns over obsolete sample configuration. |
| [Spotify Android SDK](https://github.com/spotify/android-sdk) | Inspect app-remote-sample and authorization examples. | App Remote controls Spotify; it does not establish cross-phone broadcasting. |
| [LiveKit Android SDK](https://github.com/livekit/client-sdk-android) | Reference basic and Compose samples for optional audio rooms. | Restrict JalanTerus to the intended audio use and enforce backend permissions. |
| [ZXing](https://github.com/zxing/zxing) | Optional QR generation through the core library. | Maintenance-only project; use Google Code Scanner for the proposed scanning experience. |

## 13. Recommended implementation and verification sequence

| Stage | Work | Evidence before moving on |
| --- | --- | --- |
| 1. Integration proofs | Spikes S1-S5 below | Real supported/unsupported results, not mock success |
| 2. Foundation | Kotlin/Compose UI, identity, repositories, RTDB rules, location service | Correct auth, permission-denied handling, own-location writes |
| 3. Rooms | Create/discover/join, proximity, approval, persistent verification, reconnect | First join just inside/outside 100 metres; verified return from far away |
| 4. Shared decisions | Frozen rounds, expiry, tally, fallback, route versions | Retry, disconnect, late-arrival, and late-task tests |
| 5. Co-Pilot and SOS | Exclusive QR slot, driver approval, revocation, persistent incident and notifications | Multi-device role and lifecycle tests |
| 6. AI and music | Grounded AI, one route vote, speech/text paths, validated host music controls | Actual provider integration with documented limitations |
| 7. Optional voice and hardening | Group call, mute restrictions, temporary permissions, device/battery tests | Correct restoration and core non-voice completion |

This is a recommended build order, not a promise of delivery by a particular date and not permission to drop committed scope. Dependency proofs can run before the corresponding UI feature is built.

### Feasibility spikes (M0)

| Spike | Steps | Pass | If it fails |
| --- | --- | --- | --- |
| S1 Navigation and route token | Navigation SDK sample with terms dialog accepted. Device A guides to a destination with one stop. Backend calls Routes API `computeRoutes` requesting the route token. Both devices set destinations with the token. Device B starts about 300 m from the origin. Force a deviation. | Both devices accept the token; device A's route matches the token's polyline; device B's behaviour and deviation rerouting are recorded; member markers and a route line can be drawn on the SDK map without guidance; the dependency tree contains no standalone Maps SDK. | Canonical route becomes destination and stops only; each device routes independently (already allowed by NAV-05). |
| S2 ILMU text and speech | Callable function using a Secret Manager key. Check base URL, auth, model ID, structured/JSON output, English and Malay, STT input formats from an Android recording, TTS output format and playback on Android, rate limits, and data terms. Resolve the AI's suggestion with Places Text Search. | Category-first conversation works; STT transcribes a phone recording; TTS audio plays on the phone; the suggestion resolves to a routable place ID; latency recorded. | Text-only AI with on-device speech; requires product acceptance because AI-08 changes. |
| S3 Spotify | Host with Premium authorizes via PKCE; Web API reads and edits a playlist; App Remote plays, pauses, and skips; a free and a Premium member open the shared playlist in their own app; record transfer-playback behaviour. | Host controls work and the MUSIC-06 member path works for the tested account types. | Host controls plus metadata only, labelled "member listening not validated". |
| S4 FCM delivery | High-priority message on an SOS channel with incident deep link. Test foreground, background, locked, swiped away, force-stopped, offline then online, notifications denied, on one stock-Android phone and one Xiaomi, Oppo, or Vivo phone. | Delivery results recorded per state and device; a tap opens the current incident state, including a resolved one; with notifications denied, the app shows the active SOS on open. Force-stopped is expected to fail. | Document limits; never claim delivery beyond the recorded results. |
| S5 Cloud Tasks finalizer | Enqueue a finalizer at expiresAt 20 times; measure dispatch delay; force a duplicate dispatch; check emulator support for task queue functions. | Duplicate runs change nothing; a vote after expiresAt is rejected even before the task runs; delay distribution recorded. | Rely on lazy finalization with a shorter backstop schedule. |

### Required regression cases

- Three Accept, two Reject, three absent out of eight eligible members approves.
- Leaving/reconnecting preserves eligibility and submitted votes without duplication.
- New arrivals cannot vote in an already-open round.
- Free Control still expires without DONE VOTE; only the host closes it early.
- A late/retried task does not accept late votes or apply a route twice.
- Verified return beyond 100 metres succeeds; distant first-time linked entry fails.
- A private detour or SOS navigation never rewrites the convoy route.
- Concurrent QR scans produce one co-pilot, and removed access cannot send changes.
- The driver must tap Approve for a Co-Pilot proposal.
- Dismissing SOS does not end it; unauthorized resolution fails.
- Temporary speaking permission never opens a microphone automatically.
- All core voting, AI, and SOS tasks remain usable through buttons/text.

- A proposal during an Open or Awaiting Host round gets busy; Awaiting Host expires to Kept after 2 minutes.
- A failed route calculation keeps the previous version; retry applies once.
- A used Co-Pilot QR token cannot claim the slot again.
- Clients cannot read the discovery index, join tokens, or room data after leaving.

Map tests to the PRD's 75 functional requirements and 40 acceptance scenarios. Emulator tests are not substitutes for actual navigation, audio, music, QR, and background-notification device tests.

## 14. Decisions and feasibility limits to keep visible

PRD 1.1 Section 16 records an adopted default for most former open decisions; design against those. Do not invent other defaults that silently change product details. Still open:

- Host-initiated removal of a verified member; identity recovery if a Google account is lost.
- Minimum Android version (highest minimum among selected SDKs; verify each SDK's setup page).
- Acceptance of per-device route deviation after spike S1.
- Rate limits for room-code lookup and discovery.
- Product acceptance of the MUSIC-06 Spotify fallback after spike S3.
- ILMU model, speech access, languages, and audio formats after spike S2.
- Analytics retention and measured capacity/battery targets.
- Location spoofing: accepted as a documented limit unless the product requires stronger enforcement.

Routine engineering choices can proceed within the documented baseline. When an unresolved policy affects correctness, identify the specific decision, continue unaffected work, and avoid claiming the affected feature is complete.



### Maintenance

References reflect the stack review on 3 December 2026. Recheck current official SDK documentation and account requirements before implementation. Update this file when a technical choice changes, and update the PRD separately when product behaviour changes.
