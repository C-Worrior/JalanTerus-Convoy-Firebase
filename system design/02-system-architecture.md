# 02 — System architecture

Back to [README](README.md). Container, component, deployment/runtime, and dynamic viewpoints. Sources: [Stack §2-10](../Stack.md), [PRD §5, §8](../JalanTerus-PRD.md). All content is **Proposed** unless labelled otherwise; nothing is implemented.

## 1. Solution strategy

| Concern | Strategy | Source |
| --- | --- | --- |
| Shared state | One RTDB instance (asia-southeast1); clients listen to narrow per-room subtrees | Stack §2, §6 |
| Trusted decisions | TypeScript Cloud Functions (2nd gen) hold all role checks and authoritative writes; clients send commands | Stack §5 |
| High-frequency data | Owner-scoped direct RTDB writes for location and presence, validated by Security Rules | Stack §5 |
| Deadlines | `expiresAt` is authoritative; Cloud Tasks finalizer is a backstop; any command seeing an expired round finalizes it (lazy finalization) | Stack §7 |
| Room lifecycle | Hourly scheduled sweep ends rooms inactive 24 h | ROOM-08, Stack §2 |
| Provider isolation | Each provider behind one backend module or one app repository; failure surfaces as a feature-level error, never a map/SOS failure | PRD §11 |
| Credentials | Server keys in Secret Manager; mobile keys restricted; Spotify tokens stay on host device | Stack §11 |

## 2. Container view

```mermaid
flowchart TB
    subgraph Device["Device (untrusted)"]
        App["Android app: Kotlin, Compose"]
        NavSDK["Navigation SDK + Places SDK"]
        SpotApp["Spotify app (host and members)"]
    end
    subgraph GCP["Firebase project, asia-southeast1 (trusted)"]
        AuthSvc["Firebase Auth"]
        DB[("RTDB")]
        Fn["Cloud Functions: rooms, voting, copilot, assistant, sos, voice, maintenance"]
        Tasks["Cloud Tasks queues"]
        Sched["Cloud Scheduler"]
        Stor[("Cloud Storage: AI speech")]
        Sec["Secret Manager"]
        FCM["FCM"]
        Hosting["Firebase Hosting: assetlinks.json"]
    end
    subgraph Providers["External providers"]
        Routes["Routes API"]
        Places["Places API"]
        ILMU["ILMU API"]
        SpotAPI["Spotify Web API"]
        LK["LiveKit Cloud (optional)"]
    end
    App -->|"Google sign-in, ID token"| AuthSvc
    App -->|"callable commands with ID token"| Fn
    App -->|"own location and presence writes"| DB
    DB -->|"room subtree listeners"| App
    App -->|"set destination, stops, route token"| NavSDK
    App -->|"App Remote control (host)"| SpotApp
    App -->|"PKCE token, playlist edits (host)"| SpotAPI
    App -->|"audio media with participant token"| LK
    Fn -->|"Admin SDK reads, txns, writes"| DB
    Fn -->|"enqueue finalizeVote, expireAwaitingHost, retry apply"| Tasks
    Tasks -->|"dispatch at scheduled time"| Fn
    Sched -->|"hourly sweepExpiredRooms"| Fn
    Fn -->|"save speech, sign URL, delete folder"| Stor
    Stor -->|"signed URL download"| App
    Fn -->|"read API keys"| Sec
    Fn -->|"SOS high-priority send"| FCM
    FCM -->|"notification with roomId, incidentId"| App
    Fn -->|"computeRoutes"| Routes
    Fn -->|"Text Search"| Places
    Fn -->|"chat, STT, TTS"| ILMU
    Fn -->|"tokens, participant permissions"| LK
    Hosting -.->|"App Link verification"| App
```

The app never calls ILMU, Routes API, or LiveKit server APIs directly. RTDB is the only shared-state channel; Cloud Storage holds only generated AI audio.

## 3. Component view: Android app

```mermaid
flowchart LR
    subgraph UI["UI layer"]
        Screens["Compose screens: home, solo, convoy, voting, copilot, assistant, music, sos, voice"]
        VMs["ViewModels: StateFlow screen state"]
    end
    subgraph Data["Data layer: repositories"]
        AuthRepo["AuthRepository"]
        RoomRepo["RoomRepository"]
        LocRepo["LocationRepository"]
        VoteRepo["VoteRepository"]
        CpRepo["CopilotRepository"]
        SosRepo["SosRepository"]
        AsstRepo["AssistantRepository"]
        MusicRepo["MusicRepository"]
        VoiceRepo["VoiceRepository"]
    end
    subgraph Core["Core device services"]
        LocSvc["TripLocationService"]
        NavWrap["Navigation SDK wrapper"]
        Push["FCM service and SOS channel"]
        Scan["Code Scanner and QR generator"]
    end
    Screens -->|"user intents"| VMs
    VMs -->|"commands, flows"| RoomRepo
    VMs -->|"commands, flows"| VoteRepo
    VMs -->|"commands, flows"| SosRepo
    VMs -->|"commands, flows"| CpRepo
    VMs -->|"commands, flows"| AsstRepo
    VMs -->|"track state"| MusicRepo
    VMs -->|"mute intents"| VoiceRepo
    VMs -->|"sign-in"| AuthRepo
    LocSvc -->|"fixes every 3-5 s target"| LocRepo
    RoomRepo -->|"canonical route"| NavWrap
    Push -->|"deep link roomId, incidentId"| Screens
    Scan -->|"sessionId, joinToken"| CpRepo
```

Rules: screens never compute tallies or write privileged state; repositories hide Firebase and provider SDKs; local navigation state (personal reroute, recovery, SOS navigation) lives in `NavWrap` and is never written to `rooms/{r}/route` (NAV-04). The Stack's single-module layout (Stack §4) is the proposed packaging; Hilt is not required.

## 4. Component view: backend

```mermaid
flowchart LR
    subgraph Fn["Cloud Functions (TypeScript, 2nd gen)"]
        Lib["lib: auth guards, geo, tally, routes client, ilmu client"]
        Rooms["rooms: create, discover, join, approve, settings, leave, rejoin, end, setInitialRoute"]
        Voting["voting: startVote, castVote, endVote, resolveInconclusiveVote, retryRouteApply"]
        Q["task handlers: finalizeVote, expireAwaitingHost, applyRetry"]
        Cop["copilot: session, join, propose, approve, leave, remove, end"]
        Asst["assistant: sendAssistantMessage, getAssistantSpeech, closeAssistantSession"]
        Sos["sos: createSOS, respondToSOS, endSOS"]
        Voice["voice (optional): issueVoiceToken, updateSpeakingPermissions"]
        Maint["maintenance: sweepExpiredRooms"]
    end
    DB[("RTDB")]
    Rooms -->|"guards"| Lib
    Voting -->|"tally, guards, route compute"| Lib
    Asst -->|"ilmu client, places grounding"| Lib
    Voting -->|"enqueue"| Q
    Asst -->|"create AI proposal via voting core"| Voting
    Rooms -->|"meta, membership txns"| DB
    Voting -->|"rounds, votes, route txns"| DB
    Q -->|"idempotent finalize and apply"| DB
    Cop -->|"slot claim txn"| DB
    Sos -->|"incidents, responses"| DB
    Voice -->|"voice state"| DB
    Maint -->|"end and delete rooms"| DB
```

Handlers are grouped by domain (one deployed module per group, [ADR-01](09-decisions-and-open-questions.md#proposed-architecture-decisions)), not one microservice per command. The AI assistant creates its proposal through the same voting core used by members, so eligibility, deadlines, tally, and host fallback are shared (AI-05). `closeAssistantSession` is a **Proposed** command not in the Stack ([U-11](09-decisions-and-open-questions.md#newly-identified-unknowns)).

## 5. Deployment and runtime view

```mermaid
flowchart TB
    subgraph Phones["Android phones (Malaysia)"]
        P1["Host phone"]
        P2["Member phones"]
    end
    subgraph Prod["GCP project jalanterus-prod (name TBD), region asia-southeast1"]
        DBp[("RTDB instance")]
        Fnp["Cloud Functions 2nd gen, Node runtime"]
        Qp["Cloud Tasks queues: vote-finalize, awaiting-host, route-apply"]
        Sp["Cloud Scheduler: hourly"]
        Stp[("Storage bucket: ai-speech")]
        Secp["Secret Manager: ILMU, LiveKit, Maps server keys"]
    end
    subgraph Global["Global Firebase services"]
        AuthG["Firebase Auth"]
        FCMg["FCM"]
        HostG["Hosting: App Links domain TBD"]
    end
    subgraph Ext["External providers over HTTPS"]
        GMP["Google Maps Platform"]
        ILMUx["ILMU API"]
        Spx["Spotify"]
        LKx["LiveKit Cloud"]
    end
    P1 -->|"HTTPS callable, RTDB websocket"| Fnp
    P2 -->|"RTDB websocket listeners"| DBp
    Fnp -->|"Admin SDK"| DBp
    Fnp -->|"enqueue"| Qp
    Qp -->|"HTTPS dispatch"| Fnp
    Sp -->|"trigger"| Fnp
    Fnp -->|"secret params"| Secp
    Fnp -->|"objects"| Stp
    Fnp -->|"send"| FCMg
    FCMg -->|"push"| P2
    P1 -->|"ID tokens"| AuthG
    Fnp -->|"server keys"| GMP
    Fnp -->|"server key"| ILMUx
    P1 -->|"user OAuth, App Remote"| Spx
    P2 -->|"media"| LKx
    HostG -.->|"assetlinks.json"| P2
```

Separate dev, staging, and prod Firebase projects are proposed in [07](07-deployment-and-environments.md). Region of the Storage bucket and Cloud Tasks queues is proposed as asia-southeast1; Firebase Auth, FCM, and Hosting are global services. Exact Node runtime, function memory, and queue rate settings are **TBD** at implementation.

## 6. Authoritative owner of each state transition

| State | Transition | Authoritative owner | Clients learn it by |
| --- | --- | --- | --- |
| Room | Active -> Ended | `endRoom` (host) or `sweepExpiredRooms` | `meta/status` listener, then subtree deletion |
| Membership | Unverified -> Pending -> Verified | `requestJoin`, `approveJoin`, `acceptAll` | Own `joinRequests/{uid}` and `verifiedMembers/{uid}` reads |
| Participation | Active <-> Left | `leaveRoom`, `rejoinRoom`, `requestJoin` | Own `participants/{uid}` read; `userRooms/{uid}` |
| Presence | Connected <-> Disconnected | Owning client (RTDB `onDisconnect`) | `presence` listener |
| Latest location | overwrite | Owning client, Rules-validated | `locations` listener |
| Shared route | version n -> n+1 | `setInitialRoute`, route apply in `voting` | `route` listener |
| Round | Open -> Approved/Rejected/AwaitingHost -> Kept | `voting` handlers and task handlers | `rounds/{id}/meta` listener |
| Route application | Applying -> Applied/ApplyFailed | `voting` apply core | `rounds/{id}/meta/applyStatus` |
| Co-Pilot session | Open Slot <-> Occupied -> Ended | `copilot` handlers | `copilotSessions/{s}/meta` listener |
| Co-Pilot navigation | route change | Driver app after `approveCopilotChange` | `copilotSessions/{s}/route` listener |
| SOS | Active -> Resolved/Cancelled | `endSOS` (sender, or host with confirmation) | `sos` listener; FCM on creation |
| Music metadata | track/playing change | Host app (direct write, host-only rule) | `music` listener |
| Voice permissions | Mute All, exceptions | `voice` handlers + LiveKit server API | `voice` listener and LiveKit permission events |
| AI session | messages, recommendation | `assistant` handlers | `aiSessions/{id}` listener |

**Reconciliation rule.** Clients render RTDB state as truth. A pending command is shown as pending ("Sending vote...") until the backend response and the listener agree; local optimistic writes are never shown as a final shared decision (PRD §11). After reconnect, listeners resynchronize automatically; the app re-reads `userRooms/{uid}` on launch to restore rooms (ROOM-06).

## 7. Separations that must stay intact

| Separate these | How the architecture keeps them apart |
| --- | --- |
| Canonical shared route vs individual navigation | Only backend writes `rooms/{r}/route`. Recovery, private, and SOS routes exist only in the device's Navigation SDK session (NAV-03, NAV-04). |
| Verified membership vs participation vs presence | Three records: `verifiedMembers/{uid}` (backend), `participants/{uid}` (backend), `presence/{uid}` (client). `onDisconnect` touches only presence. |
| Frozen vote eligibility vs current membership | `rounds/{id}/eligibleVoters` is written once at round open; joins/leaves never modify it (VOTE-02, VOTE-04). |
| Permission to speak vs microphone activation | `voice` state and LiveKit `canPublish` grant permission; the app publishes audio only after the user taps unmute (VOICE-04, rule 12). |
| Convoy membership vs Co-Pilot access | Separate RTDB roots; `joinCopilot` checks only the QR token (CP-06). |
| Incident state vs notification vs local dismissal | `sos/{id}/status` (backend); FCM attempt (best effort); dismissal is device-local UI state (SOS-04). |
| Music metadata vs host credentials | `music` holds track/playing metadata; tokens stay on host device. |

## 8. Request and state flows (narrative)

**Room membership.** Host calls `createRoom` with a fresh fix; backend writes `meta`, code, discovery index entry, host's verified membership and participation. Entrant finds the room by `findNearbyRooms`, code, or link and calls `requestJoin` with its fix. Backend validates both fixes (age ≤ 30 s, accuracy ≤ 50 m, not mock, distance ≤ 100 m), checks entry setting, and either verifies immediately or records a pending request for host approval. Returning verified members call `rejoinRoom` with no checks. See [ROOM-02](requirements/Convoy%20room%20entry%20and%20membership/ROOM-02.md), [ROOM-05](requirements/Convoy%20room%20entry%20and%20membership/ROOM-05.md).

**Live locations.** `TripLocationService` writes `rooms/{r}/locations/{uid}` (latest only) about every 3-5 s; Rules permit only the owner while Active and validate fields and timestamp. Other members' listeners redraw markers. No function runs per write. See [LOC-01](requirements/Live%20locations/LOC-01.md).

**Vote and route application.** `startVote` claims `meta/activeRoundId` in a transaction, freezes `eligibleVoters`, stores `expiresAt`, records the member proposer's Accept, and enqueues `finalizeVote`. `castVote` writes `votes/{uid}` if absent and before `expiresAt`. Finalization (task, lazy, or host `endVote` in Free Control) runs a transaction from Open to Approved, Rejected, or AwaitingHost. Approved goes to Applying; the backend calls Routes API and publishes `route` only if its version still equals the decision's base version, then marks Applied and releases the slot. See [VOTE-07](requirements/Proposals%20and%20voting/VOTE-07.md), [VOTE-13](requirements/Proposals%20and%20voting/VOTE-13.md).

**Co-Pilot.** Driver calls `createCopilotSession`; backend stores a backend-only single-use join token and returns it for the QR. Co-pilot scans and calls `joinCopilot`; a transaction claims the slot and clears the token. Proposals go through `proposeCopilotChange`; the driver's tap calls `approveCopilotChange`, after which the driver app applies the change in its Navigation SDK and writes `copilotSessions/{s}/route`. See [CP-07](requirements/Co-Pilot/CP-07.md).

**AI recommendation and speech.** Members call `sendAssistantMessage`; backend calls ILMU (category first), resolves any recommendation with Places Text Search to a place ID, stores message and recommendation in `aiSessions`, synthesizes speech once to Cloud Storage, and opens one ordinary round with no automatic vote. Devices call `getAssistantSpeech` for a short-lived signed URL. See [AI-05](requirements/AI%20destination%20assistant/AI-05.md), [AI-08](requirements/AI%20destination%20assistant/AI-08.md).

**Spotify.** Host authorizes with PKCE on the host phone, edits the playlist via Web API, controls playback via App Remote, and mirrors track metadata to `rooms/{r}/music`. Members open the shared playlist in their own Spotify app or mute group music (MUSIC-06, pending product acceptance). See [MUSIC-06](requirements/Spotify%20playlist%20and%20music/MUSIC-06.md).

**SOS and notifications.** `createSOS` writes the incident (sender, type, activation location, Active) and sends one high-priority FCM message per other member's tokens. Responses are separate records. Only the sender or host (with confirmation flag) can end it via `endSOS`. Opening a notification always loads current RTDB state. See [SOS-05](requirements/Emergency%20SOS/SOS-05.md), [SOS-07](requirements/Emergency%20SOS/SOS-07.md).
