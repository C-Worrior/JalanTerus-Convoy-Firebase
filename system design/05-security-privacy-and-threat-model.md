# 05 — Security, privacy, and threat model

Back to [README](README.md). Sources: [PRD §5, §9, §11](../JalanTerus-PRD.md), [Stack §5-11](../Stack.md). This is a design-time threat model, not a security assessment or compliance claim. No mechanism listed here eliminates abuse; each reduces specific risks.

## 1. Assets

| Asset | Why it matters | Primary location |
| --- | --- | --- |
| Precise member locations | Physical safety and privacy | `rooms/{r}/locations` |
| SOS incidents and responses | Safety; abuse could cause panic or hide a real emergency | `rooms/{r}/sos`, `sosResponses` |
| Shared route and vote integrity | Group decisions; fairness | `route`, `rounds` |
| Room membership and entry control | Who sees the group | `verifiedMembers`, `participants`, `joinRequests` |
| Co-Pilot access | Control over a driver's navigation proposals | `copilotSessions` |
| Server credentials (ILMU, LiveKit, Maps server keys) | Cost and data exposure | Secret Manager |
| Spotify host tokens | Host account control | Host device only |
| AI conversation text and speech | May contain preferences and member names | `aiSessions`, Cloud Storage |
| Push tokens | Notification spam if leaked | `users/{uid}/pushTokens` |
| Identity (Firebase UID) | Basis of every permission | Firebase Auth |

## 2. Actors

| Actor | Capability assumed |
| --- | --- |
| Legitimate roles | Host, member, driver, co-pilot (PRD §5.2) |
| Curious or malicious member | Valid account and active membership; may run a modified client and call commands or write RTDB directly |
| Outsider | Valid Google account, no membership; may know a room code, link, or screenshot of a QR |
| Former member / former co-pilot | Previously authorized; may replay old requests |
| Location spoofer | GPS-spoofing app or modified client reporting arbitrary coordinates |
| Device thief / bystander | Sees lock-screen notifications |
| Provider | Receives data sent to it under its own terms (ILMU, Google, Spotify, LiveKit) |

## 3. Trust boundaries

```mermaid
flowchart LR
    subgraph Device["Device (untrusted)"]
        App["Android app"]
        SpotTok["Spotify host tokens"]
    end
    subgraph GCP["Trusted backend"]
        Rules["RTDB Security Rules"]
        Fn["Cloud Functions guards"]
        DB[("RTDB")]
        Sec["Secret Manager"]
        Stor[("Cloud Storage: deny all")]
    end
    subgraph Providers["External providers"]
        ILMU["ILMU API"]
        GMP["Routes and Places API"]
        LK["LiveKit Cloud"]
    end
    App -->|"ID token on every command"| Fn
    App -->|"own location, presence, host music writes"| Rules
    Rules -->|"allowed writes only"| DB
    Fn -->|"Admin SDK writes after role checks"| DB
    Fn -->|"server keys"| Sec
    Fn -->|"prompts, audio, place queries"| ILMU
    Fn -->|"coordinates of stops and origin"| GMP
    Fn -->|"participant grants"| LK
    Fn -->|"signed URL issue"| Stor
    SpotTok -.->|"never leaves host device"| App
```

Two enforcement points exist: Security Rules for the few direct client writes and all reads, and Cloud Functions guards for every privileged state change. Nothing a client writes directly can change membership, rounds, votes, route, SOS, or Co-Pilot access.

## 4. STRIDE threats and mitigations

| ID | STRIDE | Threat | Mitigation (Proposed unless noted) | Residual risk |
| --- | --- | --- | --- | --- |
| T-01 | Spoofing | Client claims another user's ID in a request | Identity only from verified ID token (Stack §5) | Account takeover outside scope |
| T-02 | Spoofing | Entrant fakes location to join from afar | Fresh, accurate, non-mock fixes for both parties; host fix read from RTDB; optional Play Integrity | **Not spoof-proof**; accepted as documented limit pending [DR-10](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| T-03 | Spoofing | Non-host closes Free Control or resolves fallback | `requireHost` on `endVote`, `resolveInconclusiveVote` (AT-11) | — |
| T-04 | Spoofing | Screenshot of used Co-Pilot QR | Single-use token cleared on claim; transaction (CP-07) | Unused token photographed before claim could be raced; first claim wins, driver can remove |
| T-05 | Tampering | Direct client write to votes, route, rounds | `.write: false`; backend-only (AT-27) | — |
| T-06 | Tampering | Writing another member's location | Rules `auth.uid == $uid` and active participation | — |
| T-07 | Tampering | Duplicate vote by retry or reconnect | Votes keyed by uid in round transaction; immutable (VOTE-03) | — |
| T-08 | Tampering | Late vote via delayed task or client clock change | Server `expiresAt` check in transaction; clock never trusted | — |
| T-09 | Tampering | Concurrent route writes overwrite newer route | Version-checked transaction | — |
| T-10 | Tampering | AI output tries to write route or grant permission | Model output only produces a proposal through the voting core; place must resolve via Places (AI-05, AI-09) | Prompt injection may produce odd text; it cannot bypass voting |
| T-11 | Repudiation | Disputed vote or SOS resolution | Server timestamps; `decidedBy`, `endedBy`, `endedByRole` recorded | No separate audit log is specified |
| T-12 | Info disclosure | Outsider reads room locations | Rules: active members only | Members can screenshot |
| T-13 | Info disclosure | Discovery reveals host coordinates | Backend-only index; response omits coordinates (ROOM-07) | Coarse inference of "within ~200 m" is inherent |
| T-14 | Info disclosure | Former member keeps reading | Left participation removes read access (ROOM-12) | Data already viewed |
| T-15 | Info disclosure | Lock-screen SOS notification shows details | Notification text without coordinates; details load in app after unlock | Room and sender name visible |
| T-16 | Info disclosure | Server key extracted from APK | Server keys only in Secret Manager; mobile keys restricted by app signature | Restricted mobile keys still extractable; restriction limits abuse |
| T-17 | Info disclosure | Host Spotify token shared with members | Tokens stay on host device; only metadata in RTDB | — |
| T-18 | Info disclosure | Direct access to AI audio | Storage deny-all; signed URL after membership check | URL shareable until expiry (lifetime **TBD**) |
| T-19 | Denial of service | Brute-force room codes or discovery scans | Rate limits **Decision required** ([DR-05](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)); proximity still required to join | Enumeration until limits exist |
| T-20 | Denial of service | Spam proposals to block room | One active round (VOTE-11); finite deadline | A member can repeatedly propose after each round; per-member limits not specified |
| T-21 | Denial of service | SOS spam | One notification attempt per incident; sender identity shown | Abuse handling not specified |
| T-22 | Elevation | Remembered convoy membership used for Co-Pilot | Separate roots; QR token only (CP-06) | — |
| T-23 | Elevation | Removed co-pilot sends old command | Every command checks `copilotUid == auth.uid` | — |
| T-24 | Elevation | Member resolves another's SOS | `endSOS` permits sender, or host with confirmation (AT-24) | — |
| T-25 | Elevation | Member forces microphone of another | Server grants only permission; publish requires local tap (rule 12) | — |

## 5. Role and permission enforcement matrix

| Action (PRD §5.2) | Allowed | Enforced by |
| --- | --- | --- |
| Manage entry and invitation settings | Convoy host | `updateRoomSettings` + `requireHost` |
| Propose route change | Active room member | `startVote` + `requireActiveMember` |
| Vote | uid on frozen list | `castVote` transaction |
| End Free Control early | Host | `endVote` + `requireHost` |
| Resolve inconclusive vote | Host | `resolveInconclusiveVote` + `requireHost` |
| Edit playlist, control group playback | Host | Host device holds Spotify auth; Rules host-only write on `music` |
| Approve Co-Pilot change | Driver (tap) | `approveCopilotChange` + `requireDriver` |
| Remove co-pilot / end session | Driver; co-pilot can leave own | `removeCopilot`, `endCopilot`, `leaveCopilot` |
| End another member's SOS | Host with extra confirmation | `endSOS` + `hostConfirmed` |
| End own SOS | Sender | `endSOS` |
| Set initial route | Host, once | `setInitialRoute` + route absent |

Roles are contextual: the convoy host has no Co-Pilot authority and a driver has no convoy authority from that role.

## 6. Authentication and room-specific authorization

- Google Sign-In through Credential Manager into Firebase Auth before any room or Co-Pilot action (ROOM-11).
- `verifiedMembers/{uid}` authorizes only `rejoinRoom` for that room. `requestJoin` for another room always runs full first-join checks (ROOM-06).
- Read access depends on `participants/{uid}.status == 'active'` (ROOM-12).
- Removal of a verified member by the host is **Decision required** ([DR-01](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). Until decided, no removal path exists.

## 7. Proximity validation limits

Both the entrant fix (request payload) and host fix (`locations/{hostUid}`) are **client-reported**. The backend checks freshness (≤ 30 s), reported accuracy (≤ 50 m), the Android mock flag, and distance (≤ 100 m). A modified client or GPS-spoofing tool can defeat this. Play Integrity reduces tampered-client risk but does not prove location truth. The rule is enforced **against honest clients only** (Stack §8, PRD §11); the PRD's 100-metre rule must not be weakened to hide route-token limits.

## 8. Co-Pilot QR token security

QR payload = `sessionId` + random single-use token; token stored only at a client-unreadable path; claimed and cleared in one transaction; reissued when the slot frees; invalidated at session end. Token length and randomness source: **Proposed** cryptographically secure random of at least 128 bits (implementation choice). Driver retrieves reissued tokens via `getCopilotJoinToken` ([U-21](09-decisions-and-open-questions.md#newly-identified-unknowns)).

## 9. Vote, route, and SOS integrity

- Frozen `eligibleVoters`, uid-keyed immutable votes, server deadline, idempotent finalization, host fallback only for ties (VOTE-08), version-checked route publication.
- SOS status changes only through `endSOS`; responses are separate records; dismissal is local.
- Acceptance target: zero duplicate counted votes, unauthorized route applications, unauthorized SOS resolutions, or simultaneous co-pilots (PRD §11).

## 10. Secrets and tokens

| Secret | Storage | Never in |
| --- | --- | --- |
| ILMU API key | Secret Manager | APK, RTDB, logs |
| LiveKit API key/secret | Secret Manager | APK, RTDB |
| Google Maps server key (Routes, Places web) | Secret Manager | APK |
| Mobile Maps/Places/Navigation key | APK, restricted to package + signing certificate | Server use |
| Spotify client ID | APK (public); no client secret (PKCE) | — |
| Spotify host access/refresh tokens | Host device encrypted storage (Proposed) | Backend, RTDB, other members |
| LiveKit participant token | Short-lived, issued per member | Shared storage |
| Service-account keys | Not created; functions use runtime identity (Proposed) | Repository |

## 11. Provider data flows (privacy)

| Provider | Data sent | Minimization (Proposed) |
| --- | --- | --- |
| Google Routes/Places (backend) | Origin (host fix), stops, destination, text queries | Only route waypoints; no member list |
| Google Navigation/Places SDK (device) | Device location, destinations | Governed by Google SDK terms |
| ILMU | Conversation text, speech audio, place context | No coordinates beyond what the conversation needs; no member UIDs; data terms checked in S2 |
| Spotify | Host's Spotify actions | Only host device; no room data |
| LiveKit | Live audio media, participant identity | No recording (PRD §9); identity = display name/uid (Proposed) |
| FCM | Notification payload | IDs and short text; no coordinates |

## 12. Retention and deletion

Latest location only; leave removes own location (Proposed); room end deletes all room data, verified memberships, AI text and audio (ROOM-08). No Walkie-Talkie recording. Analytics excludes precise coordinates, raw voice, and transcripts by default (PRD §12). Analytics retention and identity recovery are **Decision required** ([DR-08](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14), [DR-02](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). RTDB backups would extend retention ([U-22](09-decisions-and-open-questions.md#newly-identified-unknowns)).

## 13. Misuse and rate-limit questions (for the owner)

1. What per-user limits apply to `requestJoin` by code, `findNearbyRooms`, and `startVote`? ([DR-05](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14))
2. Should the host be able to remove a disruptive verified member? ([DR-01](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14))
3. Is the location-spoofing limit accepted for v1? ([DR-10](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14))
4. Should individual votes be visible to members? ([U-07](09-decisions-and-open-questions.md#newly-identified-unknowns))
5. Can any active member share the invitation link, or only the host? ([U-01](09-decisions-and-open-questions.md#newly-identified-unknowns))
