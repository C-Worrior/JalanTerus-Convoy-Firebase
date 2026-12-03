# 01 — Context and stakeholders

Back to [README](README.md). C4-inspired system-context viewpoint. Sources: [PRD §2, §5, §10](../JalanTerus-PRD.md), [Stack §2-3](../Stack.md).

## 1. System context

JalanTerus consists of **the Android app** and **the JalanTerus backend** (Firebase project: Auth configuration, RTDB, Cloud Functions, Cloud Tasks queues, scheduled function, Cloud Storage bucket, FCM sender, Hosting site). Everything else is an external system that JalanTerus calls but does not operate.

```mermaid
flowchart LR
    subgraph People["People and roles"]
        Host["Convoy host"]
        Member["Convoy member: driver, rider, passenger"]
        Driver["Co-Pilot driver"]
        Copilot["Co-pilot passenger"]
    end
    subgraph JT["JalanTerus system"]
        App["Android app"]
        Backend["JalanTerus backend: Firebase project asia-southeast1"]
    end
    subgraph Providers["External systems"]
        Google["Google Maps Platform: Navigation, Places, Routes"]
        GSignIn["Google Sign-In identity"]
        ILMU["ILMU API"]
        Spot["Spotify"]
        LK["LiveKit Cloud (optional)"]
        Play["Google Play services: location, Code Scanner, Play Integrity"]
    end
    Host -->|"create room, approve entry, host decisions"| App
    Member -->|"join, propose, vote, SOS"| App
    Driver -->|"start session, Approve"| App
    Copilot -->|"scan QR, propose"| App
    App -->|"authenticated commands, own location writes"| Backend
    Backend -->|"shared state listeners, push"| App
    App -->|"guidance, place search"| Google
    Backend -->|"route compute, place grounding"| Google
    App -->|"sign-in credential"| GSignIn
    Backend -->|"text, STT, TTS requests"| ILMU
    App -->|"PKCE auth, playlist, playback control"| Spot
    App -->|"audio room media"| LK
    Backend -->|"participant tokens, permissions"| LK
    App -->|"fused location, QR scan, integrity token"| Play
```

**Implications.** The app calls Google SDKs and Spotify directly from the device; the backend calls Routes/Places web services, ILMU, and LiveKit server APIs with backend-held secrets. Spotify host tokens never reach the backend or other members (MUSIC, Stack §9.2). The backend is the only party that can change shared decisions.

## 2. Trust boundaries

| Boundary | Inside | Outside | What crosses it | Enforcement |
| --- | --- | --- | --- | --- |
| TB-1 Device / backend | Cloud Functions, Admin SDK writes | Android app (assumed modifiable) | Callable requests with Firebase ID token; RTDB reads/writes | Verified auth context; RTDB Security Rules; backend role checks |
| TB-2 Backend / providers | Secret Manager, function code | ILMU, Routes/Places, LiveKit, FCM | API calls with server credentials | Secrets never in APK or RTDB |
| TB-3 Device / providers | App process | Google SDKs, Spotify, LiveKit media | Restricted mobile API keys, user OAuth tokens, LiveKit participant token | Key restrictions; PKCE; short-lived backend-issued tokens |
| TB-4 Member / member | One user's data | Other users | Locations, votes, SOS records via RTDB | Rules: active-member reads; owner-only location writes |
| TB-5 Convoy room / Co-Pilot session | Room membership | Co-Pilot access | Nothing implicit | Separate records; QR token required (CP-06) |

## 3. Stakeholders and concerns

| Stakeholder | Main concerns | Where addressed |
| --- | --- | --- |
| Product owner | Scope preserved, open decisions visible, integration claims honest | [09](09-decisions-and-open-questions.md), [08](08-integrations-and-feasibility-gates.md), [10](10-requirement-traceability.md) |
| Convoy host | Control over entry, fallback decisions, host offline behaviour, single-tap controls while driving | ROOM-03/04/09, VOTE-08/12, UX-04 |
| Convoy member | Fair one-person-one-vote, seeing the group, recovering when separated, privacy of location | VOTE-02/07, LOC-01..03, NAV-03, [05](05-security-privacy-and-threat-model.md) |
| Co-Pilot driver | Retains approval control; can remove passenger | CP-04/05, UX-03 |
| Co-pilot passenger | Simple QR join; clear when access ends | CP-02/05/06 |
| Member needing help | SOS persists until resolved; others see responses | SOS-01..10 |
| Users who cannot or will not speak | Buttons and text for every core task | UX-01/02, VOICE-05 |
| Engineering team / AI agents | Unambiguous contracts, ownership of each write, testable rules | [02](02-system-architecture.md), [03](03-data-model-and-erd.md), [04](04-interfaces-and-command-contracts.md) |
| QA | Mapped acceptance tests, device matrix, spike results | [10](10-requirement-traceability.md), [06](06-reliability-performance-and-observability.md), [07](07-deployment-and-environments.md) |
| Operations / billing owner | Blaze plan, Maps Platform quotas, provider accounts, secrets | [07](07-deployment-and-environments.md) |

## 4. External systems

| External system | Used by | Purpose | Status |
| --- | --- | --- | --- |
| Google Navigation SDK (in app) | App | Turn-by-turn guidance and the map layer | Feasibility gate S1 |
| Google Places SDK (in app) / Places API (New) Text Search (backend) | App / backend | Search, place identity, AI grounding (AI-09) | Proposed per Stack |
| Google Routes API | Backend | Canonical convoy route computation, route token | Feasibility gate S1 |
| Fused Location Provider | App | Position and heading | Device tests |
| Google Sign-In via Credential Manager | App | Identity for Firebase Auth | Confirmed default ROOM-11 |
| Google Code Scanner | App | Co-Pilot QR scanning | Proposed per Stack |
| Play Integrity API | App + backend | Optional tamper signal | Optional; does not prevent spoofing |
| ILMU runtime API | Backend | Conversation, STT, TTS | Feasibility gate S2 |
| Spotify Web API / App Remote | Host app | Playlist edits and playback control | Feasibility gate S3 |
| LiveKit Cloud | App + backend | Optional group call | Optional; provider choice see [C-01](09-decisions-and-open-questions.md#conflicts-between-sources) |

FCM, Firebase Hosting, Cloud Tasks, Cloud Scheduler, Secret Manager, and Cloud Storage are managed services operated by Google but configured as **part of the JalanTerus backend** in this package.
