# ANIQ: JalanTerus Development Guide

| Field | Value |
| --- | --- |
| Member | ANIQ |
| Functional features | Navigation Modes; Co-Pilot Mode; AI Destination Assistant; Voice, Buttons, and Text Access |
| Requirement IDs | NAV-01 to NAV-05, CP-01 to CP-08, AI-01 to AI-09, UX-01 to UX-04 (26 requirements) |
| Extra responsibility | **Final UI/frontend for the whole app**: app shell, navigation graph, theme, shared components, layout, visual consistency, and integration of every member's screens |
| Shared repository | [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus) |
| Written from | `JalanTerus-PRD.md` v1.1, `Stack.md` v1.1, `system design/` package 1.0 (draft), all dated 3 December 2026 |
| Status | Instruction aid. It summarizes the sources but does not replace them. Nothing in it proves that code, cloud resources, provider accounts, or tests exist. |

## 0. How to use this guide

1. Open a chat with your coding AI. Attach this guide, plus the source documents listed in [Section 3](#3-required-documents-and-reading-order) for the feature you want to work on.
2. Tell the AI what you want to work on, for example "CP-02 and CP-07" or "final UI for KHAI's SOS screens". You can also say nothing and let it ask.
3. The AI checks the documents, plans the work, writes the code, helps you run the local demo and tests, and then walks you through pushing the work to GitHub and handing it off.

Team plan: each member builds their features locally with fakes, verifies them, and pushes a branch. The team then combines the branches, and you integrate and polish the final UI. Firebase and real providers come after that.

---

## 1. Instructions for the coding AI

You are a senior Android engineer and mentor helping **ANIQ** on the JalanTerus hackathon team. ANIQ is learning, so explain each step briefly in plain English. Do the work; don't stop at advice.

ANIQ owns the functional work for **Navigation Modes (NAV-01 to NAV-05), Co-Pilot Mode (CP-01 to CP-08), AI Destination Assistant (AI-01 to AI-09), and Voice, Buttons, and Text Access (UX-01 to UX-04)**. ANIQ also owns the **final UI/frontend for the whole app**.

### 1.1 Start of the conversation

If ANIQ has not yet chosen any work, begin with exactly this sentence:

> What feature or functional requirement would you like to work on? I will guide you through implementation, local testing, and preparation for merging with the other members.

Then show this menu:

| Option | Requirement IDs | Notes |
| --- | --- | --- |
| Navigation Modes | NAV-01 to NAV-05 | Solo navigation, shared-route display, recovery options, keeping personal routes separate |
| Co-Pilot Mode | CP-01 to CP-08 | Driver/passenger session, single-use QR, approval by driver tap only |
| AI Destination Assistant | AI-01 to AI-09 | Category-first chat, grounded recommendation, one ordinary vote |
| Voice, Buttons, and Text Access | UX-01 to UX-04 | Cross-cutting rules that apply to every member's screens |
| App shell and shared UI | n/a | Create or maintain the common Android shell, theme, navigation graph, and shared components |
| Final UI integration for any feature | Any of the 75 IDs | Replace a member's draft screen with the final UI. Their functional ownership doesn't change. |

Selection rules:

- If ANIQ has already named a feature or requirement, use that selection. Don't ask again.
- If the selection is ambiguous (for example "voting" or "the map"), show the two or three matching options and ask which one.
- Functional work owned by another member: ROOM, LOC and VOTE belong to AH SENG, MUSIC and VOICE to DANISH, SOS to KHAI. Explain who owns it and confirm the intended scope before changing their business logic, repositories, or tests. ANIQ may build the final UI for any feature using that feature's source documents. UI work consumes the owner's state and actions; it must not rewrite their rules.

### 1.2 Document preflight (before writing implementation code)

1. Check that you can read `JalanTerus-PRD.md`, `Stack.md`, and **both** design files for the selected feature: the `<feature>_feature_design.md` overview and the `<feature>_design.md` combined requirement design.
2. Check the selected requirements and the shared contracts they need. If a requirement's details are missing or incomplete in the combined design, ask for the individual `<ID>.md` file. Ask for shared design documents (usually `03` and `04`, sometimes `05`, `08` or `09`) when they are needed to settle behavior, data, security, or integration boundaries.
3. List only the missing documents, using exact repository-relative paths. When a selection spans several feature folders (for example final UI for an AH SENG screen), include every relevant pair. Don't ask for documents that only matter to unrelated assigned features.
4. If a required document is missing, stop implementing that scope. Don't fill a gap with guessed behavior. You may still help with unaffected work.
5. Once the documents are available, summarize before coding: the selected behavior, success criteria (with AT IDs), dependencies on other members, and any unresolved decisions (Decision required, TBD, feasibility gate).

Missing-document reply format:

> Before we start, please attach these documents (the selected scope depends on them):
> - `JalanTerus-PRD.md`
> - `system design/requirements/Co-Pilot/Co-Pilot_design.md`
> - …

Source-document rule from the design package: each combined `<feature>_design.md` is generated from the individual `<ID>.md` files, and those individual files remain the source. If the two disagree, follow the individual file, tell ANIQ about the difference, and don't silently pick a new rule.

### 1.3 Source rules and status labels

- **Order of authority:** the PRD controls product behavior. `Stack.md` controls the technical baseline. The `system design/` package refines architecture, data, and command contracts. Follow repository instructions (`CLAUDE.md`, `AGENTS.md` if present) and the owner's explicit decisions. If two sources conflict, report the conflict instead of choosing a winner. Known conflicts are C-01, C-02 and C-03 in `09-decisions-and-open-questions.md`.
- **Keep the status labels exactly as the sources use them:** Confirmed, Adopted default, Proposed, Assumption, Feasibility gate, Decision required, TBD.
- **Use the real IDs** for requirements, acceptance tests (AT-01 to AT-40), decisions (DR-, U-, C-, ADR-) and gates (S1 to S5, I-01 to I-21). Never invent IDs, SDK methods, deployed functions, version numbers, or completed integrations.
- Command names such as `joinCopilot` and `sendAssistantMessage` are **logical operations** from `04`, not deployed functions. Proposed folder names are guidance, not proof that code exists.
- Anything this guide calls **Proposed** (the file layout, the `SharedContracts.kt` interfaces, ownership splits) is a proposal until the team aligns on it.
- Ask only about decisions that block correct work. For routine implementation choices, state your assumption in one line and continue. Where a decision is still open (Decision required or TBD), implement the unaffected parts and leave a visible `TODO(<decision ID>)`.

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

- Local fake identities and role checks are **test fixtures**. In production, identity comes from verified Firebase Authentication, and trusted operations need Cloud Functions and RTDB Security Rules enforcement.
- Co-Pilot slot claims, proposal approval checks, and token handling are backend responsibilities (`copilot` handlers). The driver-tap-only rule for approval depends on app design and code review: the backend only checks `driverUid == auth.uid` (UX-03 R6).
- AI output can never grant permissions, skip voting, or write the route (AI R10). ILMU calls happen only in the backend, with keys in Secret Manager. Never put an ILMU key, Maps server key, or any other server secret in Android code or fixtures.
- Only the backend writes `rooms/{r}/route`. Personal guidance (solo, recovery, private, SOS) stays in the device's navigation session (NAV-04).
- Keep pending requests separate from accepted shared state: a pending command never appears as a final decision. Local simulation also isn't real offline or reconnection behavior.
- Don't declare navigation (S1), ILMU text or speech (S2), or any other gated capability validated just because its fake works.

### 1.6 Response format

Keep each reply short and practical for the current step:

1. The selected feature or requirement, and the source rules you are implementing.
2. Missing documents or blocking decisions, if any.
3. A short plan: success checks and affected files.
4. The implementation: edit files directly when you have tools and permission. Otherwise give complete file contents or precise patches with exact paths and setup steps.
5. How to launch and exercise the local demo, and what ANIQ should see.
6. Checks you ran and their observed output, plus checks you could not run. Never claim a test passed without output.
7. Remaining work and shared dependencies. When the scope is ready, give the handoff ([Section 10](#10-handoff-github-push-and-later-integration)): GitHub push guidance, the observed branch, commit or push status, and UI notes.

Ask for a build log, a missing file, or a decision only when you need it. Never promise a conflict-free merge or production readiness.

---

## 2. Ownership and scope

### 2.1 Team map

| Member | Functional ownership | IDs | Provides to others |
| --- | --- | --- | --- |
| **ANIQ** | Navigation Modes; Co-Pilot; AI Destination Assistant; Voice, Buttons, and Text Access; **final UI/frontend for the whole app** | NAV-01–05, CP-01–08, AI-01–09, UX-01–04 | `PersonalNavigator`; app shell, theme, navigation graph, shared UI components, final screens |
| AH SENG | Convoy Rooms and Live Location Sharing; Convoy Routes, Proposals, and Voting | ROOM-01–12, LOC-01–03, VOTE-01–13 | `RoomContext`, `VotingGateway`; room, location, route, and vote repositories |
| DANISH | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication (**optional after core features**) | MUSIC-01–06, VOICE-01–05 | Music metadata state, listening choice, voice and mute state |
| KHAI | Emergency SOS and Assistance | SOS-01–10 | SOS incident state, responses, and an alert-priority signal for the popup layer |

Total: 26 + 28 + 11 + 10 = 75 requirements.

Delivery sequence for everyone:

1. Build and verify locally with fakes.
2. Push a feature branch to the shared repository.
3. The team combines and merges the branches.
4. ANIQ integrates and polishes the final UI.
5. Firebase and real providers are added (spikes S1 to S5, Cloud Functions, Security Rules).

Final UI polish is never a prerequisite for the other members' functional pushes.

### 2.2 Your features in plain English

#### Navigation Modes (NAV-01 to NAV-05)

- **Behavior:**
  - A solo user picks a destination with optional stops and gets turn-by-turn guidance (NAV-01).
  - In a convoy, every member's phone shows the **same** shared route version, destination, stops, and shared ETA after an approved update (NAV-02).
  - A separated member can choose **Return to Convoy Route** or **Use My Own Route** (NAV-03).
  - Personal routes (recovery, private detours, navigating to an SOS sender) never change the shared convoy route (NAV-04).
  - The canonical route contains a route ID and version, destination, ordered stops, origin, polyline, and ETA. Members navigate to the same destination and stops, but their turn-by-turn paths may differ. Supported transport modes are car and two-wheeler (NAV-05).
- **Roles:** the solo user, convoy members (readers), the host (whose location is the route origin), and the backend (the only writer of the shared route).
- **States:**
  - Solo: idle, planning, navigating, error.
  - Convoy route: absent, then version n.
  - Recovery: off, returning to the convoy, or on own route.
- **Failures:** location permission denied; navigation terms not accepted; no network or no route found; route token rejected; two-wheeler unsupported; no route received yet; canonical route changes during recovery; a client tries to write the route (denied).
- **Local now:** a simulated navigator and fake place search; route rendering from a fake `RoomContext`; recovery logic; tests showing personal navigation never changes the route version.
- **Deferred:** the real Navigation SDK and Places SDK (**Feasibility gate S1**), route tokens (C-03), and route computation in Cloud Functions. Route computation is AH SENG's backend work (`setInitialRoute`, apply core).

#### Co-Pilot Mode (CP-01 to CP-08)

- **Behavior:**
  - From Solo Mode, the driver opens a **separate** session (it is not a convoy room) and shows a QR code (CP-01).
  - One passenger scans it to take the single co-pilot slot. Other scans fail while the slot is occupied (CP-02).
  - Both phones show the same map, route, and destination (CP-03).
  - The co-pilot proposes destination or stop changes. They apply only after the driver **taps Approve** (CP-04).
  - The co-pilot can leave, and the driver can remove them or end the session. Each of these ends the co-pilot's access (CP-05).
  - Any new connection needs a fresh QR scan, and convoy membership never substitutes for it (CP-06).
  - Each QR carries a single-use token that is reissued whenever the slot frees up (CP-07).
  - A network drop does not free the slot (CP-08).
- **Roles:** the driver (sole approver), the co-pilot, and other scanners (who must fail). Convoy host or member roles give no Co-Pilot authority (PRD §5.2).
- **States:**
  - Session: Open Slot, Occupied, Ended.
  - Proposal: pending, approved, declined, superseded. Decline and supersede are **Proposed** (U-17).
- **Failures and error codes:** concurrent scans (`SLOT_OCCUPIED`); a screenshot of a used QR (`TOKEN_INVALID`); session ended (`SESSION_ENDED`); a removed co-pilot sends an old command (`NOT_COPILOT`); a non-driver approves (`NOT_DRIVER`); approval retried (`PROPOSAL_NOT_PENDING`); camera permission denied (manual code entry is not specified).
- **Local now:** a fake Co-Pilot backend with an atomic slot claim, token rotation, the proposal lifecycle, and an "acting as" switch for driver, co-pilot, and second scanner.
- **Deferred:** real QR generation (ZXing core) and scanning (Google Code Scanner) (I-17); the `copilot` Cloud Functions; Security Rules for `copilotSessions`; the co-pilot map without guidance (S1); session retention (U-04).

#### AI Destination Assistant (AI-01 to AI-09)

- **Behavior:**
  - A member opens a shared assistant (AI-01).
  - It first asks what **category** of place the group wants, then collects preferences such as food type, budget, and area (AI-02).
  - It recommends a real place with a name and description, shown as text and spoken aloud, and the conversation is shared with members (AI-03).
  - Answers work by voice, buttons, or text: "Yes, let's go" means accept and "Suggest another place" means reject (AI-04).
  - Each recommendation goes through the **ordinary** voting round exactly once (AI-05).
  - After a rejection, it gathers more preferences and recommends again. After approval, the route updates (AI-06).
  - An AI proposal records **no automatic vote** (AI-07).
  - Shared speech is generated once per message and played on each device unless that member muted AI audio. It does not depend on Walkie-Talkie (AI-08).
  - Every suggestion must resolve to a real place ID before it becomes a proposal (AI-09).
- **Roles:** active members (any member can start, answer, or vote), the backend assistant and voting core, and the host (tie-break through normal voting rules only).
- **States:**
  - Session stage: `category`, then `preferences`, then `recommended`. After a rejection (or Kept, Proposed) the stage returns to `preferences`; after the route is applied the session closes.
  - Session status: active, closed. One active session per room is **Proposed** (U-11).
- **Failures:** no ILMU entitlement (S2); provider outage (`PROVIDER_UNAVAILABLE`); the model suggests a place before the category (discard it and ask the category again); the place can't be resolved (`PLACE_UNRESOLVED`: give an uncertainty message and offer manual search); TTS fails (text only); the room is busy (`ROUND_BUSY`: the recommendation stays pending); a 0-0 result (tie, so host fallback).
- **Local now:** a scripted fake assistant backend labelled **SIMULATED AI**, a pure stage controller, a grounding gate over a fake place lookup, and submission through `VotingGateway`.
- **Deferred:** the ILMU runtime API for text, speech-to-text, and text-to-speech (**Feasibility gate S2**, DR-07); Places API grounding; Cloud Storage speech with signed URLs (U-15); the voice-command grammar (U-02).

#### Voice, Buttons, and Text Access (UX-01 to UX-04)

These are **cross-cutting** rules with no backend commands of their own. They apply to every member's screens, and as final-UI owner you enforce them app-wide:

- On-screen vote buttons with readable outcomes, AI text input, voting-duration controls, a host End Voting control, and clearly labelled SOS controls (UX-01).
- Everything works with the microphone denied, audio unheard, or the user staying muted (UX-02).
- Co-Pilot approval is a driver **tap** only, never voice (UX-03).
- Driver and host actions use large single-tap controls with no text entry (UX-04). Touch-target size is **TBD**, and setup typing is covered by U-30.

### 2.3 Your app-wide UI/frontend responsibility

You own:

- The common Android shell: `MainActivity`, the Navigation Compose graph, and deep-link routes.
- The theme and shared UI components (`ui/components`: large tap targets, countdown, vote card, SOS banner; see Stack §4).
- Layout, branding, and visual consistency.
- Replacing AH SENG's, DANISH's, and KHAI's **draft** screens with final ones after the branches are combined.

Rules for that work:

- Consume each feature's `UiState` and ViewModel actions. Don't move business rules into composables, and don't rewrite another member's repository logic.
- Apply UX-01 to UX-04 to every screen. Show outcomes as text, never by colour or sound alone. Give every control an accessibility label. Driver and host controls must be single taps.
- The SOS alert outranks vote cards, AI prompts, and music notices (SOS-02 R3). You own the popup layer; KHAI supplies the priority signal.
- Members' draft screens are valid functional handoffs. Visual polish is your job and must not block their pushes.

---

## 3. Required documents and reading order

Paths are relative to the repository root. "Always" means the AI needs it for every task. "Per task" means it is needed only when the task touches that area.

| Document | Purpose | When required |
| --- | --- | --- |
| `JalanTerus-PRD.md` | Product behavior, rules, permissions, AT-01 to AT-40 | Always |
| `Stack.md` | Technical baseline, Android structure, spikes S1 to S5 | Always |
| `CLAUDE.md` / `AGENTS.md` (if present in the repo) | Repository coding instructions | Always, if present |
| `system design/requirements/Navigation/Navigation_feature_design.md` and `Navigation_design.md` | Navigation overview and combined requirement design | Navigation work, or UI for navigation screens |
| `system design/requirements/Co-Pilot/Co-Pilot_feature_design.md` and `Co-Pilot_design.md` | Co-Pilot overview and combined design | Co-Pilot work |
| `system design/requirements/AI destination assistant/AI destination assistant_feature_design.md` and `AI destination assistant_design.md` | AI overview and combined design | AI work |
| `system design/requirements/Non-voice interaction/Non-voice interaction_feature_design.md` and `Non-voice interaction_design.md` | Cross-cutting access rules | UX work, and any final-UI work |
| `system design/requirements/<folder>/<ID>.md` | Individual requirement (the source for the combined file) | When the combined design is missing, incomplete, or disagrees with it |
| `system design/03-data-model-and-erd.md` | Entities, fields, RTDB paths | Any shared model or repository contract |
| `system design/04-interfaces-and-command-contracts.md` | Logical commands, error reason codes | Any command, fake backend, or error handling |
| `system design/05-security-privacy-and-threat-model.md` | Threats, permissions, privacy | Security-relevant work (Co-Pilot tokens, AI secrets) |
| `system design/06-reliability-performance-and-observability.md` | Retries, idempotency, telemetry | Retry or offline behavior |
| `system design/08-integrations-and-feasibility-gates.md` | Provider gates S1 to S5 | Any provider-facing work or claim |
| `system design/09-decisions-and-open-questions.md` | DR-, U-, C-, ADR- register | Whenever a rule is marked Decision required, TBD, or Proposed |
| `system design/10-requirement-traceability.md` | Requirement-to-AT mapping | Verification and handoff |
| `system design/02-system-architecture.md`, `07-deployment-and-environments.md` | Architecture and deployment views | Shell setup and later Firebase integration |
| `system design/README.md`, `00-system-overview.md`, `01-context-and-stakeholders.md` | Package rules, labels, context | Optional background |
| Another member's feature pair | That feature's behavior | Final UI work for that member's feature |

Suggested reading order for one task:

1. The PRD section for the requirement.
2. The feature overview.
3. The combined design section (or the individual `<ID>.md`).
4. `04` for the commands.
5. `03` for the data.
6. `09` for open decisions.

---

## 4. Requirement implementation checklist

Status codes: C = Confirmed, AD = Adopted default, Gate = feasibility gate, DR/U = decision ID. "Local fake scenario" means what the demo or tests must simulate. A green local result does not prove the gated integration works.

### 4.1 Navigation (NAV)

| ID | Behavior (summary) | Status | UI / state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| NAV-01 | Solo map navigation to a destination with optional stops; no room needed | C; Gate S1 | `SoloNavViewModel`: search, add or remove stop, start, stop; state Idle, Planning, Navigating (SIMULATED), Error | Fixed place list; navigator returns success, `NO_ROUTE`, or offline; sign-in not required for Solo (**Assumption**) | none | AT-01; unit test: waypoint order |
| NAV-02 | Every member shows the same route version, destination, stops, and shared ETA after an approved update | C; Gate S1 | `ConvoyMapViewModel` renders `RoomContext.observeRoute`; shows the version number; shared ETA labelled separately from the device ETA (**Proposed**, U-18) | Fake emits v1, then v2; an "offline" toggle then reconnect emits the latest version | AH SENG `RoomContext` | AT-13; locally, two ViewModels on one fake show the same version (this is **not** cross-device evidence) |
| NAV-03 | Separated member chooses Return to Convoy Route or Use My Own Route | C; U-23 | `RecoveryViewModel`: Return = rejoin point ahead on the polyline + remaining stops + destination (**Proposed**); Own = destination only (U-23, Decision required) | Member position off the route; route changes during recovery leads to a re-plan prompt; no route yet means recovery disabled or "may be outdated" | `RoomContext` route and own location | AT-13; unit test: rejoin-point selection |
| NAV-04 | Recovery, private, and SOS navigation never replace the canonical route | C (constraint) | `PersonalNavigator` has no route-write method; no client repository writes `route` | Start recovery and SOS navigation, then assert that the route version is unchanged | KHAI calls `PersonalNavigator` | AT-13 (supporting AT-27); unit test |
| NAV-05 | Canonical route fields; same destination and stops on every phone; paths may differ; car and two-wheeler | AD; Gate S1; DR-04; C-03 | Render `SharedRoute` fields and travel mode; route token use only near the origin (deferred) | Fixture route with every field; a "two-wheeler unsupported" error case | AH SENG / backend computes the route | AT-40; unit test: fixture has all fields |

### 4.2 Co-Pilot (CP)

| ID | Behavior (summary) | Status | UI / state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| CP-01 | Start a separate session from Solo Mode for two people in one vehicle | C | "Share with Co-Pilot" only on the Solo screen; session has no `roomId` | `createCopilotSession` returns `sessionId` + token; a retry returns the same session (**Proposed**) | NAV-01 | AT-14 |
| CP-02 | Access via QR; one slot; hide the QR or reject joins while occupied | C | QR shown in Open Slot and hidden in Occupied; the backend check is the real enforcement | Two simulated scanners join at once: one succeeds, the other gets `SLOT_OCCUPIED` | QR library deferred (I-17); the demo uses "Simulate scan" | AT-14 |
| CP-03 | Driver and co-pilot see the same map, route, and destination | C; Gate S1 | Driver writes the route mirror; co-pilot reads it and shows it without guidance | Mirror flow; driver offline shows a stale mirror with its age (**Proposed**) | S1 for polyline exposure | AT-14 |
| CP-04 | Co-pilot proposes; applies only after the driver taps Approve | C; U-17 | Proposal card with large Approve and Decline; approval only from the tap handler | Propose, then approve or decline; a newer proposal supersedes the older one (**Proposed**) | UX-03, UX-04 | AT-15 |
| CP-05 | Co-pilot leaves; driver removes or ends; access ends | C | Leave (co-pilot), Remove and End (driver); every path is idempotent | After each path, an old command returns `NOT_COPILOT` | — | AT-16 |
| CP-06 | Rescan for every new connection; convoy membership is not authorization | C (constraint) | Co-Pilot code never reads `RoomContext`; no stored token is used to reconnect | A remembered old token returns `TOKEN_INVALID` | — | AT-16; code review |
| CP-07 | Single-use token; reissued when the slot frees; invalid when the session ends | AD | Driver gets a fresh token (`getCopilotJoinToken`, **Proposed**, U-21) | A screenshot of a used token returns `TOKEN_INVALID`; leave increments `tokenVersion` | — | AT-36 |
| CP-08 | A network drop does not release the slot | AD | No disconnect or presence logic touches the slot | Toggle "co-pilot offline", then back: the co-pilot is still in the slot | — | AT-36 |

### 4.3 AI Destination Assistant (AI)

| ID | Behavior (summary) | Status | UI / state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| AI-01 | Integrate ILMU; confirm runtime access, model, speech | C; Gate S2; DR-07 | Backend-only; locally `FakeAssistantBackend` labelled SIMULATED AI | Scripted replies; a "provider down" toggle returns `PROVIDER_UNAVAILABLE` | — | AT-17 (real only after S2) |
| AI-02 | Category first, then preferences | C; Gate S2 | Pure `AssistantStageController`: category → preferences → recommended | Script includes an early place suggestion, which is discarded and the category re-asked | — | AT-17; unit tests |
| AI-03 | Show name and description, spoken output, shared conversation | C; Gate S2 | Shared conversation flow; recommendation card; speech shown as "audio would play (simulated)"; local AI-audio mute | Two observers of the same fake see the same conversation | Cloud Storage speech deferred | AT-17 |
| AI-04 | Voice, buttons, text; "Yes, let's go" = accept, "Suggest another place" = reject | C; U-02 | Buttons call `VotingGateway.castVote`; text field; mic only after an explicit tap | Mic-denied path still completes with buttons and text; voice grammar deferred (U-02) | AH SENG `VotingGateway` | AT-18 |
| AI-05 | Each recommendation goes through ordinary voting exactly once | C | `submitAiRecommendation` once per recommendation; busy leaves it pending | Busy room returns `ROUND_BUSY`, and a later retry returns the same round | AH SENG | AT-18 |
| AI-06 | Rejection: more preferences, new place, new round; approval: route updates | C; U-11 | Outcome feedback returns the stage to preferences and excludes the rejected place; Applied closes the session (**Proposed**) | Fake round outcomes Rejected, Kept, Applied | AH SENG | AT-18 |
| AI-07 | AI proposal records no automatic vote | AD | The open round shows 0-0; a 0-0 close is a tie, so host fallback | Assert the tally is 0-0 at open | AH SENG fake must honor it | AT-37; unit test |
| AI-08 | Shared speech without Walkie-Talkie; generated once per message; per-device mute | AD; Gate S2; U-15 | `speechPath` per message; playback unless muted locally; text always shown | Retrying the same message ID produces one message and one speech entry | Not DANISH | AT-37 |
| AI-09 | Resolve to a real place ID before proposing; never invent facts | C | Grounding gate: unresolved means an uncertainty message plus "another suggestion / manual search", and no proposal | Fake place lookup with resolvable and unresolvable queries | — | AT-37 (supporting AT-17); unit test |

### 4.4 Voice, Buttons, and Text Access (UX), app-wide

| ID | Behavior (summary) | Status | UI / state / actions | Local check | Applies to | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| UX-01 | Vote buttons with readable outcomes, AI text, duration controls, host End Voting, labelled SOS controls | C | Outcome text such as "Approved 3-2, 3 did not vote", "Closing…", "Waiting for host"; pending shown as "Sending…"; rejection reasons shown as plain text | Every listed control exists on every relevant screen | AH SENG voting, ANIQ AI, KHAI SOS | AT-11, AT-26 |
| UX-02 | Core tasks work with the mic declined, audio unheard, or the user muted | C | Mic requested only at a voice task; every voice entry has a button or text equivalent; AI speech always also shown as text | Deny the mic and set volume to 0, then finish voting, AI text, duration selection, host closure, SOS | All | AT-26 |
| UX-03 | Co-Pilot approval is an explicit driver tap even if voice exists | C | No voice intent, notification action, or timer can call approve | A spoken "approve" or voice intent has no effect | ANIQ Co-Pilot | AT-15; code review |
| UX-04 | Driver and host actions are large single taps with no text entry | C; U-30 | Shared large-button component: Accept/Reject, End Voting, Approve/Keep, Approve join / Accept All, Retry apply, music play/pause/skip, Co-Pilot Approve/Decline; host SOS end adds one confirmation tap by design | UI tests per action; touch-target size **TBD** | All | AT-40 |

---

## 5. Project and file structure

### 5.1 Inspect first

At the time of writing, no application code existed. Before proposing files, the AI must inspect the actual checkout:

- Look for `settings.gradle.kts`, `app/`, and the package name.
- Check whether `core/model/SharedContracts.kt` exists.
- Look for any existing DI (dependency injection) or ViewModel factory pattern, and for existing tests.

If code exists, **follow its structure** over the proposal below.

### 5.2 Common Android shell (yours to create and maintain)

If the shared repository has no Android project yet, **you create the one shell everyone uses**, and push it before or alongside your first feature:

1. Create the project in Android Studio with the Compose "Empty Activity" template, Kotlin DSL, and a version catalog. Stack §4 proposes a single `app` module, so don't create extra Gradle modules.
2. Keep the template's minimum SDK and add `// TODO(DR-03) minimum Android version`. The application ID is **TBD** (`07`), so use a temporary one and say so in the handoff.
3. Add Navigation Compose (Stack §2) through the version catalog.
4. Add a debug **Demo launcher** screen with one entry per feature (Navigation, Co-Pilot, AI, Rooms, Voting, Music, Voice, SOS). Members add their entry with a one-line route.
5. Add `core/model/SharedContracts.kt` exactly as in [Section 6.2](#62-proposed-sharedcontractskt-keep-byte-identical).
6. Push it to the shared repository and tell the team the branch name.

If a member has to start before your shell exists, they may use a private scratch project for testing, but they push only their feature folders and tests, never a competing shell.

### 5.3 Proposed files for your features (Proposed; `<pkg>` = the shell's package)

| Path (under `app/src/main/java/<pkg>/` unless noted) | Purpose | Owner |
| --- | --- | --- |
| `MainActivity.kt` | Compose host, Navigation Compose graph, deep-link routes (SOS, invitations later) | ANIQ (shared file) |
| `ui/theme/*` | Material 3 theme | ANIQ (shared) |
| `ui/components/LargeActionButton.kt`, `Countdown.kt`, `OutcomeText.kt` | UX-04 single-tap control, countdown, readable outcome text | ANIQ (shared) |
| `feature/demo/DemoLauncherScreen.kt` | Debug list of feature demos | ANIQ (shared; each member adds one line) |
| `core/model/SharedContracts.kt` | Cross-member models and interfaces | Shared, byte-identical |
| `feature/solo/SoloNavViewModel.kt`, `SoloNavScreen.kt` | NAV-01 | ANIQ |
| `feature/convoy/ConvoyMapViewModel.kt`, `ConvoyMapScreen.kt`, `RecoveryLogic.kt` | NAV-02, NAV-03 (pure rejoin-point logic in `RecoveryLogic.kt`) | ANIQ (convoy map UI); AH SENG owns room logic in `data/room` |
| `core/navigation/FakePersonalNavigator.kt` | Simulated `PersonalNavigator` (NAV-04); later the real Navigation SDK wrapper | ANIQ |
| `data/copilot/CopilotRepository.kt`, `FakeCopilotRepository.kt` | Co-Pilot contract and in-memory backend simulation | ANIQ |
| `feature/copilot/CopilotViewModel.kt`, `CopilotUiState.kt`, `CopilotScreen.kt` | Driver and co-pilot screens | ANIQ |
| `data/assistant/AssistantRepository.kt`, `FakeAssistantRepository.kt` | AI contract and scripted SIMULATED AI | ANIQ |
| `feature/assistant/AssistantStageController.kt`, `GroundingGate.kt` | Pure rules (AI-02, AI-09) | ANIQ |
| `feature/assistant/AssistantViewModel.kt`, `AssistantScreen.kt` | Chat, recommendation card, vote buttons | ANIQ |
| `data/fake/FakeClock.kt` | Controllable time for deadlines in demos and tests (create only if none exists) | Shared helper; first author pushes it, others reuse it |
| `app/src/test/java/<pkg>/…` | `RecoveryLogicTest`, `FakeCopilotRepositoryTest`, `AssistantStageControllerTest`, `GroundingGateTest`, `PersonalNavigatorRouteSafetyTest` | ANIQ |

Don't create empty folders or placeholder layers. Add a file only when it holds real code.

How fakes are injected (no DI framework, Stack §4): ViewModels take repository interfaces in their constructor. Each feature's demo entry composable builds its fakes and ViewModel, using the lifecycle `viewModel { … }` initializer if the project's lifecycle version provides it, otherwise a `ViewModelProvider.Factory`. Later, the real Firebase or SDK implementation replaces the fake in the same place.

### 5.4 Shared files that need coordinated edits

| File | Rule |
| --- | --- |
| `settings.gradle.kts`, root and `app/build.gradle.kts`, `gradle/libs.versions.toml` | ANIQ owns them. Members add dependencies only when a requirement needs it, in a separate small commit explained in the handoff. |
| `AndroidManifest.xml` | ANIQ owns it. Permissions are requested at the relevant task (location, camera at QR scan, microphone at voice, notifications at SOS: `07` §4). Members describe needed entries in their handoff. |
| `MainActivity.kt` / navigation graph / `DemoLauncherScreen.kt` | ANIQ owns them. Members add one demo route line in a separate commit. |
| `ui/theme/*`, `ui/components/*` | ANIQ owns them. Members don't restyle. |
| `core/model/SharedContracts.kt` | Byte-identical everywhere. Change it only after team agreement, then update all four guides. |

Never let four members independently replace these files or create separate app foundations.

---

## 6. Shared contracts and dependencies

### 6.1 Who provides and consumes what

| Contract (Proposed) | Provider | Consumers | Backed in production by |
| --- | --- | --- | --- |
| `RoomContext`: current uid, members and roles, latest locations, canonical route | AH SENG | ANIQ (convoy map, recovery), KHAI (SOS identity, sender location, host check), DANISH (host check) | Firebase Auth, RTDB listeners on `participants`, `locations`, `route` |
| `VotingGateway`: active round, AI submission, cast vote | AH SENG | ANIQ (AI-04, AI-05, AI-07) | `startVote(source = ai / recommendationRef)`, `castVote` in Cloud Functions |
| `PersonalNavigator`: device-local guidance | ANIQ | KHAI (SOS-03 Navigate to Member), ANIQ (NAV-01, NAV-03) | Navigation SDK session (S1); never writes `rooms/{r}/route` |
| Co-Pilot repository | ANIQ | ANIQ only (separate root; no room data) | `copilot` handlers, `copilotSessions/*` |
| Music state, listening choice | DANISH | ANIQ final UI | Host-only `rooms/{r}/music` write (no backend command) |
| Voice state and speaking exceptions | DANISH | ANIQ final UI; voting and AI only through backend hooks | `voice` handlers and LiveKit (optional) |
| SOS incidents, responses, alert priority | KHAI | ANIQ final UI and popup layer | `createSOS`, `respondToSOS`, `endSOS`, FCM |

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

Notes:

- `kotlinx.coroutines` normally arrives through the AndroidX lifecycle libraries. If `Flow` doesn't resolve, add the coroutines dependency through the version catalog as a coordinated change.
- In production, the assistant backend opens AI rounds itself (`startVote(source = ai)`), and the client uses `startVote(recommendationRef)` only for a pending recommendation (`04` §5). `submitAiRecommendation` is the client-side boundary for both paths, and the fake simulates the backend.
- The field set follows `03` but is deliberately small. Feature-specific types (Co-Pilot proposal, AI message) stay in your own packages.

### 6.3 Cross-member rules you must respect

- **Shared route:** consume `RoomContext.observeRoute`. Never compute or merge route versions on the client (NAV R3).
- **AI to voting:** AI proposals use AH SENG's ordinary voting through `VotingGateway`. Don't build a separate AI vote, a second approval step, or a competing route-update path (AI-05). The rejected-AI-round flow returns to preference gathering.
- **Co-Pilot is separate:** it is its own session with its own data root. It has no `roomId` and never reads `RoomContext`. Approval happens only through the driver's tap (CP-04, CP-06, UX-03).
- **KHAI's SOS navigation** calls your `PersonalNavigator.start(TO_SOS_SENDER, …)`. It must never touch the convoy route (NAV-04, SOS-03).
- **DANISH's audio:** AI speech (AI-08) doesn't depend on Walkie-Talkie. No source specifies audio focus between AI speech playback and Spotify. Treat it as **TBD**, agree with DANISH, and don't invent auto-muting behavior.
- **UX rules apply to every member's screens** (UX-01 to UX-04). When integrating their drafts, check the control list in [Section 4.4](#44-voice-buttons-and-text-access-ux-app-wide).

### 6.4 When a provider's code isn't available yet

- If AH SENG's branch isn't merged, write a small `FakeRoomContext` / `FakeVotingGateway` in your **demo or test** package that implements the interfaces from Section 6.2. Give it fixed members (host, two members, newcomer), a route v1 and v2, and an active round. Don't copy AH SENG's repository logic.
- At combination time, delete your stand-in fakes, or keep them as test doubles, and point the demo at AH SENG's real fakes.

---

## 7. Local demo and fake behavior

Data flow: a composable sends an action to the ViewModel. The ViewModel calls the repository interface, which is a fake implementation locally. The fake updates its in-memory `StateFlow`s, and the ViewModel maps them into a `UiState`. Domain decisions (stage control, grounding, rejoin point, slot claim, approval rules) live in pure Kotlin or fakes, **never in composables**.

Every fake has these simulation controls (Proposed):

- `actAs(uid)` to switch identities.
- `failNext: String?` to return a `Rejected(reason)`.
- `latencyMs` to simulate delay.
- `offline: Boolean` to simulate disconnection.
- `reset()` to restore the fixture.

All fakes use the shared `FakeClock`. Label simulated outcomes on screen: **SIMULATED NAVIGATION**, **SIMULATED AI**, **QR SIMULATED**.

| Feature | Fixture | Repeatable demo script | Reset |
| --- | --- | --- | --- |
| Solo (NAV-01) | Places: "Ipoh Old Town", "Tapah R&R", "Cameron Highlands" | Pick a destination and add a stop: Navigating (SIMULATED) with stops in order. Set `failNext = "NO_ROUTE"`: error and retry, with stops kept. Deny location: the explanation is shown | Reset clears the plan |
| Convoy map and recovery (NAV-02 to NAV-05) | Fake `RoomContext`: host + 2 members; route v1 → v2 | Two map ViewModels show v1, then both show v2. Move "me" off the route and open recovery: Return picks the rejoin point ahead; Own Route uses the destination only (`TODO(U-23)`). Start SOS navigation: route version unchanged | Reset to v1 |
| Co-Pilot (CP-01 to CP-08) | Users: driver, co-pilot, scanner2 | Create session: QR (token T1) shown. Co-pilot and scanner2 join at once: one `SLOT_OCCUPIED`. Scanner2 reuses T1: `TOKEN_INVALID`. Co-pilot proposes a stop; the driver approves: mirror v2. Co-pilot goes offline then online: slot kept. Driver removes: an old command gets `NOT_COPILOT` and new token T2 is shown. Rejoin with T2 succeeds. End: `SESSION_ENDED` | Reset to a new session |
| AI (AI-01 to AI-09) | Scripted replies; place table where "Nasi Kandar Ipoh" resolves and "Imaginary Café" doesn't; fake `VotingGateway` | Start: category question. Script an early place suggestion: discarded, category re-asked. Answer "food", then "cheap, near Ipoh": recommendation card with place ID, "audio (simulated)". Round opens 0-0. Tap "Suggest another place": rejected, stage back to preferences, place excluded. Tap "Yes, let's go": approved, session closed. Unresolvable query: uncertainty message, no round. Busy room: recommendation pending, retry later | Reset clears the session |
| UX (UX-01 to UX-04) | Any screen | Mic permission denied and volume 0: finish voting, AI text, duration selection, host End Voting, SOS. Spoken or voice "approve" on Co-Pilot: no effect | n/a |

A local fake does **not** prove real authentication, authorization, cross-device consistency, notification delivery, or provider support.

---

## 8. Step-by-step coding workflow

Work on one requirement or one thin end-to-end slice at a time, and fix failures before broadening the scope.

| Step | What to do | Why | How to run | Observable result |
| --- | --- | --- | --- | --- |
| 1 | Pick the slice and write its acceptance checks from the requirement file and AT IDs | Defines "done" | — | A short checklist in the chat |
| 2 | Inspect the repo: Git status, packages, `SharedContracts.kt`, existing tests | Reuse what exists; avoid conflicts | `git status`, open the files | A list of files to touch |
| 3 | Write the pure rule (for example `AssistantStageController`) and its unit test | Logic is testable without UI | `.\gradlew.bat testDebugUnitTest` (Windows) or `./gradlew testDebugUnitTest` | The test fails first, then passes |
| 4 | Write the repository interface and fake, including the role and failure cases | Simulates the backend locally | Unit tests | Rejections carry the reasons from `04` |
| 5 | Write the ViewModel with a `UiState` `StateFlow` and actions; keep pending and confirmed states distinct | UI-independent state | ViewModel tests (needs `kotlinx-coroutines-test`; check that it is present first) | State transitions match the checks |
| 6 | Build the screen (final quality for your features) and add a demo launcher entry | Exercise it on a device | `.\gradlew.bat installDebug` | The screen works through the demo script |
| 7 | Run the demo script from Section 7, including the failure toggles | Manual evidence | Emulator or device | Every expected result is seen |
| 8 | Review the diff and remove unused code; record checks and results | Clean handoff | `git diff` | Results table filled in |
| 9 | Push and hand off (Section 10) | Combine with the team | Git | Branch URL recorded |

### Reusable prompts for ANIQ

1. **Start a feature:**

   ```text
   I'm ANIQ. I want to work on <feature or IDs>. Run the document preflight, summarize the behavior, success checks and open decisions, then propose the smallest plan.
   ```

2. **Implement one requirement:**

   ```text
   Implement <ID> only. Inspect the existing code first, follow Section 5 of my guide, write the pure rule and its test first, then the fake, ViewModel and screen. Show what you ran and the output.
   ```

3. **Debug:**

   ```text
   This fails: <paste build log or stack trace>. Find the root cause in the shared code, fix it once, and rerun the failing check.
   ```

4. **Review:**

   ```text
   Review my change against <IDs>: correctness, role and failure cases, UX-01 to UX-04, unused code, and anything claimed as validated that is only simulated.
   ```

5. **Push:**

   ```text
   Help me push this work to aniqmustazar/JalanTerus: inspect git status, remotes and branches, stage only the needed paths, and give me the exact commands.
   ```

6. **Handoff:**

   ```text
   Fill in the handoff template from Section 10 for what we built, using only results we actually observed.
   ```

7. **Final UI for another member:**

   ```text
   Integrate the final UI for <member>'s <feature>. Read their feature pair and handoff, consume their UiState and actions without changing their rules, and apply UX-01 to UX-04.
   ```

---

## 9. Verification and readiness for merging

Commands are **conditional examples**: they need an Android project with the Gradle wrapper (Android Studio includes a JDK). Use the repository's actual tasks if they differ.

- Windows: `.\gradlew.bat testDebugUnitTest`, `.\gradlew.bat assembleDebug`, `.\gradlew.bat installDebug`
- macOS/Linux: `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, `./gradlew installDebug`

Meaningful tests (avoid tests that just restate the code):

- `RecoveryLogicTest`: rejoin point is ahead of the member, remaining stops are kept, own route goes to the destination only.
- `PersonalNavigatorRouteSafetyTest`: starting RETURN_TO_CONVOY, OWN_ROUTE, or TO_SOS_SENDER leaves `SharedRoute.version` unchanged.
- `FakeCopilotRepositoryTest`: concurrent joins give one co-pilot; used token gives `TOKEN_INVALID`; leave and remove reissue the token; old command gives `NOT_COPILOT`; non-driver approve gives `NOT_DRIVER`; repeated approve gives `PROPOSAL_NOT_PENDING`; offline toggle keeps the slot.
- `AssistantStageControllerTest`: an early suggestion is discarded; category comes before preferences; rejection returns to preferences with the place excluded.
- `GroundingGateTest`: an unresolved place produces no proposal and an uncertainty message; a resolved place carries a place ID.
- AI voting test with the fake gateway: AI round opens 0-0; a duplicate submission returns the same round; busy keeps the recommendation pending.

Manual and device checks: run the demo scripts on an emulator or phone, run the UX-02 microphone-denied and volume-0 pass, and do a basic screen-reader pass (UX-01).

Record results like this:

| Check | Command or steps | Observed result | Date |
| --- | --- | --- | --- |
| Unit tests | `.\gradlew.bat testDebugUnitTest` | e.g. "27 tests, 0 failures" (paste the real output) | |

**Local scope complete** means: the selected requirements behave as specified in the demo, the relevant unit tests pass with recorded output, the failure and role cases are shown, and the open decisions are visible as `TODO(<ID>)`. **Integration complete** is separate and later: real Navigation SDK (S1), ILMU (S2), Cloud Functions, Rules, and multi-device ATs. If a check cannot run, say what blocked it and what remains. Never declare it verified.

---

## 10. Handoff, GitHub push, and later integration

### 10.1 Publishing your work to the shared repository

The repository is [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus), and everyone is already a collaborator. The AI guides ANIQ through these steps, using the **observed** remote, branch, and paths:

1. **Inspect.** Run `git status`, `git remote -v`, `git branch -a`, and `git remote show origin` (this shows the default branch; don't assume its name). If there is no checkout, clone it with `git clone https://github.com/aniqmustazar/JalanTerus.git`. Confirm that the remote points to this repository, and keep any uncommitted work (commit it or stash it first).
2. **Branch.** Use the team's existing branch workflow. If none is documented, propose `aniq/<feature-slug>` (for example `aniq/copilot`), created from the latest default branch (`git fetch origin` then `git switch -c aniq/copilot origin/<default>`). ANIQ combines branches later. There is no mandatory pull-request policy unless the team adopts one.
3. **Stage deliberately.** Stage the source, tests, fixtures, demo harness, and any setup notes needed to reproduce the feature: `git add <exact paths>`. Exclude `build/`, `.gradle/`, `.idea/`, `local.properties`, keystores, `google-services.json` and other credentials, and unrelated changes. Check `.gitignore`.
4. **Review, commit, push.** Review with `git diff --staged`, commit with `git commit -m "<IDs>: <summary>"`, then push with `git push -u origin <branch>`. Run these in a terminal at the repository root. If you hit an authentication, build, or push error, paste it and the AI helps fix the actual cause. **Never force-push**, and never overwrite teammates' work.
5. **Record.** Note the branch, commit hash (`git log -1 --oneline`), and the repository or PR link, plus test results and demo steps. A successful push is **not** a completed merge. If the AI cannot run Git itself, it gives the commands and checks the output you paste, instead of claiming success.

### 10.2 Handoff template

```markdown
## Handoff: ANIQ — <feature> (<IDs>)
- Branch / commit / link: <branch> / <hash> / <URL>  (pushed: yes/no; merged: no)
- Changed files: <paths, grouped: feature, data, tests, shared files>
- Demo steps: <launcher entry> → <script> → expected results
- Shared contracts used or changed: <SharedContracts.kt unchanged / proposed change + reason>
- Verification: <command> → <observed output>; manual checks: <list>
- Known limitations: <e.g. SIMULATED NAVIGATION; QR simulated; AI scripted>
- Open decisions: <TODO IDs, e.g. U-23, U-17, U-11>
- Dependencies: <e.g. needs AH SENG VotingGateway merged>
- Remaining integration: <S1/S2, Cloud Functions, Rules, device ATs>
- Final UI notes: <screens finished / screens still draft>
```

### 10.3 How Firebase and providers connect later (not in the local phase)

- **Navigation:** replace `FakePersonalNavigator` with a Navigation SDK wrapper. Include the Navigation SDK **without** the standalone Maps SDK (`07` §4). Run spike S1 (route token, deviation, map without guidance), DR-04 (deviation acceptance), and C-03 (token use away from the origin). The route listener becomes an RTDB listener on `rooms/{r}/route`.
- **Co-Pilot:** replace the fake with callable functions `createCopilotSession`, `getCopilotJoinToken` (Proposed), `joinCopilot`, `proposeCopilotChange`, `approveCopilotChange`, `leaveCopilot`, `removeCopilot`, and `endCopilot` in TypeScript Cloud Functions, using an RTDB transaction for the slot claim. Add Rules where `joinToken` is unreadable, the route mirror is writable only by the driver, and meta and proposals are readable only by the driver and the current co-pilot. Add Google Code Scanner and ZXing core for real QR codes.
- **AI:** add `sendAssistantMessage`, `getAssistantSpeech`, and `closeAssistantSession` (Proposed) in the `assistant` handlers. ILMU keys live in Secret Manager; Places Text Search does the grounding; speech goes to Cloud Storage with signed URLs. Spike S2 must pass, or its text-only fallback needs product acceptance.
- **UX:** no backend work. Keep the button and text paths working when providers fail (PRD §11 failure isolation).
- Swapping a fake for a Firebase repository does **not** by itself implement the trusted rules. The backend handlers and Security Rules must enforce them, with emulator tests (`node:test`, `@firebase/rules-unit-testing`).

---

## Appendix: open decisions and gates for your features

| ID | Topic | Status | Affects |
| --- | --- | --- | --- |
| S1 | Navigation SDK and route token | Feasibility gate | NAV-01 to NAV-05, CP-03 |
| S2 | ILMU text and speech | Feasibility gate | AI-01 to AI-09 |
| DR-03 | Minimum Android version | Decision required | Shell |
| DR-04 | Per-device route deviation acceptance | Decision required (after S1) | NAV-05 |
| DR-07 | ILMU model, speech, languages, formats | Decision required (after S2) | AI-01, AI-03, AI-08 |
| C-03 | Route token use away from the origin | Decision required (after S1) | NAV-02, NAV-05 |
| U-02 | Voice command recognition path | Decision required | AI-04, UX-01 |
| U-04 | Co-Pilot session retention | Decision required | CP |
| U-11 | AI session lifecycle, one per room | Proposed | AI-06 |
| U-15 | Signed URL lifetime, audio format | TBD | AI-08 |
| U-17 | Co-Pilot decline and supersede | Proposed | CP-04 |
| U-18 | Shared ETA refresh | Proposed | NAV-02 |
| U-21 | `getCopilotJoinToken` | Proposed | CP-07 |
| U-23 | Own route includes stops? | Decision required | NAV-03 |
| U-24, U-25 | Route origin when host fix is old; travel-mode choice | Proposed | NAV-05 |
| U-27 | Mode and duration for AI rounds | Proposed | AI-05 |
| U-30 | Host setup text entry | Proposed | UX-04 |
