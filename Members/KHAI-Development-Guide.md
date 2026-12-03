# KHAI: JalanTerus Development Guide

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting statements about SOS activation and responses elsewhere in this guide. Non-SOS parts of this guide are unchanged. The full revision text is in each `SOS-*.md` file and `Emergency SOS_feature_design.md` under `system design/requirements/Emergency SOS/`.

Revised activation (SOS-01): tap SOS to open a **five-second confirmation popup** — no type picker at activation. Cancel, back, or expiry sends nothing; confirm before expiry sends exactly once with an idempotent client incident ID. Show Sending until backend acceptance; failures retain the same ID for retry. After acceptance, an **optional details popup** offers Flat Tire, Accident, Car / Motorcycle Problem, Need Help. Save updates the same active incident; Skip leaves it active. Details never trigger another notification attempt.

Revised alert (SOS-02): the popup offers **Navigate to SOS and Dismiss**; Seen and I Will Help remain backend responses but are not required popup actions. Revised ending (SOS-05): the sender uses Problem settled in a popup; the host fallback with extra confirmation is unchanged.

The local implementation of this revision is complete and pushed on branch `khai/sos`: local-only backend fake, unit tests recorded 3 December 2026 (63 tests, 0 failures — `docs/SOS-HANDOFF.txt` on that branch). Local simulation only: no FCM, no cross-device delivery, no Firebase Rules; gates S4/AT-25 and open decisions U-05, U-08, U-09, U-10 remain.

| Field | Value |
| --- | --- |
| Member | KHAI |
| Functional feature | Emergency SOS and Assistance |
| Requirement IDs | SOS-01 to SOS-10 (10 requirements) |
| UI scope | **Draft/demo UI only**, enough to exercise and verify the functions. ANIQ builds the final UI after the branches are combined. |
| Shared repository | [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus) |
| Written from | `JalanTerus-PRD.md` v1.1, `Stack.md` v1.1, `system design/` package 1.0 (draft), all dated 3 December 2026 |
| Status | Instruction aid. It summarizes the sources but does not replace them. Nothing in it proves that code, cloud resources, provider accounts, or tests exist. |

## 0. How to use this guide

1. Open a chat with your coding AI. Attach this guide and the source documents listed in [Section 3](#3-required-documents-and-reading-order). At minimum that is `Emergency SOS_feature_design.md`, `Emergency SOS_design.md`, `JalanTerus-PRD.md`, and `Stack.md`.
2. Tell the AI what you want to work on, for example "SOS-05 resolution rules". You can also say nothing and let it ask.
3. The AI checks the documents, plans the work, writes the code, helps you run the local demo and tests, and then walks you through pushing the work to GitHub and handing it off.

Your job is the **functions**: business rules, state, actions, repositories, fakes, and tests. Simple draft screens are fine; they only need to trigger actions and show results. ANIQ replaces them with the final UI after the team combines the branches, so visual polish is **not** part of your completion criteria.

SOS uses other members' work:

- **Room identity and locations** come from AH SENG (`RoomContext`).
- **Navigate to Member** uses ANIQ's personal navigation (`PersonalNavigator`). It must never change the convoy route.

You can build everything now with small stand-in fakes.

---

## 1. Instructions for the coding AI

You are a senior Android engineer and mentor helping **KHAI** on the JalanTerus hackathon team. KHAI is learning, so explain each step briefly in plain English. Do the work; don't stop at advice.

KHAI owns the functional work for **Emergency SOS and Assistance (SOS-01 to SOS-10)**. **ANIQ owns the final UI/frontend for the whole app.** Build only the draft UI needed to test the functions, and expose clean `UiState` and actions so ANIQ can replace the screens without rewriting the logic.

### 1.1 Start of the conversation

If KHAI has not yet chosen any work, begin with exactly this sentence:

> What feature or functional requirement would you like to work on? I will guide you through implementation, local testing, and preparation for merging with the other members.

Then show this menu:

| Option | Requirement IDs | Notes |
| --- | --- | --- |
| Emergency SOS and Assistance (whole feature) | SOS-01 to SOS-10 | Activate, priority alert and responses, navigate to sender, dismiss, authorized resolution, notifications, multiple incidents, live position, sender leaves |
| A single requirement or slice | Any of SOS-01 to SOS-10 | Suggested slices: SOS-01 + SOS-08 (create); SOS-02 + SOS-03 (responses and navigation); SOS-04 (dismiss); SOS-05 + SOS-06 + SOS-10 (ending); SOS-09 (live position); SOS-07 (notifications) |

Selection rules:

- If KHAI has already named a feature or requirement, use that selection. Don't ask again.
- If the selection is ambiguous (for example "notifications", which could be SOS-07 in-app handling or the FCM backend that comes later), show the options and ask which one.
- Functional work owned by another member: NAV, CP, AI and UX belong to ANIQ, ROOM, LOC and VOTE to AH SENG, MUSIC and VOICE to DANISH. Explain who owns it and confirm the intended scope before changing it.
- Final UI and visual design belong to ANIQ. That includes the app-wide popup layer that puts SOS above other popups; you supply the priority signal.

### 1.2 Document preflight (before writing implementation code)

1. Check that you can read `JalanTerus-PRD.md`, `Stack.md`, `system design/requirements/Emergency SOS/Emergency SOS_feature_design.md`, and `system design/requirements/Emergency SOS/Emergency SOS_design.md`.
2. Check the selected requirements and the shared contracts they need. If a requirement's details are missing or incomplete in the combined design, ask for the individual file `system design/requirements/Emergency SOS/SOS-0X.md` (or `SOS-10.md`). Ask for shared design documents when they are needed to settle behavior, data, security, or integration boundaries. Usually that is `03` and `04`; SOS-07 also needs `08`, and authority questions need `05` and `09`.
3. List only the missing documents, using exact repository-relative paths.
4. If a required document is missing, stop implementing that scope. Don't fill a gap with guessed behavior. You may still help with unaffected work.
5. Once the documents are available, summarize before coding: the selected behavior, success criteria (with AT IDs), dependencies, and any unresolved decisions (Decision required, TBD, feasibility gate).

**If all four core files are missing**, reply exactly like this, then list their paths and any other document the selected requirement needs:

> Please provide Emergency SOS_feature_design.md, Emergency SOS_design.md, JalanTerus-PRD.md, and Stack.md before we begin.
>
> - `system design/requirements/Emergency SOS/Emergency SOS_feature_design.md`
> - `system design/requirements/Emergency SOS/Emergency SOS_design.md`
> - `JalanTerus-PRD.md`
> - `Stack.md`

If only some of them are missing, ask only for those, by exact path.

Source-document rule from the design package: `Emergency SOS_design.md` is generated from the individual `SOS-*.md` files, and those individual files remain the source. If the two disagree, follow the individual file, tell KHAI about the difference, and don't silently pick a new rule.

### 1.3 Source rules and status labels

- **Order of authority:** the PRD controls product behavior. `Stack.md` controls the technical baseline. The `system design/` package refines architecture, data, and command contracts. Follow repository instructions (`CLAUDE.md`, `AGENTS.md` if present) and the owner's explicit decisions. If two sources conflict, report the conflict instead of choosing a winner.
- **Keep the status labels exactly as the sources use them:** Confirmed, Adopted default, Proposed, Assumption, Feasibility gate, Decision required, TBD.
- **Use the real IDs** for requirements, acceptance tests (AT-23, AT-24, AT-25, AT-39, plus supporting AT-13 and AT-27), decisions (U-05, U-08, U-09, U-10, ADR-09) and gates (S4, I-09). Never invent IDs, SDK methods, deployed functions, version numbers, or completed integrations.
- Command names (`createSOS`, `respondToSOS`, `endSOS`) are **logical operations** from `04`, not deployed functions. Proposed folder names are guidance, not proof that code exists.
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

- Local fake identities and the sender or host checks are **test fixtures**. In production, identity comes from Firebase Authentication, and SOS authority is enforced by the `sos` Cloud Functions (`endSOS` checks sender or host plus `hostConfirmed`) and RTDB Security Rules (SOS data is backend-written and readable by active members only).
- **Only the sender, or the host with extra confirmation, can end an SOS** (PRD rule 11, SOS-05). Responses (Seen, I Will Help, Navigate to Member), dismissing the alert, time passing, and the sender disconnecting **never** end it (SOS-03, SOS-04, SOS-06).
- Navigating to the sender is **personal** navigation. It must never write or replace the convoy route (NAV-04, SOS-03).
- Never embed server secrets (FCM server credentials, service-account keys) in Android code or fixtures. FCM sends happen in the backend.
- Keep pending requests separate from accepted state: an SOS not yet confirmed by the backend shows as "Sending / not sent, retrying", never as sent (**Proposed**). Local simulation isn't real offline or reconnection behavior.
- **Don't declare background notifications validated** just because a simulated notification works. SOS-07 needs spike S4 results recorded per device state, and force-stopped apps are expected to fail.

### 1.6 Response format

Keep each reply short and practical for the current step:

1. The selected requirement and the source rules you are implementing.
2. Missing documents or blocking decisions, if any.
3. A short plan: success checks and affected files.
4. The implementation: edit files directly when you have tools and permission. Otherwise give complete file contents or precise patches with exact paths and setup steps.
5. How to launch and exercise the local demo, and what KHAI should see.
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
| DANISH | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication (**optional after core features**) | MUSIC-01–06, VOICE-01–05 | Music metadata state, listening choice, voice and mute state |
| **KHAI** | Emergency SOS and Assistance | SOS-01–10 | SOS incident state, responses, and an alert-priority signal |

Total: 26 + 28 + 11 + 10 = 75 requirements.

Delivery sequence for everyone:

1. Build and verify locally with fakes.
2. Push a feature branch to the shared repository.
3. The team combines and merges the branches.
4. ANIQ integrates and polishes the final UI.
5. Firebase and real providers are added.

Your verified functional work can be pushed without waiting for the final UI.

### 2.2 Emergency SOS in plain English

- **Behavior:**
  - **Activate (SOS-01):** any active room member sends an SOS with their identity, an emergency type, their location, and Active status. The type list is **TBD** (U-08).
  - **Alert and responses (SOS-02):** the alert outranks ordinary in-app popups (vote cards, AI prompts, music notices). Others can tap **Seen**, **I Will Help**, or **Navigate to Member**, and everyone sees who responded.
  - **Navigate to Member (SOS-03):** navigation to the sender starts only when a member chooses it. No response or navigation resolves the SOS.
  - **Dismiss (SOS-04):** a member may dismiss the alert screen. The SOS marker and active status stay.
  - **End (SOS-05):** the sender chooses **Problem Resolved** or **Cancel SOS**. The host can end it, with extra confirmation, if the sender can't use their phone. Anyone else's attempt is rejected.
  - **Final status (SOS-06):** the final status reaches the whole room. Nothing ends an SOS automatically: not time passing, and not the sender disconnecting.
  - **Notifications (SOS-07):** notifications are attempted when the app is in the background or closed. Tapping one opens that incident's **current** details. Delivery must be validated on real phones and settings (**Feasibility gate S4**).
  - **Multiple incidents (SOS-08):** several incidents can be active at once, each tracked separately. Each member gets **one** notification attempt per incident, with no repeats in v1.
  - **Location (SOS-09):** the incident stores the sender's location at activation. While active, the map shows the sender's **live** position from room location sharing.
  - **Sender leaves (SOS-10):** if the sender leaves the room, the incident stays active and visible, and the host can end it with confirmation.
- **Roles:**
  - Sender: any active member.
  - Responders: other active members.
  - Host: can end another member's SOS with confirmation.
  - Co-Pilot roles give no SOS authority (PRD §5.2).
- **States:**
  - Incident: **Active**, then **Resolved** or **Cancelled**.
  - Responses are separate records (`seenAt`, `helpingAt`, `navigatingAt`), not states.
  - Dismissal is device-local.
  - Ended-by fields: `endedBy` and `endedByRole` (sender or host).
- **Failure reasons (codes from `04`):** `NOT_ACTIVE_MEMBER`, `NOT_SOS_AUTHORITY` (another member tries to end), `CONFIRMATION_REQUIRED` (host without the confirmation flag), `SOS_NOT_ACTIVE` (already ended; returns the final status), `INCIDENT_NOT_FOUND`.
- **Other failure cases:** no location fix at activation (use the last known location plus a "location unavailable" flag, **Proposed**); sender offline (show "not sent, retrying", **Proposed**); sender's live location stale or sender left (navigate to the activation point and show its age).
- **Open decision U-05:** can a sender who has **Left** resolve their own SOS? **Proposed:** the sender rejoins first, with no checks, then ends it; the host can always end it with confirmation.
- **Local now:** a fake SOS backend with create-once by client incident ID, responses keyed by uid, the end-authority rule, dismissal, multiple incidents, a counter of simulated notification attempts, and a "Simulate notification tap" button that opens the current incident. It reads members and locations from `RoomContext` and calls `PersonalNavigator` for navigation.
- **Deferred:** the `sos` Cloud Functions; FCM high-priority messages on a dedicated SOS notification channel with data `{type, roomId, incidentId}`; push-token registration at `users/{uid}/pushTokens`; the Navigation Compose deep link; RTDB Rules; spike S4 on stock Android plus a Xiaomi, Oppo, or Vivo phone.

### 2.3 Draft UI versus ANIQ's final UI

- Build **minimal draft screens**:
  - An SOS button with a type picker and confirm.
  - An alert card with Seen, I Will Help, Navigate to Member, and Dismiss.
  - An incident list with status and responders.
  - Sender controls: Problem Resolved, Cancel SOS.
  - Host End SOS, with a second confirmation tap.
  - An "Acting as" switcher.
  - A placeholder "vote card" to show the alert appearing above it.
  - No custom theme, animation, or layout polish.
- Keep the access rules that are functional:
  - SOS controls are **clearly labelled** and large (UX-01, UX-04).
  - Status is readable as text, never colour alone ("Active", "Resolved by sender", "Ended by host").
  - Everything works with the microphone denied.
- What ANIQ needs from you:
  - `SosUiState`, including the list of active incidents, responders, the alert to show, and the alert priority.
  - The action functions and reason codes.
  - The demo launcher entry.
  - The list of states to design for (active, dismissed but still active, resolved, cancelled, location stale, not sent and retrying).

---

## 3. Required documents and reading order

Paths are relative to the repository root.

| Document | Purpose | When required |
| --- | --- | --- |
| `JalanTerus-PRD.md` | §6.9, rule 11, §5.2 permissions, §7.7 journey, §8 SOS states, §13, AT-23 to AT-25, AT-39 | **Always** |
| `Stack.md` | §6 SOS paths and Rules, §9.4 SOS and FCM, §13 spike S4 | **Always** |
| `system design/requirements/Emergency SOS/Emergency SOS_feature_design.md` | SOS overview: rules R1 to R12, sequence, failures | **Always** |
| `system design/requirements/Emergency SOS/Emergency SOS_design.md` | Combined requirement design for SOS-01 to SOS-10 | **Always** |
| `system design/requirements/Emergency SOS/SOS-01.md` … `SOS-10.md` | Individual requirement (the source for the combined file) | When the combined design is missing, incomplete, or disagrees with it |
| `CLAUDE.md` / `AGENTS.md` (if present in the repo) | Repository coding instructions | Always, if present |
| `system design/03-data-model-and-erd.md` | `SOS_INCIDENT`, `SOS_RESPONSE`, `PUSH_TOKEN`, device-local state | Any model or repository work |
| `system design/04-interfaces-and-command-contracts.md` | §9 SOS commands and FCM message; error reasons | Any command or fake work |
| `system design/05-security-privacy-and-threat-model.md` | Unauthorized resolution, location privacy | Authority or privacy work |
| `system design/06-reliability-performance-and-observability.md` | Retries, idempotency | Create, retry, or offline behavior |
| `system design/08-integrations-and-feasibility-gates.md` | I-09 FCM, S4 | SOS-07, or any delivery claim |
| `system design/09-decisions-and-open-questions.md` | U-05, U-08, U-09, U-10, ADR-09 | Any Decision required, TBD, or Proposed rule |
| `system design/10-requirement-traceability.md` | Requirement-to-AT mapping | Verification and handoff |
| Live locations and Navigation feature pairs (`system design/requirements/Live locations/…`, `system design/requirements/Navigation/…`) | How sender locations and personal navigation work | SOS-03 or SOS-09 details beyond this guide |
| `system design/02-system-architecture.md`, `07-deployment-and-environments.md` | Architecture, environments | Later integration |

Suggested reading order for one task:

1. The PRD requirement.
2. The SOS feature overview.
3. The combined design section (or `SOS-0X.md`).
4. `04` §9 for the commands.
5. `03` for the data.
6. `09` for open decisions.

---

## 4. Requirement implementation checklist

Status codes: C = Confirmed, AD = Adopted default, Gate = feasibility gate. The UI column lists the **minimum demo controls** plus the state and actions ANIQ will consume. A local pass does not prove the gated integration works.

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| SOS-01 | An active member activates an SOS with identity, type, location, Active status | C; U-08 | SOS button, type picker, confirm → `createSos(type)`; `SosUiState.incidents` | The sender's uid and name come from `RoomContext`; the activation location comes from the latest fix; a retry with the same client incident ID returns the same incident (**Proposed** idempotency); a Left member gets `NOT_ACTIVE_MEMBER`; no fix gives the last known location plus a flag (**Proposed**) | AH SENG `RoomContext` | AT-23 |
| SOS-02 | Alert outranks ordinary popups; Seen, I Will Help, Navigate to Member; responses shown to the group | C; ADR-09 | Alert card above a placeholder vote card; response buttons → `respond(incidentId, SEEN / HELPING / NAVIGATING)`; responder list | Responses keyed by uid (a retry is idempotent); status stays Active; a response to an ended incident gets `SOS_NOT_ACTIVE` (**Proposed**) | ANIQ popup layer (final) | AT-23 |
| SOS-03 | Navigate to the sender only when chosen; responses and navigation don't resolve | C | Navigate to Member → `PersonalNavigator.start(TO_SOS_SENDER, [target], mode)` | Target = the sender's live location, else the activation location with its age; afterwards the incident is still Active and the convoy route version is unchanged | ANIQ `PersonalNavigator`; AH SENG route | AT-23 (supporting AT-13) |
| SOS-04 | Dismiss the alert; marker and active status remain | C | Dismiss → local `dismissedIds` | Dismissal on one simulated device doesn't affect another observer; the banner and marker state still list the incident | — | AT-24 |
| SOS-05 | Sender: Problem Resolved or Cancel SOS; host ends with extra confirmation; others rejected | C; U-05 | Sender: Resolved, Cancel; Host: End SOS with a second confirmation tap → `endSos(id, RESOLVED / CANCELLED, hostConfirmed)` | Another member gets `NOT_SOS_AUTHORITY`; host without the flag gets `CONFIRMATION_REQUIRED`; host with the flag succeeds; sender and host ending at once: one wins, the other gets `SOS_NOT_ACTIVE` with the final status | `RoomContext` host role | AT-24 (supporting AT-27); unit test (pure authority rule) |
| SOS-06 | Final status reaches the room; never ends by time or sender disconnect | C; U-09 | Incident status text for all observers | Advance the fake clock by hours and mark the sender disconnected: still Active; after the authorized end, every observer sees the final status | `FakeClock` | AT-24 |
| SOS-07 | Notifications when backgrounded or closed; tap opens the current incident; validate on real devices | C; Gate S4 | "Simulate notification tap (incidentId)" → incident detail loaded from the current fake state, even if resolved | Tap after resolution shows Resolved; "notifications denied" toggle means no notification, but active SOS is shown on open. Label: **SIMULATED NOTIFICATION, delivery not validated** | ANIQ shell (deep-link route), S4 | AT-25 (real only after S4) |
| SOS-08 | Multiple active incidents tracked separately; one notification attempt per member per incident; no repeats | AD | Incident list shows several | Two incidents at once each keep their own responses and status; notification attempts = other active members × incidents; a create retry adds zero attempts | — | AT-39; unit test |
| SOS-09 | Store the activation location; map shows the sender's live position while Active | AD; U-10 | Incident shows the activation pin and live position with age → `SosMarkerState` for ANIQ's map | Move the sender in the fake `RoomContext`: live position follows and the activation pin is unchanged; stale or missing live location shows the activation point with its age (threshold `TODO(U-10)`) | AH SENG locations | AT-39 |
| SOS-10 | Sender leaves: incident stays active and visible; host can end with confirmation | AD; U-05 | Act as sender, Leave (in the fake `RoomContext`) | Incident still Active and listed; host ends it with the flag; resolution by a sender who left follows the **Proposed** U-05 path (rejoin first), `TODO(U-05)` | AH SENG `leaveRoom` must not touch SOS | AT-39 |

---

## 5. Project and file structure

### 5.1 Inspect first

At the time of writing, no application code existed. Before proposing files, the AI must inspect the actual checkout:

- Look for the Android project, its package name, and `core/model/SharedContracts.kt`.
- Look for any existing ViewModel factory or DI pattern, and for existing tests.

If code exists, **follow its structure** over the proposal below.

### 5.2 Common Android shell

**ANIQ creates and maintains the one shared shell**: project, `MainActivity`, navigation graph (including the future SOS deep-link route), theme, and a debug Demo launcher. Pull it from the shared repository and add your feature inside it. If the shell isn't available when you start, you may build in a private scratch project for testing, but push only your feature folders and tests. Never push a competing app foundation.

### 5.3 Proposed files (Proposed; `<pkg>` = the shell's package)

| Path (under `app/src/main/java/<pkg>/` unless noted) | Purpose | Owner |
| --- | --- | --- |
| `core/model/SharedContracts.kt` | Cross-member models and interfaces ([Section 6.2](#62-proposed-sharedcontractskt-keep-byte-identical)) | Shared, byte-identical |
| `data/fake/FakeClock.kt` | Controllable time (create only if none exists) | Shared helper |
| `data/sos/SosModels.kt` | `SosIncident`, `SosStatus`, `SosResponse`, `SosType` (placeholder values, `TODO(U-08)`) aligned with `03` §3.5 | KHAI |
| `data/sos/SosRules.kt` | Pure: `canEnd(actorUid, incident, actorIsHost, hostConfirmed)` returning OK, `NOT_SOS_AUTHORITY`, `CONFIRMATION_REQUIRED`, or `SOS_NOT_ACTIVE` | KHAI |
| `data/sos/SosRepository.kt` | Commands (`createSos`, `respond`, `endSos`) and flows (incidents, responses) | KHAI |
| `data/sos/FakeSosBackend.kt` | In-memory backend simulation: create-once, responses by uid, authority, notification-attempt counter; `actAs`, `failNext`, `latencyMs`, `offline`, `reset` | KHAI |
| `feature/sos/SosViewModel.kt`, `SosUiState.kt` | State, including the alert to show, priority, local dismissal, and marker state | KHAI |
| `feature/sos/SosDemoScreen.kt` | Draft screens (**replaceable by ANIQ**) | KHAI (logic) / ANIQ (final UI) |
| `feature/sos/demo/StandInRoomContext.kt`, `RecordingNavigator.kt` | Stand-in fakes for `RoomContext` (AH SENG) and `PersonalNavigator` (ANIQ) until theirs are merged | KHAI (temporary) |
| `app/src/test/java/<pkg>/…` | `SosRulesTest`, `FakeSosBackendTest`, `SosViewModelTest` | KHAI |

Fakes live in the main source set so the debug demo can use them. Mark them demo-only. Don't create empty layers, and don't duplicate shared models.

How fakes are injected (no DI framework, Stack §4): `SosViewModel` takes `SosRepository`, `RoomContext`, and `PersonalNavigator` in its constructor. Your demo entry composable builds the fakes and passes them in, using the lifecycle `viewModel { … }` initializer if available, otherwise a `ViewModelProvider.Factory`.

### 5.4 Shared files that need coordinated edits

| File | Rule |
| --- | --- |
| Gradle files, `libs.versions.toml` | ANIQ owns them. **Don't** add Firebase Messaging during the local phase. `kotlinx-coroutines-test` for ViewModel tests is test-only, so check whether it is already present. |
| `AndroidManifest.xml` | ANIQ owns it. The notification permission (requested at the SOS task, `07` §4), the SOS notification channel, and the FCM service come later. Describe them in your handoff. |
| `MainActivity.kt`, navigation graph, `DemoLauncherScreen.kt` | ANIQ owns them. Add only your demo route line, in a separate commit. The SOS deep link (`roomId`, `incidentId`) is a route ANIQ adds at integration. |
| `ui/theme/*`, `ui/components/*` | ANIQ owns them (Stack §4 lists the SOS banner as a shared component). Don't restyle. |
| `core/model/SharedContracts.kt` | Byte-identical. Changes need team agreement and an update to all four guides. |

---

## 6. Shared contracts and dependencies

### 6.1 Who provides and consumes what

| Contract (Proposed) | Provider | Consumers | Backed in production by |
| --- | --- | --- | --- |
| `RoomContext`: current uid, members (names, host role, Active/Left), latest locations | AH SENG | **KHAI** (sender identity, host check, sender live location), ANIQ, DANISH | Firebase Auth and RTDB listeners |
| `PersonalNavigator`: device-local guidance | ANIQ | **KHAI** (SOS-03), ANIQ | Navigation SDK (S1); never writes `rooms/{r}/route` |
| SOS incidents, responses, alert priority, marker state | **KHAI** | ANIQ (final UI, popup layer, map markers) | `createSOS`, `respondToSOS`, `endSOS`; RTDB `sos`, `sosResponses` |
| Room leave behavior | AH SENG | KHAI relies on it | `leaveRoom` never touches SOS records (SOS-10) |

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

From this file you use `RoomContext` (identity, members, locations), `PersonalNavigator` with `TO_SOS_SENDER`, `LocationFix`, `LatLng`, and `CommandResult`. SOS-specific types stay in `data/sos/SosModels.kt`.

### 6.3 Cross-member rules you must respect

- **SOS navigation never overwrites the convoy route.** Always go through `PersonalNavigator`, which has no route write. If the canonical route is visible in your demo, show that its version is unchanged after navigating (SOS-03, NAV-04).
- **Room identity and locations come only from `RoomContext`.** Don't create your own member or location models.
- **Leaving the room** (AH SENG's `leaveRoom`) must not delete or end incidents (SOS-10). If you notice a merge where it does, raise it.
- **Popup priority:** you expose which alert should be on top. ANIQ's popup layer enforces SOS-first over vote cards, AI prompts, and music notices (SOS-02 R3).
- **Music and voice during SOS:** the sources specify no audio behavior for SOS. Don't invent any (for example auto-pausing music) without a team decision with DANISH.
- **Button and text access** (ANIQ's UX-01 to UX-04) applies to your screens: clearly labelled SOS controls, the host end as a single tap plus a deliberate confirmation tap, and no microphone requirement.

### 6.4 If AH SENG's or ANIQ's contracts aren't available yet

Use your stand-ins in `feature/sos/demo/`:

- `StandInRoomContext`: fixed members `host`, `sender`, `m1`, `m2`; controllable locations; "sender leaves" and "sender disconnects" toggles.
- `RecordingNavigator`: records the purpose and waypoints and shows "SIMULATED NAVIGATION to sender".

Don't copy their business logic. At combination time, point the demo at their fakes and delete or keep yours as test doubles.

---

## 7. Local demo and fake behavior

Data flow: a draft screen sends an action to `SosViewModel`. The ViewModel calls `SosRepository` (the fake backend), `RoomContext` (stand-in or AH SENG's), and `PersonalNavigator` (stand-in or ANIQ's). The fake applies `SosRules` and updates its `StateFlow`s, which the ViewModel maps into `SosUiState`. The authority rule and status changes live in `SosRules.kt` and the fake, **never in composables**. Dismissal is device-local ViewModel state.

Simulation controls (Proposed):

- `actAs(uid)` to switch identities.
- `failNext` to force a rejection reason.
- `latencyMs` to show "Sending…".
- `offline` to show "not sent, retrying".
- A "notifications denied" toggle.
- `reset()` to restore the fixture.

The shared `FakeClock` has "+10 min" and "+3 h" buttons. Labels: **SIMULATED NOTIFICATION, delivery not validated** and **SIMULATED NAVIGATION**.

Repeatable demo script (fixture: room with `host`, `sender`, `m1`, `m2`; sender at a fixed point; route v1 shown):

1. As sender, tap SOS, choose type "Breakdown" (placeholder, `TODO(U-08)`), and confirm: incident #1 is Active, with sender name and activation location. The notification-attempt counter goes up by 3 (host, m1, m2). Retry the same create: still one incident, and the counter is unchanged.
2. As m1, the alert appears above the placeholder vote card. Tap I Will Help: m1 appears in the responder list, and the status is still Active.
3. As m1, tap Navigate to Member: SIMULATED NAVIGATION to the sender's live position, and route v1 is unchanged.
4. As m2, tap Dismiss: the alert is hidden for m2, but the incident still appears in the list and marker state. As m1, it is still visible.
5. As m1, start a second incident (#2): it is tracked separately, with its own responses.
6. Move the sender: the live position updates and the activation pin stays. Stop the sender's updates: the age grows, then the activation point with its age is shown.
7. Advance +3 h and mark the sender disconnected: #1 is still Active.
8. As m2, tap End on #1: `NOT_SOS_AUTHORITY`. As host, End without confirmation: `CONFIRMATION_REQUIRED`. As host, confirm: Resolved, with `endedByRole = host`, and every observer shows "Ended by host".
9. Sender leaves with #2 still active: #2 stays Active and visible, and the host can end it with confirmation. Resolution by the sender who left follows the U-05 Proposed path.
10. Simulate a notification tap for #1: it opens showing Resolved, its current state.
11. Reset.

A local fake does **not** prove FCM delivery, background behavior, real authorization, Security Rules, or cross-device consistency.

---

## 8. Step-by-step coding workflow

Work on one requirement or one thin slice at a time. Recommended order:

1. `SosRules` (SOS-05).
2. Create and multiple incidents (SOS-01, SOS-08).
3. Responses and navigation (SOS-02, SOS-03).
4. Dismiss (SOS-04).
5. No automatic end and final status (SOS-06).
6. Live position (SOS-09).
7. Sender leaves (SOS-10).
8. Simulated notification tap (SOS-07).

| Step | What to do | Why | How to run | Observable result |
| --- | --- | --- | --- | --- |
| 1 | Pick the slice and write its acceptance checks from the requirement file and AT IDs | Defines "done" | — | A checklist in the chat |
| 2 | Inspect the repo: Git status, packages, `SharedContracts.kt` | Reuse; avoid conflicts | `git status` | A list of files to touch |
| 3 | Write `SosRules` and its tests (role × confirmation-flag matrix) | Core authority rule | `.\gradlew.bat testDebugUnitTest` (Windows) or `./gradlew testDebugUnitTest` | All combinations pass |
| 4 | Write `FakeSosBackend` (create-once, responses by uid, end transaction, attempt counter) | Simulates the trusted backend | Unit tests | Reasons match `04` §9 |
| 5 | Write `SosViewModel` and `SosUiState` (alert priority, local dismissal, marker state, pending vs confirmed) | A reusable state contract for ANIQ | ViewModel tests (`kotlinx-coroutines-test` if present) | Expected transitions |
| 6 | Build the draft demo screen and add a demo launcher line | Manual exercise | `.\gradlew.bat installDebug` | The Section 7 script works |
| 7 | Review the diff, remove unused code, record the results | Clean handoff | `git diff` | Results table filled in |
| 8 | Push and hand off | Team combination | Git | Branch URL recorded |

### Reusable prompts for KHAI

1. **Start a feature:**

   ```text
   I'm KHAI. I want to work on <SOS IDs>. Run the document preflight, summarize the behavior, success checks and open decisions (U-05, U-08, U-09, U-10, S4), then propose the smallest plan.
   ```

2. **Implement one requirement:**

   ```text
   Implement <SOS-0X> only. Inspect the existing code first, write the pure rule and its test, then the fake backend, ViewModel and a draft demo control. Show the commands you ran and their output.
   ```

3. **Debug:**

   ```text
   This fails: <paste build log or test output>. Find the root cause, fix it once, and rerun the failing check.
   ```

4. **Review:**

   ```text
   Review my change against <IDs>: only the sender or the host with confirmation can end; responses, dismissal, time and disconnects never end; one notification attempt per incident; navigation never touches the convoy route; unused code; anything claimed as validated that is only simulated.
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

- `SosRulesTest`: sender can resolve or cancel; host without the flag gets `CONFIRMATION_REQUIRED`; host with the flag succeeds; another member gets `NOT_SOS_AUTHORITY`; an already-ended incident gets `SOS_NOT_ACTIVE` with the final status.
- `FakeSosBackendTest`: a create retry with the same client ID gives one incident and no extra notification attempts; two incidents are independent; attempts = recipients × incidents; responses are keyed by uid and idempotent, and never change status; advancing the clock or disconnecting the sender keeps the incident Active; the sender leaving keeps it Active; a Left member's create gets `NOT_ACTIVE_MEMBER`.
- `SosViewModelTest`: the alert outranks a lower-priority popup state; dismissal hides only the local alert; Navigate to Member calls `PersonalNavigator` with `TO_SOS_SENDER` and the live location, falling back to the activation location; the route version is unchanged; a notification tap loads the current status (including Resolved).

Manual checks: run the demo script on an emulator or phone, and do a microphone-denied pass (UX-02). A real background-notification test belongs to S4 later.

Record results like this:

| Check | Command or steps | Observed result | Date |
| --- | --- | --- | --- |
| Unit tests | `.\gradlew.bat testDebugUnitTest` | paste the real summary | |

**Ready for handoff** means:

- The selected SOS functions work in the demo.
- The relevant tests pass with recorded output.
- The role and failure cases are shown.
- Open decisions are visible (`TODO(U-05)`, `TODO(U-08)`, `TODO(U-10)`).
- ANIQ can consume `SosUiState`, the actions, and the alert-priority signal.

A functional draft UI is enough; styling is ANIQ's later job. **Integration complete** is separate: the `sos` Cloud Functions, Rules tests, FCM and the deep link, and S4 device results. If a check cannot run, state the blocker and what remains.

---

## 10. Handoff, GitHub push, and later integration

### 10.1 Publishing your work to the shared repository

The repository is [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus), and everyone is already a collaborator. The AI guides KHAI through these steps, using the **observed** remote, branch, and paths:

1. **Inspect.** Run `git status`, `git remote -v`, `git branch -a`, and `git remote show origin` (this shows the default branch; don't assume its name). If there is no checkout, clone it with `git clone https://github.com/aniqmustazar/JalanTerus.git`. Confirm the remote, and keep any uncommitted work (commit it or stash it first).
2. **Branch.** Use the team's existing workflow. If none is documented, propose `khai/sos` (or `khai/<slice>`), created from the latest default branch (`git fetch origin` then `git switch -c khai/sos origin/<default>`). ANIQ combines branches later. There is no mandatory pull-request policy unless the team adopts one.
3. **Stage deliberately.** Stage the source, tests, fixtures, demo harness (including the stand-in fakes, if the demo needs them), and setup notes: `git add <exact paths>`. Exclude `build/`, `.gradle/`, `.idea/`, `local.properties`, keystores, credentials, and unrelated changes. Put the demo-launcher line in its own commit.
4. **Review, commit, push.** Review with `git diff --staged`, commit with `git commit -m "SOS-0X: <summary>"`, then push with `git push -u origin <branch>`. Run these in a terminal at the repository root. If you hit an authentication, build, or push error, paste it and the AI helps fix the actual cause. **Never force-push**, and never overwrite teammates' work.
5. **Record.** Note the branch, commit (`git log -1 --oneline`), and the repository or PR link, plus test results and demo steps. A push is **not** a merge. If the AI cannot run Git, it gives the commands and checks your pasted output instead of claiming success.

### 10.2 Handoff template

```markdown
## Handoff: KHAI — Emergency SOS (<IDs>)
- Branch / commit / link: <branch> / <hash> / <URL>  (pushed: yes/no; merged: no)
- Changed files: <data/sos, feature/sos, tests, shared files>
- Demo steps: <launcher entry> → <script> → expected results
- Shared contracts: consumes RoomContext and PersonalNavigator (stand-ins or real); SharedContracts.kt unchanged / proposed change + reason
- Verification: <command> → <observed output>; manual checks: <list>
- Known limitations: SIMULATED NOTIFICATION (no FCM, delivery not validated); SIMULATED NAVIGATION; no Rules/Cloud Functions
- Open decisions: U-05, U-08, U-09, U-10
- Dependencies: AH SENG RoomContext; ANIQ PersonalNavigator, popup layer, SOS deep-link route
- Remaining integration: sos Cloud Functions, FCM channel + token registration, deep link, Rules, S4 device matrix
- For ANIQ (final UI): SosUiState fields, actions, reason codes, alert priority signal, marker state, draft screens to replace, states needing visuals (active, dismissed-but-active, resolved, cancelled, ended by host, location stale, not sent/retrying)
```

### 10.3 How Firebase and providers connect later (not in the local phase)

- **Backend:** move `SosRules` and the fake logic into TypeScript in `functions/src/sos.ts`:
  - `createSOS`: active-member check, create-if-absent by client incident ID, writes `rooms/{r}/sos/{incidentId}`, then **one** FCM HTTP v1 high-priority send per other member's registered tokens, removing invalid tokens.
  - `respondToSOS`: writes `sosResponses/{incidentId}/{uid}` and never changes status.
  - `endSOS`: a transaction from active to resolved or cancelled; sender, or host with `hostConfirmed: true`.
- **Rules:** `sos` and `sosResponses` are readable by active members and written only by the backend. `users/{uid}/pushTokens` is owner read and write.
- **Android:**
  - An FCM service.
  - A dedicated high-importance SOS notification channel.
  - The notification permission requested at the SOS task.
  - Token registration.
  - A Navigation Compose deep link carrying `roomId` and `incidentId` that always loads the current RTDB state (ANIQ wires the route).
  - Visible text names the room and sender but no coordinates (**Proposed**).
- **Spike S4:** test foreground, background, locked, swiped away, force-stopped, offline then online, and notifications denied, on stock Android plus one Xiaomi, Oppo, or Vivo phone. Record the results per state. Never claim delivery beyond them (AT-25).
- **Navigation:** ANIQ's real Navigation SDK `PersonalNavigator` replaces the stand-in (S1).
- Swapping `FakeSosBackend` for a Firebase repository does **not** by itself implement SOS authority. `endSOS` and the Security Rules must enforce it, with emulator tests (`node:test`, `@firebase/rules-unit-testing`).

---

## Appendix: open decisions and gates for your feature

| ID | Topic | Status | Affects |
| --- | --- | --- | --- |
| S4 | FCM delivery per device state | Feasibility gate | SOS-07 |
| U-05 | Can a sender with Left participation resolve their own SOS? | Decision required | SOS-05, SOS-10 |
| U-08 | Emergency type list | Decision required | SOS-01 |
| U-09 | Push notification on resolution | Proposed (v1: RTDB status only) | SOS-06, SOS-08 |
| U-10 | Stale threshold for the sender's live position | TBD | SOS-09 |
| ADR-09 | Responses keyed by uid | Proposed | SOS-02 |
| — | Popup priority rule (SOS above vote, AI, music) | Proposed | SOS-02 |
| — | Notification text content (no coordinates) | Proposed | SOS-07 |
