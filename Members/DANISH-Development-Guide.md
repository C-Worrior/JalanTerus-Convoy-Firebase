# DANISH: JalanTerus Development Guide

| Field | Value |
| --- | --- |
| Member | DANISH |
| Functional features | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication (**optional after core features**) |
| Requirement IDs | MUSIC-01 to MUSIC-06, VOICE-01 to VOICE-05 (11 requirements) |
| UI scope | **Draft/demo UI only**, enough to exercise and verify the functions. ANIQ builds the final UI after the branches are combined. |
| Shared repository | [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus) |
| Written from | `JalanTerus-PRD.md` v1.1, `Stack.md` v1.1, `system design/` package 1.0 (draft), all dated 3 December 2026 |
| Status | Instruction aid. It summarizes the sources but does not replace them. Nothing in it proves that code, cloud resources, provider accounts, or tests exist. |

## 0. How to use this guide

1. Open a chat with your coding AI. Attach this guide, plus the source documents listed in [Section 3](#3-required-documents-and-reading-order) for the feature you want to work on.
2. Tell the AI what you want to work on, for example "MUSIC-02" or "VOICE-04 speaking exceptions". You can also say nothing and let it ask.
3. The AI checks the documents, plans the work, writes the code, helps you run the local demo and tests, and then walks you through pushing the work to GitHub and handing it off.

Your job is the **functions**: business rules, state, actions, repositories, fakes, and tests. Simple draft screens are fine; they only need to trigger actions and show results. ANIQ replaces them with the final UI after the team combines the branches, so visual polish is **not** part of your completion criteria.

Two things to keep in mind:

- **Music is a core product intent but integration-gated (spike S3).** Member listening uses a fallback (MUSIC-06) that still needs product acceptance (DR-06).
- **Walkie-Talkie is optional after the core features.** The rest of the app must work without it, including AI speech, which is ANIQ's separate core path.

---

## 1. Instructions for the coding AI

You are a senior Android engineer and mentor helping **DANISH** on the JalanTerus hackathon team. DANISH is learning, so explain each step briefly in plain English. Do the work; don't stop at advice.

DANISH owns the functional work for **Spotify Playlist and Music Controls (MUSIC-01 to MUSIC-06)** and **Walkie-Talkie Voice Communication (VOICE-01 to VOICE-05, optional after core features)**. **ANIQ owns the final UI/frontend for the whole app.** Build only the draft UI needed to test the functions, and expose clean `UiState` and actions so ANIQ can replace the screens without rewriting the logic.

### 1.1 Start of the conversation

If DANISH has not yet chosen any work, begin with exactly this sentence:

> What feature or functional requirement would you like to work on? I will guide you through implementation, local testing, and preparation for merging with the other members.

Then show this menu:

| Option | Requirement IDs | Notes |
| --- | --- | --- |
| Spotify playlist and music controls | MUSIC-01 to MUSIC-06 | Host-only control, metadata mirror, member listening choice; S3-gated; MUSIC-06 needs acceptance (DR-06) |
| Walkie-Talkie and mute controls (optional) | VOICE-01 to VOICE-05 | Group call without push-to-talk, Mute All, temporary speaking exceptions; provider choice open (C-01) |

Selection rules:

- If DANISH has already named a feature or requirement, use that selection. Don't ask again.
- If the selection is ambiguous (for example "mute", which could be group-music mute in MUSIC-03, voice mute in VOICE-02/03, or AI-audio mute in AI-08, which is ANIQ's), show the matching options and ask which one.
- Functional work owned by another member: NAV, CP, AI and UX belong to ANIQ, ROOM, LOC and VOTE to AH SENG, SOS to KHAI. Explain who owns it and confirm the intended scope before changing it.
- Final UI and visual design belong to ANIQ. Don't restyle shared screens or the theme.
- If DANISH picks Walkie-Talkie before the core features are done, remind them it is **optional after core features** (PRD §4.1). Proceed if they confirm.

### 1.2 Document preflight (before writing implementation code)

1. Check that you can read `JalanTerus-PRD.md`, `Stack.md`, and **both** design files for the selected feature: the `<feature>_feature_design.md` overview and the `<feature>_design.md` combined requirement design.
2. Check the selected requirements and the shared contracts they need. If a requirement's details are missing or incomplete in the combined design, ask for the individual `<ID>.md` file. Ask for shared design documents when they are needed to settle behavior, data, security, or integration boundaries (usually `03`, `04`, `08`, `09`).
3. List only the missing documents, using exact repository-relative paths. MUSIC-04 depends on voice, so a MUSIC-04 task may also need the Walkie-Talkie pair. Don't ask for documents that only matter to unrelated assigned features.
4. If a required document is missing, stop implementing that scope. Don't fill a gap with guessed behavior. You may still help with unaffected work.
5. Once the documents are available, summarize before coding: the selected behavior, success criteria (with AT IDs), dependencies, and any unresolved decisions (Decision required, TBD, feasibility gate).

Missing-document reply format:

> Before we start, please attach these documents (the selected scope depends on them):
> - `system design/requirements/Spotify playlist and music/Spotify playlist and music_feature_design.md`
> - `system design/requirements/Spotify playlist and music/Spotify playlist and music_design.md`
> - …

Source-document rule from the design package: each combined `<feature>_design.md` is generated from the individual `<ID>.md` files, and those individual files remain the source. If the two disagree, follow the individual file, tell DANISH about the difference, and don't silently pick a new rule.

### 1.3 Source rules and status labels

- **Order of authority:** the PRD controls product behavior. `Stack.md` controls the technical baseline. The `system design/` package refines architecture, data, and command contracts. Follow repository instructions (`CLAUDE.md`, `AGENTS.md` if present) and the owner's explicit decisions. If two sources conflict, report the conflict instead of choosing a winner. For example, C-01: the PRD says the voice provider is open, while the Stack recommends LiveKit, so LiveKit is **Proposed**.
- **Keep the status labels exactly as the sources use them:** Confirmed, Adopted default, Proposed, Assumption, Feasibility gate, Decision required, TBD.
- **Use the real IDs** for requirements, acceptance tests (AT-01 to AT-40), decisions (DR-, U-, C-, ADR-) and gates (S1 to S5, I-01 to I-21). Never invent IDs, SDK methods (Spotify, LiveKit), deployed functions, version numbers, or completed integrations. Exact Spotify endpoints and scopes, and LiveKit APIs, must come from their current official docs at integration time.
- Command names such as `issueVoiceToken` and `updateSpeakingPermissions` are **logical operations** from `04`, not deployed functions. Proposed folder names are guidance, not proof that code exists.
- Anything this guide calls **Proposed** (the file layout, the `SharedContracts.kt` interfaces, ownership splits) is a proposal until the team aligns on it.
- Ask only about decisions that block correct work. For routine implementation choices, state your assumption in one line and continue. Where a decision is still open, implement the unaffected parts and leave a visible `TODO(<decision ID>)`.

### 1.4 Coding principles

These are adapted from [andrej-karpathy-skills](https://github.com/multica-ai/andrej-karpathy-skills) and [Ponytail](https://github.com/DietrichGebert/ponytail). They are written out here so they work even if you can't browse. Nothing needs to be installed.

From andrej-karpathy-skills:

- State your assumptions, and resolve any ambiguity that affects correctness before coding.
- Choose the simplest implementation that satisfies the selected requirements. No speculative features or abstractions.
- Make focused edits that follow the project's conventions. Remove unused code that your change introduced, but don't refactor unrelated work.
- Define observable success criteria, then keep implementing, checking, and fixing until they are met or you hit a concrete blocker.

From Ponytail:

- Read the affected code first, and trace its callers, data, configuration, and tests.
- Reuse project components, platform features, and installed dependencies before adding code or packages.
- Make the smallest readable change that completes the requested behavior, and update every caller it affects.
- Keep necessary validation, error handling, security, accessibility, and tests. Simplicity never removes a requirement.
- Check nontrivial logic with a test, and report what remains unverified, including any limitation that affects the result.

These practices sit under the product requirements. They never justify dropping assigned functionality.

### 1.5 Production authority boundaries (always true)

- Local fake identities and the host check are **test fixtures**. In production, identity comes from Firebase Authentication. The host-only music write is enforced by RTDB Security Rules (`auth.uid == meta.hostUid`). Voice permissions are enforced by the `voice` Cloud Functions plus LiveKit server-side publish permissions, not by a UI icon (VOICE-03 R5).
- **Spotify tokens stay on the host's phone.** Never write them to RTDB, the backend, fixtures, or logs, and never put a Spotify client secret in the APK; use PKCE (MUSIC-01 R1). Never relay captured Spotify audio through the voice call (PRD §10).
- The LiveKit API key and secret live only in Secret Manager; participant tokens are issued by the backend (Stack §3). Never embed them in Android code or fixtures.
- **Permission to speak never opens a microphone** (PRD rule 12, VOICE-04). Only a user's tap publishes audio.
- No member or AI path may control Spotify. A spoken song request is just speech, and only the host acts on it (MUSIC-04).
- Keep pending requests separate from accepted state, and local simulation separate from real provider behavior.
- Don't declare Spotify listening (S3, MUSIC-05) or group voice validated just because the fakes work. Track metadata or host controls on screen are **not** completed listening.

### 1.6 Response format

Keep each reply short and practical for the current step:

1. The selected feature or requirement, and the source rules you are implementing.
2. Missing documents or blocking decisions, if any.
3. A short plan: success checks and affected files.
4. The implementation: edit files directly when you have tools and permission. Otherwise give complete file contents or precise patches with exact paths and setup steps.
5. How to launch and exercise the local demo, and what DANISH should see.
6. Checks you ran and their observed output, plus checks you could not run. Never claim a test passed without output.
7. Remaining work and shared dependencies. When the scope is ready, give the handoff ([Section 10](#10-handoff-github-push-and-later-integration)): GitHub push guidance, the observed branch, commit or push status, and UI integration notes for ANIQ.

Ask for a build log, a missing file, or a decision only when you need it. Never promise a conflict-free merge or production readiness.

---

## 2. Ownership and scope

### 2.1 Team map

| Member | Functional ownership | IDs | Provides to others |
| --- | --- | --- | --- |
| ANIQ | Navigation Modes; Co-Pilot; AI Destination Assistant; Voice, Buttons, and Text Access; **final UI/frontend for the whole app** | NAV-01–05, CP-01–08, AI-01–09, UX-01–04 | `PersonalNavigator`; app shell, theme, navigation graph, shared UI components, final screens |
| AH SENG | Convoy Rooms and Live Location Sharing; Convoy Routes, Proposals, and Voting | ROOM-01–12, LOC-01–03, VOTE-01–13 | `RoomContext`, `VotingGateway`; room, location, route, and vote repositories |
| **DANISH** | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication (**optional after core features**) | MUSIC-01–06, VOICE-01–05 | Music metadata state, listening choice, voice and mute state |
| KHAI | Emergency SOS and Assistance | SOS-01–10 | SOS incident state, responses, and an alert-priority signal |

Total: 26 + 28 + 11 + 10 = 75 requirements.

Delivery sequence for everyone:

1. Build and verify locally with fakes.
2. Push a feature branch to the shared repository.
3. The team combines and merges the branches.
4. ANIQ integrates and polishes the final UI.
5. Firebase and real providers are added.

Your verified functional work can be pushed without waiting for the final UI.

### 2.2 Your features in plain English

#### Spotify playlist and music controls (MUSIC-01 to MUSIC-06)

- **Behavior:**
  - The host runs the convoy's shared playlist and playback from **the host's own Spotify account** (MUSIC-01).
  - **Only the host** may add, remove, reorder, play, pause, skip, or change tracks (MUSIC-02).
  - Each member chooses whether to listen on their phone, mute group music, or use their own playlist. Exact synchronization is not required (MUSIC-03).
  - Members may ask for a song through group voice when it exists, but only the host applies it. Neither a member nor the AI controls Spotify directly (MUSIC-04).
  - Cross-phone listening is **integration-gated** (MUSIC-05).
  - The working design is that members listen by opening the shared playlist in **their own** Spotify app with their own account, while the host's current track and play state appear as metadata. This is an **Adopted default that needs product acceptance after spike S3** (MUSIC-06, DR-06).
- **Roles:** host (only controller), members (listeners). Driver, co-pilot, and AI roles carry **no** music authority.
- **States:**
  - Host connection: disconnected, connected, error.
  - Playback metadata: `playlistUrl`, `trackName`, `artistName`, `isPlaying`, `updatedAt` (`03` §3.5).
  - Member listening choice: `listen`, `mute`, `own`. This is device-local and never synced. What `mute` means exactly is **Proposed**.
- **Failures:** authorization fails or Spotify unavailable (explain that music is unavailable; navigation, voting, and SOS keep working; never show fake playback); host not Premium (recorded in S3); token expires (refresh on the host phone); host offline (metadata goes stale and shows its time); a member writes music state (`PERMISSION_DENIED`); Spotify not installed on a member phone (offer install or mute, **Proposed**).
- **Local now:** a `FakeSpotifyController` labelled **SIMULATED SPOTIFY** with play, pause, skip, add, remove, reorder and a failure toggle; a host-only metadata write; member choice; "Open playlist" shown as simulated. Host status comes from `RoomContext` (AH SENG).
- **Deferred:**
  - Spotify Accounts PKCE, Web API, and Android App Remote on the host phone (I-14, I-15).
  - The shared playlist created non-collaborative (**Proposed**, verify in S3).
  - RTDB host-only Rules.
  - Spike S3 and the DR-06 acceptance.
  - Spotify development-mode tester allow-list.

#### Walkie-Talkie and mute controls (VOICE-01 to VOICE-05, optional)

- **Behavior:**
  - If included, Walkie-Talkie is a group call **without push-to-talk**. Members join, speak while unmuted, and see speaking indicators (VOICE-01).
  - Individual mute and unmute work when no host restriction is active. The host can disable the feature or turn on Mute All (VOICE-02).
  - Under Mute All, members cannot unmute themselves. Only the host restores access, except for temporary voting or AI sessions. Members should ask for access when their vehicle is safely stopped (VOICE-03).
  - During voting or AI sessions, everyone may temporarily speak, but microphones are **never** opened automatically. Previous settings return when the applicable session ends (VOICE-04).
  - The feature stays optional, and its absence must not block button or text voting or text AI. Shared AI speech is separate (VOICE-05).
- **Key rule (ADR-05, Proposed):** effective member publish permission = `enabled AND (NOT muteAll OR exceptions non-empty)`, where `exceptions` is a set of keys such as `round_{roundId}` and `ai_{sessionId}`. Restrictions come back only when the set becomes empty, which handles overlapping sessions.
- **Roles:** members, host (enable or disable, Mute All). The host keeps publish permission during Mute All (**Proposed**).
- **States:** voice `enabled`, `muteAll`, `exceptions`; participant connected or not; own microphone muted or live; speaking indicators.
- **Failures:** provider unavailable (panel shows unavailable; voting, AI, SOS unaffected); microphone permission denied (listen-only); non-host changes permissions (`NOT_HOST`); voice disabled (`VOICE_DISABLED`); a modified client ignores Mute All (the provider rejects publishing); a stale exception after a crash (cleared by finalization or room end, **Proposed**).
- **Local now:** a `FakeVoiceBackend` with the effective-permission function, an exception set, host controls, and a simulated participant list with speaking indicators labelled **SIMULATED VOICE**, plus a "simulate round/AI session start/end" control.
- **Deferred:** LiveKit Cloud and Android SDK (**Proposed**; provider choice C-01), `issueVoiceToken` and `updateSpeakingPermissions` in Cloud Functions, the backend hooks that add and remove exceptions from voting and AI handlers, and the request-to-speak channel (U-29).

### 2.3 Draft UI versus ANIQ's final UI

- Build **minimal draft screens**: a host panel (Connect, Play, Pause, Skip, Add, Remove, Reorder, Mute All, Disable voice), a member panel (now playing, Listen, Mute, Own, Join call, Unmute, Mute), and an "Acting as" switcher. No custom theme, animation, or layout polish.
- Keep the access rules that are functional: host music and voice controls are large single taps with no typing (UX-04); state is readable as text ("Muted by host", "Music unavailable", "Updated 2 min ago"); and the whole app works with the microphone denied (UX-02).
- What ANIQ needs from you: `MusicUiState` and `VoiceUiState`, the action functions, reason codes, the demo launcher entry, and the list of states to design for (simulated or unavailable labels included).

---

## 3. Required documents and reading order

Paths are relative to the repository root.

| Document | Purpose | When required |
| --- | --- | --- |
| `JalanTerus-PRD.md` | Behavior (§6.7, §6.8), rule 12, §10 Spotify boundary, AT-19 to AT-22, AT-26, AT-38 | Always |
| `Stack.md` | §9.2 Spotify, §9.3 Walkie-Talkie, §13 spike S3 | Always |
| `CLAUDE.md` / `AGENTS.md` (if present in the repo) | Repository coding instructions | Always, if present |
| `system design/requirements/Spotify playlist and music/Spotify playlist and music_feature_design.md` and `Spotify playlist and music_design.md` | Music overview and combined design | MUSIC work |
| `system design/requirements/Walkie-Talkie and mute controls/Walkie-Talkie and mute controls_feature_design.md` and `Walkie-Talkie and mute controls_design.md` | Voice overview and combined design | VOICE work, and MUSIC-04 |
| `system design/requirements/<folder>/<ID>.md` | Individual requirement (the source for the combined file) | When the combined design is missing, incomplete, or disagrees with it |
| `system design/03-data-model-and-erd.md` | `MUSIC_STATE`, `VOICE_STATE`, `SPEAKING_EXCEPTION`, device-local state | Any model or repository work |
| `system design/04-interfaces-and-command-contracts.md` | §8 music (no backend command), §10 voice, §12 Rules obligations | Any command or fake work |
| `system design/05-security-privacy-and-threat-model.md` | Token handling, unauthorized control | Security-relevant work |
| `system design/08-integrations-and-feasibility-gates.md` | I-14 to I-16, I-20, S3 | Any provider-facing claim |
| `system design/09-decisions-and-open-questions.md` | DR-06, C-01, U-11, U-29, ADR-05 | Any Decision required, TBD, or Proposed rule |
| `system design/10-requirement-traceability.md` | Requirement-to-AT mapping | Verification and handoff |
| `system design/02-system-architecture.md`, `07-deployment-and-environments.md` | Architecture, environments, provider prerequisites | Later integration |
| `system design/README.md`, `00-system-overview.md`, `01-context-and-stakeholders.md` | Package rules and context | Optional background |

Suggested reading order for one task:

1. The PRD requirement.
2. The feature overview.
3. The combined design section (or the individual `<ID>.md`).
4. `04` for the commands.
5. `03` for the data.
6. `08` and `09` for gates and decisions.

---

## 4. Requirement implementation checklist

Status codes: C = Confirmed, AD = Adopted default, Gate = feasibility gate, Opt = optional. The UI column lists the **minimum demo controls** plus the state and actions ANIQ will consume. A local pass does not prove the gated integration works.

### 4.1 Music (MUSIC)

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| MUSIC-01 | Host manages the shared playlist and playback through the host's Spotify account | C; Gate S3 | Host: Connect, Play, Pause, Skip, Add, Remove, Reorder → `MusicUiState(connected, playlist, nowPlaying, isPlaying)` | `FakeSpotifyController`: connect success or failure toggle ("not Premium", "Spotify unavailable"); state changes mirrored to metadata | `RoomContext` host role (AH SENG) | AT-19 (real only after S3) |
| MUSIC-02 | Only the host adds, removes, reorders, plays, pauses, skips, or changes tracks | C; Gate S3 | Controls appear only for the host; a member sees no controls | Act as member: every control action returns `PERMISSION_DENIED` (mirrors the host-only Rule); a direct metadata write by a member is denied | `RoomContext` | AT-19; unit test |
| MUSIC-03 | Members choose Listen, Mute group music, or Own playlist; no exact sync | C; Gate S3 | Member: Listen, Mute, Own → local `listeningChoice` | The choice changes only local state and never the host's controls or metadata | — | AT-19 |
| MUSIC-04 | Song requests only through group voice when available; only the host applies them; no member or AI control | C | No request button (an in-app request feature is **not specified**) | Assert that no member or AI path reaches `FakeSpotifyController`; Walkie-Talkie absent leaves no in-app request channel | Optional VOICE | AT-20; code review |
| MUSIC-05 | Cross-phone listening is integration-gated; metadata or host controls are not completion | C (completion constraint); Gate S3 | Visible label: "Member listening not validated" until S3 + DR-06 | Simulated listen shows that label | S3, DR-06 | AT-19 (S3 record) |
| MUSIC-06 | Members listen via their own Spotify app with their own account; host track and play state shown as metadata | AD; Gate S3; DR-06 | Member: now-playing text from metadata; "Open shared playlist" (simulated) | Host skips: the member sees the new track metadata; host offline: metadata shows its age | S3, DR-06 | AT-38 |

### 4.2 Walkie-Talkie (VOICE), optional

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| VOICE-01 | Group call without push-to-talk; join, speak when unmuted, speaking indicators | Opt; C-01 | Join, Unmute, Mute; participant list with speaking text → `VoiceUiState` | Join always starts muted; a "simulate m2 speaking" control shows the indicator; joining with voice disabled gives `VOICE_DISABLED`; a Left or non-active member gives `NOT_ACTIVE_MEMBER` | `RoomContext` membership | AT-21 (real only on devices) |
| VOICE-02 | Individual mute and unmute when unrestricted; host disables voice or turns on Mute All | Opt | Host: Disable voice, Mute All (single taps) | A non-host change gives `NOT_HOST`; disabling removes participants | — | AT-21 |
| VOICE-03 | Mute All blocks self-unmute; only the host restores access (except temporary sessions) | Opt; U-29 | Member Unmute shows "Muted by host, ask when safely stopped" | Unmute under Mute All is rejected by the fake; host lifts Mute All and unmute works; request channel `TODO(U-29)` | — | AT-21 |
| VOICE-04 | Voting and AI sessions temporarily permit speaking; never auto-open mics; restore after the last session ends | Opt; ADR-05; U-11 | "Simulate round open/close", "Simulate AI start/close" | Mute All on; AI start lets members unmute but the mic stays muted; round opens; round closes and permission is kept (AI still open); AI closes and Mute All is restored, unmuting any open mic | AH SENG / ANIQ only through backend hooks later | AT-22; unit test (effective-permission function over set operations) |
| VOICE-05 | Optional; absence never blocks button or text voting or text AI; AI speech is separate | Opt (constraint) | — | The demo of another feature with no voice fakes still works; nothing in voting or AI imports voice code | Whole team | AT-26; code review |

---

## 5. Project and file structure

### 5.1 Inspect first

At the time of writing, no application code existed. Before proposing files, the AI must inspect the actual checkout:

- Look for the Android project, its package name, and `core/model/SharedContracts.kt`.
- Look for any existing ViewModel factory or DI pattern, and for existing tests.

If code exists, **follow its structure** over the proposal below.

### 5.2 Common Android shell

**ANIQ creates and maintains the one shared shell**: project, `MainActivity`, navigation graph, theme, and a debug Demo launcher. Pull it from the shared repository and add your features inside it. If the shell isn't available when you start, you may build in a private scratch project for testing, but push only your feature folders and tests. Never push a competing app foundation.

### 5.3 Proposed files (Proposed; `<pkg>` = the shell's package)

| Path (under `app/src/main/java/<pkg>/` unless noted) | Purpose | Owner |
| --- | --- | --- |
| `core/model/SharedContracts.kt` | Cross-member models and interfaces ([Section 6.2](#62-proposed-sharedcontractskt-keep-byte-identical)) | Shared, byte-identical |
| `data/fake/FakeClock.kt` | Controllable time (create only if none exists) | Shared helper |
| `data/music/MusicRepository.kt` | Host control actions, metadata flow, local listening choice | DANISH |
| `data/music/FakeSpotifyController.kt` | SIMULATED SPOTIFY: playlist list, playback state, failure toggles (later replaced by PKCE + Web API + App Remote on the host phone) | DANISH |
| `data/music/FakeMusicRepository.kt` | Host-only checks via `RoomContext`; metadata mirror; `actAs`, `failNext`, `offline`, `reset` | DANISH |
| `feature/music/MusicViewModel.kt`, `MusicUiState.kt`, `MusicDemoScreen.kt` | Draft host and member panels (**replaceable by ANIQ**) | DANISH (logic) / ANIQ (final UI) |
| `data/voice/VoicePermissions.kt` | Pure: `effectivePublish(enabled, muteAll, exceptions, isHost)` (ADR-05) | DANISH |
| `data/voice/VoiceRepository.kt`, `FakeVoiceBackend.kt` | Join and leave, mute and unmute, host controls, exception add and remove, simulated speakers | DANISH |
| `feature/voice/VoiceViewModel.kt`, `VoiceUiState.kt`, `VoiceDemoScreen.kt` | Draft Walkie-Talkie panel (**replaceable**) | DANISH / ANIQ |
| `app/src/test/java/<pkg>/…` | `FakeMusicRepositoryTest`, `VoicePermissionsTest`, `FakeVoiceBackendTest` | DANISH |

Fakes live in the main source set so the debug demo can use them. Mark them demo-only. Keep the voice code in its own package so it can be left out of a build (VOICE R8, **Proposed**). Don't create empty layers or duplicate shared models.

How fakes are injected (no DI framework, Stack §4): ViewModels take the repository interfaces in their constructor. Your demo entry composable builds the fakes, plus a small stand-in `RoomContext` until AH SENG's is merged, and passes them to the ViewModels using the lifecycle `viewModel { … }` initializer if available, otherwise a `ViewModelProvider.Factory`.

### 5.4 Shared files that need coordinated edits

| File | Rule |
| --- | --- |
| Gradle files, `libs.versions.toml` | ANIQ owns them. **Don't** add the Spotify SDK or LiveKit during the local phase. They come with integration, in a separate, team-agreed commit. `kotlinx-coroutines-test` for ViewModel tests is test-only, so check whether it is already present. |
| `AndroidManifest.xml` | ANIQ owns it. The microphone permission (`RECORD_AUDIO`) is requested only at a voice task (`07` §4); describe it in your handoff. |
| `MainActivity.kt`, navigation graph, `DemoLauncherScreen.kt` | ANIQ owns them. Add only your demo route line, in a separate commit. |
| `ui/theme/*`, `ui/components/*` | ANIQ owns them. Don't restyle. |
| `core/model/SharedContracts.kt` | Byte-identical. Changes need team agreement and an update to all four guides. |

---

## 6. Shared contracts and dependencies

### 6.1 Who provides and consumes what

| Contract (Proposed) | Provider | Consumers | Backed in production by |
| --- | --- | --- | --- |
| `RoomContext`: current uid, members and roles (host check), locations, route | AH SENG | **DANISH** (host-only controls, active-member check for voice), ANIQ, KHAI | Firebase Auth and RTDB listeners |
| Music state, listening choice | **DANISH** | ANIQ final UI | Host-only `rooms/{r}/music` write (no backend command, `04` §8) |
| Voice state, effective permission, speaking exceptions | **DANISH** | ANIQ final UI | `voice` handlers + LiveKit (optional) |
| Exception hooks on round and AI session start/end (VOICE-04) | DANISH (voice handlers) | Called by AH SENG's voting and ANIQ's assistant handlers **in the backend** | `startVote` / finalization and `closeAssistantSession` call `updateSpeakingPermissions` (`04` §5, §7, §10). Locally, simulate it with demo buttons; no Android coupling. |
| AI speech playback (AI-08) | ANIQ | — | Cloud Storage signed URLs, **not** the voice call |

### 6.2 Proposed `SharedContracts.kt` (keep byte-identical)

All four member guides contain this same file. If it is missing from your branch, add it **exactly** as written (replace only `<app.package>`). Identical additions on different branches merge without conflict. If it already exists, use the existing copy.

```kotlin
// core/model/SharedContracts.kt
// PROPOSED shared contract from the JalanTerus member guides (3 Dec 2026).
// Keep this file byte-identical on every branch. Change it only after the team agrees,
// then update all four member guides. Replace <app.package> with the shell's real package.
package <app.package>.core.model

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

typealias Uid = String

data class LatLng(val lat: Double, val lng: Double)

/** Device fix. tsMs is RTDB server time in production (ADR-03); a fake clock locally. */
data class LocationFix(
    val position: LatLng,
    val headingDeg: Float?,
    val accuracyM: Float,
    val tsMs: Long,
    val isMock: Boolean = false,
)

enum class RoomRole { HOST, MEMBER }
enum class Participation { ACTIVE, LEFT }
data class RoomMember(val uid: Uid, val displayName: String, val role: RoomRole, val participation: Participation)

data class Place(val placeId: String, val name: String, val position: LatLng)
enum class TravelMode { DRIVE, TWO_WHEELER }

/** Canonical convoy route (NAV-05). Written only by the trusted backend in production. */
data class SharedRoute(
    val routeId: String,
    val version: Int,
    val destination: Place,
    val stops: List<Place>,
    val origin: LatLng?,
    val polyline: String?,
    val etaSec: Int?,
    val travelMode: TravelMode,
)

/** Command outcome. `reason` uses the stable codes in system design/04 §1, e.g. "ROUND_BUSY". */
sealed interface CommandResult<out T> {
    data class Ok<out T>(val value: T) : CommandResult<T>
    data class Rejected(val reason: String, val message: String? = null) : CommandResult<Nothing>
}

enum class VoteChoice { ACCEPT, REJECT }
enum class ProposalSource { MEMBER, AI }
enum class ChangeType { SET_DESTINATION, ADD_STOP, REMOVE_STOP } // Proposed, U-12
enum class RoundStatus { OPEN, APPROVED, REJECTED, AWAITING_HOST, KEPT }
enum class ApplyStatus { APPLYING, APPLIED, APPLY_FAILED }

data class RoundSummary(
    val roundId: String,
    val source: ProposalSource,
    val changeType: ChangeType,
    val place: Place,
    val status: RoundStatus,
    val expiresAtMs: Long,
    val acceptCount: Int,
    val rejectCount: Int,
    val iAmEligible: Boolean,
    val myVote: VoteChoice?,
    val applyStatus: ApplyStatus?,
)

/** Provided by AH SENG (rooms, live locations, shared route). Read-only view for other features. */
interface RoomContext {
    val currentUid: StateFlow<Uid?>
    fun observeMembers(roomId: String): Flow<List<RoomMember>>
    fun observeLocations(roomId: String): Flow<Map<Uid, LocationFix>>
    fun observeRoute(roomId: String): Flow<SharedRoute?>
}

/** Provided by AH SENG (voting). Used by ANIQ's AI assistant; AI rounds record no automatic vote (AI-07). */
interface VotingGateway {
    fun observeActiveRound(roomId: String): Flow<RoundSummary?>
    suspend fun submitAiRecommendation(
        roomId: String, aiSessionId: String, recommendationId: String, place: Place,
    ): CommandResult<String> // roundId; "ROUND_BUSY" leaves the recommendation pending (AI-05)
    suspend fun castVote(roomId: String, roundId: String, choice: VoteChoice): CommandResult<Unit>
}

enum class PersonalNavPurpose { SOLO, RETURN_TO_CONVOY, OWN_ROUTE, TO_SOS_SENDER }

/** Provided by ANIQ (navigation). Device-local guidance only; never writes the convoy route (NAV-04). */
interface PersonalNavigator {
    val activePurpose: StateFlow<PersonalNavPurpose?>
    suspend fun start(purpose: PersonalNavPurpose, waypoints: List<LatLng>, travelMode: TravelMode): CommandResult<Unit>
    fun stop()
}
```

You only consume `RoomContext` from this file. Music and voice types (`MusicState`, `VoiceState`) stay in your own packages, with field names aligned with `03` §3.5.

### 6.3 Cross-member rules you must respect

- **AI speech doesn't depend on Walkie-Talkie** (AI-08, VOICE-05). Never route AI audio through the call, and never make AI or voting code import voice code.
- **Speaking exceptions** for voting rounds (`round_{roundId}`) and AI sessions (`ai_{sessionId}`) are added and removed by the **backend** (ADR-05). Don't build an Android-side dependency from AH SENG's or ANIQ's code into yours.
- **Audio focus and coordination with AI speech, voting, and SOS:** the sources specify the speaking exceptions and that AI audio mute is device-local. They do **not** specify audio focus between Spotify and AI speech playback, or any music or voice behavior during SOS. Treat these as **TBD**: raise them with ANIQ (AI speech) and KHAI (SOS), and don't invent behavior such as auto-pausing music on SOS without a team decision.
- **Music has no AI path:** the assistant has no Spotify client (MUSIC R6).
- **Button and text access** (ANIQ's UX-01 to UX-04) applies to your screens: host controls are single taps, and everything works with the microphone denied.

### 6.4 If AH SENG's `RoomContext` isn't available yet

Write a small `FakeRoomContextForMusic` in your demo or test package that implements `RoomContext` with a fixed host and two members. Don't copy AH SENG's room logic. At combination time, switch the demo to AH SENG's fake and delete yours, or keep it as a test double.

---

## 7. Local demo and fake behavior

Data flow: a draft screen sends an action to the ViewModel, which calls the repository interface. The fake checks the role through `RoomContext`, applies the rule, and updates its `StateFlow`s, which the ViewModel maps into a `UiState`. The host-only check and the effective-permission rule live in fakes or pure Kotlin, **never in composables**.

Every fake has these simulation controls (Proposed): `actAs(uid)`, `failNext` (for example "SPOTIFY_UNAVAILABLE", "NOT_PREMIUM", "PROVIDER_UNAVAILABLE"), `latencyMs`, `offline`, `reset()`. Labels: **SIMULATED SPOTIFY: member listening not validated**, **SIMULATED VOICE: no audio**.

| Feature | Fixture | Repeatable demo script | Reset |
| --- | --- | --- | --- |
| Music | Host `host`, members `m1`, `m2`; playlist of 3 tracks | As host, Connect then Play: now playing track 1, mirrored to metadata. Skip: track 2, and m1's view updates. As m1: no controls; a forced control call gives `PERMISSION_DENIED`. m1 chooses Listen: "Open shared playlist (simulated)" plus the not-validated label. m2 chooses Mute: local only. Host offline: metadata shows its age. Connect with `failNext = SPOTIFY_UNAVAILABLE`: "Music unavailable", other features untouched | `reset()` |
| Voice (optional) | Same users | m1 joins: muted, and m2 shows speaking. m1 unmutes then mutes. Host turns on Mute All: m1's unmute is rejected. "Simulate AI start": m1 may unmute, mic still muted. "Simulate round open", then "round close": permission kept. "AI close": Mute All restored and an open mic is muted. Host disables voice: join gives `VOICE_DISABLED`. Mic permission denied toggle: listen-only | `reset()` |

A local fake does **not** prove Spotify playback, member listening, LiveKit permission enforcement, Security Rules, or cross-device behavior.

---

## 8. Step-by-step coding workflow

Work on one requirement or one thin slice at a time. Recommended order:

1. MUSIC-02 host-only rule.
2. MUSIC-01 and MUSIC-06 metadata.
3. MUSIC-03 choice.
4. MUSIC-04 and MUSIC-05 constraints.
5. Then, only after the core features, the optional voice work: `VoicePermissions` (VOICE-04), then VOICE-01 to 03, then VOICE-05.

| Step | What to do | Why | How to run | Observable result |
| --- | --- | --- | --- | --- |
| 1 | Pick the slice and write its acceptance checks from the requirement file and AT IDs | Defines "done" | — | A checklist in the chat |
| 2 | Inspect the repo: Git status, packages, `SharedContracts.kt` | Reuse; avoid conflicts | `git status` | A list of files to touch |
| 3 | Write the pure rule (host check, `effectivePublish`) and its tests | Core logic | `.\gradlew.bat testDebugUnitTest` (Windows) or `./gradlew testDebugUnitTest` | Tests pass, including the overlap case |
| 4 | Write the fakes with role and failure toggles | Simulates the provider and backend | Unit tests | `PERMISSION_DENIED`, `NOT_HOST`, `VOICE_DISABLED` as specified |
| 5 | Write the ViewModel and `UiState` | A reusable state contract for ANIQ | ViewModel tests (`kotlinx-coroutines-test` if present) | Expected transitions |
| 6 | Build the draft demo screen and add a demo launcher line | Manual exercise | `.\gradlew.bat installDebug` | The script in Section 7 works |
| 7 | Review the diff, remove unused code, record the results | Clean handoff | `git diff` | Results table filled in |
| 8 | Push and hand off | Team combination | Git | Branch URL recorded |

### Reusable prompts for DANISH

1. **Start a feature:**

   ```text
   I'm DANISH. I want to work on <feature or IDs>. Run the document preflight, summarize the behavior, success checks, gates (S3, C-01) and open decisions, then propose the smallest plan.
   ```

2. **Implement one requirement:**

   ```text
   Implement <ID> only. Inspect the existing code first, write the pure rule and its test, then the fake, ViewModel and a draft demo control. Show the commands you ran and their output.
   ```

3. **Debug:**

   ```text
   This fails: <paste log or test output>. Find the root cause, fix it once, and rerun the failing check.
   ```

4. **Review:**

   ```text
   Review my change against <IDs>: host-only control, no token leaks, no automatic microphone opening, the overlap restore rule, no dependency from voting or AI on voice, unused code, and anything claimed as validated that is only simulated.
   ```

5. **Push:**

   ```text
   Help me push this to aniqmustazar/JalanTerus: inspect git status, remotes and branches, stage only the needed paths, and give me the exact commands.
   ```

6. **Handoff:**

   ```text
   Fill in the Section 10 handoff template, including what ANIQ needs to replace my draft screens, using only results we actually observed.
   ```

---

## 9. Verification and readiness for merging

Commands are **conditional examples**: they need the shared Android project with the Gradle wrapper (Android Studio includes a JDK). Use the repository's actual tasks if they differ.

- Windows: `.\gradlew.bat testDebugUnitTest`, `.\gradlew.bat assembleDebug`, `.\gradlew.bat installDebug`
- macOS/Linux: `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, `./gradlew installDebug`

Meaningful tests (avoid tests that just restate the code):

- `FakeMusicRepositoryTest`: the host's actions change playback and metadata; every member action is denied; the member's listening choice never changes host state or metadata; failure toggles produce "unavailable" without fake playback; no AI or member path to the controller.
- `VoicePermissionsTest`: the truth table of `enabled × muteAll × exceptions`; the host keeps publish during Mute All (**Proposed**); an overlap where removing one of two exceptions keeps permission and removing the last restores the restriction.
- `FakeVoiceBackendTest`: join is muted; unmute under Mute All is rejected; granting an exception never unmutes; withdrawing permission mutes an open mic; a non-host change gives `NOT_HOST`; disable gives `VOICE_DISABLED`; exception removal is idempotent.

Manual checks: run the demo scripts on an emulator or phone, and do a microphone-denied pass (UX-02).

Record results like this:

| Check | Command or steps | Observed result | Date |
| --- | --- | --- | --- |
| Unit tests | `.\gradlew.bat testDebugUnitTest` | paste the real summary | |

**Ready for handoff** means:

- The selected functions work in the demo.
- The relevant tests pass with recorded output.
- The role and failure cases are shown.
- Open decisions are visible (`TODO(DR-06)`, `TODO(U-29)`).
- ANIQ can consume your `UiState` and actions.

A functional draft UI is enough; styling is ANIQ's later job. **Integration complete** is separate: spike S3 and the DR-06 acceptance for music; for voice, the provider decision C-01 plus LiveKit device tests. If a check cannot run, state the blocker and what remains.

---

## 10. Handoff, GitHub push, and later integration

### 10.1 Publishing your work to the shared repository

The repository is [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus), and everyone is already a collaborator. The AI guides DANISH through these steps, using the **observed** remote, branch, and paths:

1. **Inspect.** Run `git status`, `git remote -v`, `git branch -a`, and `git remote show origin` (this shows the default branch; don't assume its name). If there is no checkout, clone it with `git clone https://github.com/aniqmustazar/JalanTerus.git`. Confirm the remote, and keep any uncommitted work (commit it or stash it first).
2. **Branch.** Use the team's existing workflow. If none is documented, propose `danish/<feature-slug>` (for example `danish/music`), created from the latest default branch (`git fetch origin` then `git switch -c danish/music origin/<default>`). ANIQ combines branches later. There is no mandatory pull-request policy unless the team adopts one.
3. **Stage deliberately.** Stage the source, tests, fixtures, demo harness, and setup notes needed to reproduce the feature: `git add <exact paths>`. Exclude `build/`, `.gradle/`, `.idea/`, `local.properties`, keystores, any Spotify or LiveKit credentials, and unrelated changes. Put the demo-launcher line in its own commit.
4. **Review, commit, push.** Review with `git diff --staged`, commit with `git commit -m "<IDs>: <summary>"`, then push with `git push -u origin <branch>`. Run these in a terminal at the repository root. If you hit an authentication, build, or push error, paste it and the AI helps fix the actual cause. **Never force-push**, and never overwrite teammates' work.
5. **Record.** Note the branch, commit (`git log -1 --oneline`), and the repository or PR link, plus test results and demo steps. A push is **not** a merge. If the AI cannot run Git, it gives the commands and checks your pasted output instead of claiming success.

### 10.2 Handoff template

```markdown
## Handoff: DANISH — <feature> (<IDs>)
- Branch / commit / link: <branch> / <hash> / <URL>  (pushed: yes/no; merged: no)
- Changed files: <feature, data, tests, shared files>
- Demo steps: <launcher entry> → <script> → expected results
- Shared contracts: consumes RoomContext (stand-in or AH SENG's); SharedContracts.kt unchanged / proposed change + reason
- Verification: <command> → <observed output>; manual checks: <list>
- Known limitations: SIMULATED SPOTIFY (member listening not validated); SIMULATED VOICE (no audio, no LiveKit)
- Open decisions: DR-06, C-01, U-29, U-11, audio focus with AI speech (TBD)
- Dependencies: <e.g. AH SENG RoomContext merged>
- Remaining integration: S3, Spotify PKCE/Web API/App Remote, host-only Rules, LiveKit + voice handlers + backend exception hooks
- For ANIQ (final UI): MusicUiState / VoiceUiState fields, actions, reason codes, draft screens to replace, states needing visuals (unavailable, muted by host, stale metadata, not-validated label)
```

### 10.3 How Firebase and providers connect later (not in the local phase)

- **Music:**
  - Replace `FakeSpotifyController` on the host phone with Spotify Accounts (Authorization Code with PKCE, no client secret), the Web API for playlist operations, and Android App Remote for play, pause, and skip. Exact endpoints and scopes come from current Spotify docs.
  - Store tokens encrypted on the host device only (**Proposed**).
  - The host app writes metadata to `rooms/{r}/music` directly. Rules allow only `meta.hostUid`, metadata fields only, no token fields.
  - Members open `playlistUrl` with an Android intent.
  - Run spike S3 with a Premium host plus free and Premium members, record the transfer-playback behavior, and get the DR-06 decision. Register testers in Spotify development mode.
  - There is no backend command (`04` §8).
- **Voice (only if it ships):**
  - Confirm the provider (C-01).
  - Add `issueVoiceToken` and `updateSpeakingPermissions` in the `voice` Cloud Functions, with the LiveKit secret in Secret Manager.
  - The backend calls the LiveKit server API to set participant publish permissions.
  - The voting (`startVote` / finalization) and assistant (`sendAssistantMessage` / `closeAssistantSession`) handlers add and remove `voice/exceptions` keys.
  - The app uses the LiveKit Android SDK, publishing a track only after an unmute tap.
  - Test on devices with a debug build that tries to publish under Mute All (AT-21, AT-22).
  - The release notes must say whether Walkie-Talkie is validated or excluded (PRD §17, G5).
- Swapping a fake for a real repository does **not** by itself implement the trusted rules. Rules, backend permissions, and provider enforcement must do it.

---

## Appendix: open decisions and gates for your features

| ID | Topic | Status | Affects |
| --- | --- | --- | --- |
| S3 | Spotify host control and member listening | Feasibility gate | MUSIC-01 to MUSIC-06 |
| DR-06 | Product acceptance of the MUSIC-06 fallback | Decision required (after S3) | MUSIC-03, MUSIC-05, MUSIC-06 |
| C-01 | Voice provider (PRD open vs Stack LiveKit) | Decision required | VOICE-01 to VOICE-04, MUSIC-04 |
| ADR-05 | Exception-set permission model | Proposed | VOICE-03, VOICE-04 |
| U-11 | When an AI session ends (removes its exception) | Proposed | VOICE-04 |
| U-29 | Request-to-speak channel, per-member grants | Decision required | VOICE-03 |
| — | Audio focus between Spotify and AI speech; music or voice during SOS | Not specified (TBD) | MUSIC, VOICE, AI-08, SOS |
| — | Host keeps publish during Mute All | Proposed | VOICE-03 |
| — | Shared playlist non-collaborative | Proposed (verify in S3) | MUSIC-02 |
