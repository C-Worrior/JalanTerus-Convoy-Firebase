# 07 — Deployment and environments

Back to [README](README.md). Sources: [Stack §2, §11, §13](../Stack.md), [PRD §11, §15](../JalanTerus-PRD.md). **Proposed.** No Firebase project, billing account, provider account, or cloud resource has been created by this package, and none should be created solely because this document lists it.

## 1. Environment topology (Proposed)

| Environment | Purpose | Backend | Providers | Data |
| --- | --- | --- | --- | --- |
| Local | Developer loop, Rules and function tests | Firebase Local Emulator Suite (auth, database, functions, storage, hosting) | Mocks clearly labelled; no real ILMU/Spotify/FCM | Synthetic only |
| Dev | Integration spikes S1-S5, early device tests | Firebase project `dev` (Blaze) | Real provider sandboxes/test accounts | Synthetic and tester data |
| Staging | Release candidate, multi-device acceptance tests | Firebase project `staging` (Blaze), same config as prod | Real providers, tester accounts (Spotify allow-list) | Tester data; deleted by room expiry |
| Prod | Pilot users | Firebase project `prod` (Blaze) | Real providers | Real users; ROOM-08 deletion applies |

Project names are **TBD**. Separate projects isolate data, keys, quotas, and App Links domains ([ADR-06](09-decisions-and-open-questions.md#proposed-architecture-decisions)).

```mermaid
flowchart LR
    subgraph Local["Developer machine"]
        Emu["Firebase Emulator Suite"]
        Tests["node:test and rules-unit-testing"]
    end
    subgraph Dev["Firebase dev project"]
        DevFn["Functions, RTDB, Storage, Tasks"]
    end
    subgraph Stg["Firebase staging project"]
        StgFn["Functions, RTDB, Storage, Tasks"]
    end
    subgraph Prd["Firebase prod project"]
        PrdFn["Functions, RTDB, Storage, Tasks"]
    end
    Phones["Test device matrix"]
    Tests -->|"run against"| Emu
    Emu -->|"passing build deploys to"| DevFn
    DevFn -->|"spikes and device tests pass"| StgFn
    StgFn -->|"release gates pass"| PrdFn
    Phones -->|"debug build"| DevFn
    Phones -->|"release-candidate build"| StgFn
```

## 2. Local emulation versus real validation

| Can be verified in the Emulator Suite | Requires real devices and providers |
| --- | --- |
| Security Rules matrix (`@firebase/rules-unit-testing`) | Navigation SDK guidance, route tokens, deviation (S1) |
| Pure rules: tally, distance, freshness, deadline logic (`node:test`) | ILMU text/STT/TTS, latency, languages (S2) |
| Command flows against emulated RTDB and Auth | Spotify PKCE, App Remote, member listening (S3) |
| Transactions under concurrency (approximate) | FCM delivery per device state (S4) |
| Storage deny-all rules | Cloud Tasks dispatch delay and duplicates (S5); emulator support for task queue functions must be checked |
| Hosting of `assetlinks.json` content | App Link verification on device |
| — | Location foreground service, battery, OEM power managers |

Emulator results are never evidence that a provider integration works (Stack §13).

## 3. Firebase and Google Cloud configuration per project

| Item | Setting | Status |
| --- | --- | --- |
| Billing plan | Blaze (required to deploy Cloud Functions) | Prerequisite; owner decision and cost check |
| Android app registration | Application ID (**TBD**), SHA-1/SHA-256 of debug, upload, and Play signing keys | Required for Google Sign-In and App Links |
| Auth | Google provider enabled | ROOM-11 |
| RTDB | Instance in asia-southeast1; `database.rules.json` deployed from repo | PRD §11 |
| Functions | 2nd gen, TypeScript, region asia-southeast1, Node runtime version **TBD** (current supported) | Stack §2 |
| Task queues | `vote-finalize`, `awaiting-host`, `route-apply` (names Proposed), region asia-southeast1 | S5 |
| Scheduler | Hourly `sweepExpiredRooms` | ROOM-08 |
| Storage | Bucket for AI speech, location proposed asia-southeast1; `storage.rules` deny all | AI-08 |
| Hosting | Site on App Links domain (**TBD**) serving `/.well-known/assetlinks.json` | ROOM-01 |
| FCM | Enabled; Android notification channel for SOS defined in app | SOS-07 |
| Secret Manager | `ILMU_API_KEY`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`, `MAPS_SERVER_KEY` (names Proposed) as Functions secret parameters | Stack §11 |
| Play Integrity | Optional; Play Console linkage if adopted | Optional |

## 4. Android build configuration

- Gradle version catalog; Firebase Android BoM; supported stable SDK versions chosen at setup (Stack §4).
- Navigation SDK included **without** the standalone Maps SDK; dependency tree checked (S1).
- Minimum Android version: highest minimum among selected SDKs (**Decision required** [DR-03](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)).
- Build variants per environment (Proposed): each with its own `google-services.json`, Maps mobile key restricted to package + certificate, App Links host, and custom-scheme fallback.
- No secrets in the APK beyond restricted mobile keys and the public Spotify client ID.
- Manifest: location foreground service type, notification permission request at the SOS task, camera at QR scan, microphone only at voice/AI speech input (PRD §11 permissions).

## 5. Provider accounts and cost prerequisites

| Provider | Prerequisite | Cost/quota note |
| --- | --- | --- |
| Google Maps Platform | Billing account; enable Navigation SDK, Places, Routes; restricted keys | Usage-based; quotas and pricing must be checked; Navigation SDK terms dialog required (S1) |
| Firebase | Blaze plan per project | Usage-based; RTDB bandwidth driven by location fan-out ([06](06-reliability-performance-and-observability.md)) |
| ILMU | Runtime API access (not just a coding-tool subscription), model, speech entitlements | Unknown until S2 |
| Spotify | Registered app, redirect URI, scopes, development-mode allow-listed testers; Premium for host playback control | Development-mode tester limit must be checked |
| LiveKit (optional) | Cloud project and API credentials | Unknown; only if voice ships |

None of these is assumed free or enabled by creating a Firebase project (Stack §11).

## 6. Deployment dependencies and order

1. Billing and projects exist (owner action).
2. Secrets created in Secret Manager per project.
3. Deploy `database.rules.json` and `storage.rules` before functions that write data.
4. Deploy functions and task queues; then scheduler.
5. Deploy Hosting `assetlinks.json` with the release signing fingerprints.
6. Release Android build pointing to the matching project.

Rules and functions are deployed from the repository (Firebase CLI, Proposed); manual console edits are avoided so environments stay reproducible.

## 7. Backup, restore, and deletion

The sources specify deletion at room end and latest-location-only storage; they do not specify backups. RTDB backups would retain room data past room end, so any backup policy is **Decision required** ([U-22](09-decisions-and-open-questions.md#newly-identified-unknowns)). Code, Rules, and configuration are restorable from the repository. Cloud Storage AI audio is deleted with the room; no object versioning is proposed.

## 8. Release gates

| Gate | Evidence required | Source |
| --- | --- | --- |
| G0 Spikes | S1-S5 results recorded; fallbacks applied where failed, with product acceptance where scope changes (S2 text-only, S3 MUSIC-06) | PRD §15 M0 |
| G1 Rules and business logic | Rules tests and pure-logic tests pass in emulator; AT-27 direct-write denials | Stack §2 |
| G2 Milestone acceptance | AT mapping per milestone in PRD §15 passes on the device matrix | PRD §14-15 |
| G3 Device matrix | Stock Android + at least one Xiaomi/Oppo/Vivo; background location and SOS states recorded | PRD §11, S4 |
| G4 Decisions | Blocking decisions in [09](09-decisions-and-open-questions.md) resolved or exclusions accepted | PRD §17 |
| G5 Scope truth | Release notes list excluded or unvalidated integrations (for example Walkie-Talkie excluded, member listening not validated) | PRD §17 |
