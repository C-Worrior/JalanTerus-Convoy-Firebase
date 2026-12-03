# 08 — Integrations and feasibility gates

Back to [README](README.md). Sources: [PRD §10, §15](../JalanTerus-PRD.md), [Stack §8-10, §12-13](../Stack.md). **Supported intent is not verified capability.** Every row below is unverified until its proof is recorded. Re-check current official provider documentation at implementation time; this package makes no claim about current SDK behaviour.

## 1. Integration register

| ID | Integration | Purpose | Data exchanged | Responsibility boundary | Status | Owner (Proposed) | Blocks | Proof needed | Fallback | Product approval needed |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| I-01 | Google Navigation SDK | In-app guidance and the map layer | Destination, stops, optional route token; device location | App: guidance only; never writes canonical route | Feasibility gate S1 | Android lead | NAV-01..05, CP-03, SOS-03, M1 | S1 pass criteria | Destination + stops only; each device routes independently (allowed by NAV-05) | Route deviation acceptance [DR-04](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| I-02 | Google Routes API | Canonical route, polyline, ETA, route token | Origin, stops, destination, travel mode | Backend computes; RTDB stores | Feasibility gate S1 | Backend lead | NAV-02, NAV-05, VOTE-09/10/13 | Token returned for DRIVE and TWO_WHEELER in Malaysia; constraints (routing preference, waypoints, lifetime) checked | Polyline + ETA without token | If two-wheeler unsupported, transport-mode scope changes |
| I-03 | Places SDK (app) / Places API (New) Text Search (backend) | Search, place identity, AI grounding | Text query, place ID | App search; backend grounding | Proposed | Backend lead | NAV-01, VOTE-01, AI-09 | Text Search returns routable place IDs for Malaysian queries | Manual search only | No |
| I-04 | Fused Location Provider + location foreground service | Position and heading every 3-5 s target | Coordinates, heading, accuracy, mock flag | App | Device validation | Android lead | LOC-01..03, ROOM-02/10 | Interval, accuracy, battery measured on device matrix incl. OEM phones | Longer interval documented; stale indicator | Capacity/battery targets [DR-09](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| I-05 | Firebase Auth + Google Sign-In (Credential Manager) | Stable identity | Google credential, ID token | Firebase Auth | Proposed | Android lead | ROOM-11 and all | Same UID after reinstall (AT-32) | None (required) | Account recovery [DR-02](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| I-06 | RTDB + Security Rules | Shared state | All room state | Backend writes; narrow client writes | Proposed | Backend lead | All shared features | Rules tests; listener scope; transaction behaviour | None (core) | No |
| I-07 | Cloud Functions + Cloud Tasks | Trusted commands; deadline backstop | Commands; task payloads `{roomId, roundId}` | Backend | Feasibility gate S5 | Backend lead | VOTE-05/06/12/13 | S5 pass criteria | Lazy finalization + shorter backstop schedule | No |
| I-08 | Cloud Scheduler | Hourly room expiry | none | Backend | Proposed | Backend lead | ROOM-08 | Sweep deletes inactive rooms in staging | None needed | No |
| I-09 | FCM | SOS notification attempts | Data `{type, roomId, incidentId}` | Backend sends; app handles | Feasibility gate S4 | Android + backend | SOS-07 | S4 pass criteria | Documented limits; in-app RTDB state | No claim beyond recorded results |
| I-10 | ILMU text | Preference conversation, recommendations | Conversation text, stage, place context | Backend only (secret) | Feasibility gate S2 | Backend lead | AI-01..06 | Category-first conversation; structured output; English and Malay | Disable AI; manual proposals | Yes if AI removed |
| I-11 | ILMU speech-to-text | Voice input | Phone audio (format **TBD**) | Backend | Feasibility gate S2 | Backend lead | AI-04, voice commands [U-02](09-decisions-and-open-questions.md#newly-identified-unknowns) | Transcribes Android recording; conversion needs known | Android on-device recognizer | Yes (AI-08 changes if speech is device-only) |
| I-12 | ILMU text-to-speech | Shared AI speech | Assistant text -> audio | Backend -> Cloud Storage | Feasibility gate S2 | Backend lead | AI-03, AI-08 | Audio plays on phone; latency recorded | Text-only AI with on-device speech | **Yes**: AI-08 changes (Stack §13) |
| I-13 | Cloud Storage + signed URLs | Distribute AI speech | Audio objects | Backend only | Proposed | Backend lead | AI-08 | Signed URL playback on device; deny-all rules | None | No |
| I-14 | Spotify Accounts (PKCE) + Web API | Host playlist edits, player operations | Host OAuth tokens (device only), playlist IDs | Host device only | Feasibility gate S3 | Android lead | MUSIC-01/02 | Host Premium authorizes, reads/edits playlist | Metadata + host controls only, labelled | — |
| I-15 | Spotify App Remote | Host playback control | Commands to installed Spotify app | Host device | Feasibility gate S3 | Android lead | MUSIC-02 | Play, pause, skip work | As above | — |
| I-16 | Member listening (MUSIC-06) | Members listen in own Spotify | Shared playlist link | Member device, own account | Adopted default, gated | Product owner | MUSIC-03/05/06 | Free and Premium member open shared playlist; transfer-playback behaviour recorded | "Member listening not validated" label | **Yes**: MUSIC-06 acceptance [DR-06](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| I-17 | Google Code Scanner + ZXing core | Scan and render Co-Pilot QR | `sessionId` + join token | App | Proposed | Android lead | CP-02/06/07 | Scan works on device matrix | Manual code entry not specified | — |
| I-18 | Android App Links + Firebase Hosting | Invitation links | Invite URL | Hosting serves `assetlinks.json` | Proposed | Android + backend | ROOM-01 | Link verification on device; custom-scheme fallback | Room code entry | No |
| I-19 | Play Integrity API | Reduce tampered clients | Integrity token -> verdict | App + backend | Optional | Backend lead | ROOM-10 (supporting) | Verdict obtained in dev | Omit | Spoofing acceptance [DR-10](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) |
| I-20 | LiveKit Cloud + Android SDK | Optional Walkie-Talkie | Audio media; participant grants | Backend tokens/permissions; app media | Optional; provider choice open ([C-01](09-decisions-and-open-questions.md#conflicts-between-sources)) | Android + backend | VOICE-01..04 | Mute All blocks self-unmute via server permission; exceptions restore correctly | Exclude Walkie-Talkie from release | Provider choice; exclusion listing |
| I-21 | geofire-common | Geohash encode and range query | Coordinates (backend only) | Backend | Proposed; verify version | Backend lead | ROOM-07 | Discovery returns correct rooms at ~200 m in tests | Distance scan over small index | No |

## 2. Feasibility spikes (Stack §13, M0)

| Spike | Steps | Pass | If it fails | Requirements gated |
| --- | --- | --- | --- | --- |
| S1 Navigation and route token | Navigation SDK sample with terms accepted; device A guides to destination with one stop; backend `computeRoutes` requests token; both devices set destinations with token; device B starts about 300 m from origin; force a deviation | Both accept token; A matches token polyline; B's behaviour and rerouting recorded; markers and route line drawn on the SDK map without guidance; no standalone Maps SDK in dependency tree | Canonical route = destination + stops only; independent routing (NAV-05) | NAV-01..05, LOC-03, CP-03, SOS-03, VOTE-09/10/13 |
| S2 ILMU text and speech | Callable with Secret Manager key; check base URL, auth, model ID, structured output, English and Malay, STT formats from Android recording, TTS format and playback, rate limits, data terms; resolve suggestion with Places Text Search | Category-first conversation; STT transcribes phone recording; TTS plays; suggestion resolves to routable place ID; latency recorded | Text-only AI with on-device speech; product acceptance required | AI-01..09, VOTE-05 voice path |
| S3 Spotify | Premium host authorizes via PKCE; Web API reads/edits playlist; App Remote play/pause/skip; free and Premium member open playlist; record transfer playback | Host controls work; MUSIC-06 member path works for tested account types | Host controls + metadata only, labelled "member listening not validated" | MUSIC-01..06 |
| S4 FCM delivery | High-priority message on SOS channel with deep link; test foreground, background, locked, swiped away, force-stopped, offline then online, notifications denied; one stock + one Xiaomi/Oppo/Vivo | Results recorded per state/device; tap opens current incident incl. resolved; denied-notification app shows active SOS on open; force-stopped expected to fail | Document limits; never claim delivery beyond results | SOS-07 |
| S5 Cloud Tasks finalizer | Enqueue finalizer at `expiresAt` 20 times; measure delay; force duplicate; check emulator support | Duplicates change nothing; vote after `expiresAt` rejected before task runs; delay distribution recorded | Lazy finalization + shorter backstop schedule | VOTE-05, VOTE-06, VOTE-12, VOTE-13 |

## 3. Gate dependencies

```mermaid
flowchart LR
    S1["S1 Navigation and route token"] -->|"pass or fallback"| M1["M1 Navigation and convoy foundation"]
    S5["S5 Cloud Tasks finalizer"] -->|"pass or fallback"| M2["M2 Coordinated decisions"]
    S4["S4 FCM delivery"] -->|"results recorded"| M3["M3 Co-Pilot and SOS"]
    S2["S2 ILMU text and speech"] -->|"pass or accepted fallback"| M4["M4 AI and music"]
    S3["S3 Spotify"] -->|"pass or accepted fallback"| M4
    LKc["LiveKit choice C-01"] -->|"if voice ships"| M5["M5 Optional voice and hardening"]
    M1 -->|"foundation"| M2
    M2 -->|"decisions"| M3
    M3 -->|"assistance"| M4
    M4 -->|"integrations"| M5
```

Spikes can run before their features are built (PRD §15). A failed spike applies its fallback; where the fallback changes agreed behaviour (S2 speech, S3 member listening), product acceptance must be recorded in [09](09-decisions-and-open-questions.md) before the capability is called complete.

## 4. Boundaries that must not blur

- Optional Walkie-Talkie does **not** replace core buttons/text (VOICE-05) and does **not** carry shared AI speech; AI speech uses Cloud Storage (AI-08).
- Spotify: never distribute host credentials, never relay captured Spotify audio through LiveKit, no promise of synchronized playback (PRD §10).
- A drawn route line is not completed navigation; track metadata is not completed listening; simulated SOS delivery is not delivery; prerecorded AI answers are not integration (PRD §15).
- ILMU Code (a coding product) does not by itself grant runtime API access (PRD §10).

## 5. Official documentation to re-verify

Navigation SDK overview and planned routes/route tokens; Places API (New); Routes API; Fused Location Provider; Android location foreground services; Firebase task queue functions and Cloud Tasks common pitfalls; FCM Android reception; ILMU overview, speech-to-text, text-to-speech; Spotify Web API, Android SDK, PKCE flow, transfer playback; LiveKit Android SDK, participant management, access tokens; Google Code Scanner. Links are listed in [Stack.md](../Stack.md) next to each claim.
