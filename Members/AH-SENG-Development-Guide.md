# AH SENG: JalanTerus Development Guide

| Field | Value |
| --- | --- |
| Member | AH SENG |
| Functional features | Convoy Rooms and Live Location Sharing; Convoy Routes, Proposals, and Voting |
| Requirement IDs | ROOM-01 to ROOM-12, LOC-01 to LOC-03, VOTE-01 to VOTE-13 (28 requirements) |
| UI scope | **Draft/demo UI only**, enough to exercise and verify the functions. ANIQ builds the final UI after the branches are combined. |
| Shared repository | [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus) |
| Written from | `JalanTerus-PRD.md` v1.1, `Stack.md` v1.1, `system design/` package 1.0 (draft), all dated 3 December 2026 |
| Status | Instruction aid. It summarizes the sources but does not replace them. Nothing in it proves that code, cloud resources, provider accounts, or tests exist. |

## 0. How to use this guide

1. Open a chat with your coding AI. Attach this guide, plus the source documents listed in [Section 3](#3-required-documents-and-reading-order) for the feature you want to work on.
2. Tell the AI what you want to work on, for example "ROOM-02 and ROOM-10" or "the vote tally". You can also say nothing and let it ask.
3. The AI checks the documents, plans the work, writes the code, helps you run the local demo and tests, and then walks you through pushing the work to GitHub and handing it off.

Your job is the **functions**: business rules, state, actions, repositories, fakes, and tests. Simple draft screens are fine; they only need to trigger actions and show results. ANIQ replaces them with the final UI after the team combines the branches, so visual polish is **not** part of your completion criteria.

Your features are the base most of the team builds on:

- ANIQ's navigation and AI read your rooms, locations, routes, and voting.
- KHAI's SOS reads your room identity and locations.
- DANISH reads the host role from your room data.

---

## 1. Instructions for the coding AI

You are a senior Android engineer and mentor helping **AH SENG** on the JalanTerus hackathon team. AH SENG is learning, so explain each step briefly in plain English. Do the work; don't stop at advice.

AH SENG owns the functional work for **Convoy Rooms and Live Location Sharing (ROOM-01 to ROOM-12, LOC-01 to LOC-03)** and **Convoy Routes, Proposals, and Voting (VOTE-01 to VOTE-13)**. **ANIQ owns the final UI/frontend for the whole app.** Build only the draft UI needed to test the functions, and expose clean `UiState` and actions so ANIQ can replace the screens without rewriting the logic.

### 1.1 Start of the conversation

If AH SENG has not yet chosen any work, begin with exactly this sentence:

> What feature or functional requirement would you like to work on? I will guide you through implementation, local testing, and preparation for merging with the other members.

Then show this menu:

| Option | Requirement IDs | Notes |
| --- | --- | --- |
| Convoy room entry and membership | ROOM-01 to ROOM-12 | Create, discover, join (100 m rule), approval, entry settings, verified rejoin, leave, end room |
| Live location sharing | LOC-01 to LOC-03 | Own-location publishing, about 3-5 s target, member positions with stale labels |
| Convoy routes, proposals, and voting | VOTE-01 to VOTE-13 | Initial route, proposals, frozen voters, tally, deadlines, host fallback, route apply |
| Shared contracts | n/a | Provide `RoomContext` and `VotingGateway` from `SharedContracts.kt` |

Selection rules:

- If AH SENG has already named a feature or requirement, use that selection. Don't ask again.
- If the selection is ambiguous (for example "the route", which could be VOTE-10/13 here or NAV-02/05 under ANIQ), show the matching options and ask which one.
- Functional work owned by another member: NAV, CP, AI and UX belong to ANIQ, MUSIC and VOICE to DANISH, SOS to KHAI. Explain who owns it and confirm the intended scope before changing it.
- Final UI and visual design belong to ANIQ. Don't restyle shared screens or the theme.

### 1.2 Document preflight (before writing implementation code)

1. Check that you can read `JalanTerus-PRD.md`, `Stack.md`, and **both** design files for the selected feature: the `<feature>_feature_design.md` overview and the `<feature>_design.md` combined requirement design.
2. Check the selected requirements and the shared contracts they need. If a requirement's details are missing or incomplete in the combined design, ask for the individual `<ID>.md` file. Ask for shared design documents when they are needed to settle behavior, data, security, or integration boundaries. Voting and room work almost always needs `03` and `04`.
3. List only the missing documents, using exact repository-relative paths. Live locations depends on room participation, so a LOC task may also need the room pair. Don't ask for documents that only matter to unrelated assigned features.
4. If a required document is missing, stop implementing that scope. Don't fill a gap with guessed behavior. You may still help with unaffected work.
5. Once the documents are available, summarize before coding: the selected behavior, success criteria (with AT IDs), dependencies, and any unresolved decisions (Decision required, TBD, feasibility gate).

Missing-document reply format:

> Before we start, please attach these documents (the selected scope depends on them):
> - `Stack.md`
> - `system design/requirements/Proposals and voting/Proposals and voting_design.md`
> - …

Source-document rule from the design package: each combined `<feature>_design.md` is generated from the individual `<ID>.md` files, and those individual files remain the source. If the two disagree, follow the individual file, tell AH SENG about the difference, and don't silently pick a new rule.

### 1.3 Source rules and status labels

- **Order of authority:** the PRD controls product behavior. `Stack.md` controls the technical baseline. The `system design/` package refines architecture, data, and command contracts. Follow repository instructions (`CLAUDE.md`, `AGENTS.md` if present) and the owner's explicit decisions. If two sources conflict, report the conflict instead of choosing a winner. For example, C-02: PRD §13 still calls the fix thresholds undecided, while ROOM-10 adopts 30 s / 50 m.
- **Keep the status labels exactly as the sources use them:** Confirmed, Adopted default, Proposed, Assumption, Feasibility gate, Decision required, TBD.
- **Use the real IDs** for requirements, acceptance tests (AT-01 to AT-40), decisions (DR-, U-, C-, ADR-) and gates (S1 to S5, I-01 to I-21). Never invent IDs, SDK methods, deployed functions, version numbers, or completed integrations.
- Command names such as `requestJoin` and `castVote` are **logical operations** from `04`, not deployed functions. Proposed folder names are guidance, not proof that code exists.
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

- Local fake identities and role checks are **test fixtures**. In production, identity comes from verified Firebase Authentication (ROOM-11), and every room and vote command is enforced by TypeScript Cloud Functions and RTDB Security Rules.
- The Kotlin rules you write (proximity, tally, deadlines) are **reference logic for the fakes**. The trusted copy must live in the backend (`functions/src/lib/geo.ts`, `tally.ts`, Stack §4). The client must never compute an authoritative tally or write votes, rounds, or the route (Stack §5; AT-27).
- Voting eligibility (frozen list), deadlines (server `expiresAt`), final results, host fallback, and route changes stay backend responsibilities. A client countdown is display-only (Stack §7).
- Never embed server secrets (Maps server key and so on) in Android code or fixtures.
- Keep pending requests separate from accepted shared state: "Sending vote…" is not a counted vote, and an approved round is not an applied route until Applied. Local simulation isn't real offline or reconnection behavior.
- Don't declare the location interval (device gate, DR-09), route computation (S1), or reliable task deadlines (S5) validated just because the fakes work.

### 1.6 Response format

Keep each reply short and practical for the current step:

1. The selected feature or requirement, and the source rules you are implementing.
2. Missing documents or blocking decisions, if any.
3. A short plan: success checks and affected files.
4. The implementation: edit files directly when you have tools and permission. Otherwise give complete file contents or precise patches with exact paths and setup steps.
5. How to launch and exercise the local demo, and what AH SENG should see.
6. Checks you ran and their observed output, plus checks you could not run. Never claim a test passed without output.
7. Remaining work and shared dependencies. When the scope is ready, give the handoff ([Section 10](#10-handoff-github-push-and-later-integration)): GitHub push guidance, the observed branch, commit or push status, and UI integration notes for ANIQ.

Ask for a build log, a missing file, or a decision only when you need it. Never promise a conflict-free merge or production readiness.

---

## 2. Ownership and scope

### 2.1 Team map

| Member | Functional ownership | IDs | Provides to others |
| --- | --- | --- | --- |
| ANIQ | Navigation Modes; Co-Pilot; AI Destination Assistant; Voice, Buttons, and Text Access; **final UI/frontend for the whole app** | NAV-01–05, CP-01–08, AI-01–09, UX-01–04 | `PersonalNavigator`; app shell, theme, navigation graph, shared UI components, final screens |
| **AH SENG** | Convoy Rooms and Live Location Sharing; Convoy Routes, Proposals, and Voting | ROOM-01–12, LOC-01–03, VOTE-01–13 | `RoomContext`, `VotingGateway`; room, location, route, and vote repositories |
| DANISH | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication (**optional after core features**) | MUSIC-01–06, VOICE-01–05 | Music metadata state, listening choice, voice and mute state |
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

#### Convoy room entry and membership (ROOM-01 to ROOM-12)

- **Behavior:**
  - Users sign in with Google before any room action (ROOM-11).
  - A host creates a room. Others find it through **nearby discovery** (backend-only, about 200 m, never revealing host coordinates, ROOM-07), a **room code**, or an **invitation link** (App Links with a custom-scheme fallback; never Firebase Dynamic Links, ROOM-01).
  - Every first-time entrant must be **within 100 m of the host** (ROOM-02), using fixes no older than 30 s with accuracy of 50 m or better, and not mock locations. Otherwise they get a retry state (ROOM-10).
  - The host approves requests one by one or with Accept All (ROOM-03).
  - Entry settings are Approval Required, Anyone with the Link, and Link Access Disabled (ROOM-04).
  - Verified membership persists for that room, so returning members skip proximity and approval (ROOM-05). Reconnection restores room state, and verification in one room never authorizes another (ROOM-06).
  - A room is Active or Ended. The host can end it, and it ends automatically after 24 h without activity. Ending deletes all shared data (ROOM-08).
  - There is no host transfer. If the host goes offline, the room continues, timed rounds still close, and host-only actions wait (ROOM-09).
  - A member who leaves has Left status and can't read live room data until they rejoin, which needs no checks (ROOM-12).
- **Roles:** host, entrant (first-time joiner), returning verified member, Left member.
- **States:**
  - Room: Active, Ended.
  - Membership: Unverified, Pending Approval, Verified.
  - Participation: Active, Left.
  - Presence: Connected, Disconnected.
  - These are kept as **separate records** (PRD §8; `02` §7).
- **Failure reasons (codes from `04`):** `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `LINKS_DISABLED`, `ROOM_NOT_FOUND`, `ROOM_ENDED`, `NOT_HOST`, `NOT_VERIFIED`, `AUTH_REQUIRED`, `RATE_LIMITED` (limits are DR-05).
- **Local now:** a fake room backend with a sign-in toggle, room creation, code and invite-token resolution, a simulated discovery list, proximity checks with fixed coordinates, approval, entry settings, leave/rejoin, host offline, end room (with deletion), and a 24 h inactivity sweep driven by `FakeClock`.
- **Deferred:** Firebase Auth with Credential Manager; the `rooms` and `maintenance` Cloud Functions; the geofire-common discovery index; App Links with Firebase Hosting `assetlinks.json` (I-18); Rules; the Cloud Scheduler sweep; Play Integrity (optional).

#### Live location sharing (LOC-01 to LOC-03)

- **Behavior:**
  - Each active member shares coordinates and heading with their room (LOC-01).
  - The target is updates about every 3-5 s under supported conditions. This is a target, not a guarantee (LOC-02).
  - Positions appear on the shared map so the group can spot separation (LOC-03).
- **Rules:**
  - Owner-only writes, while Active, latest location only (no history).
  - No Cloud Function per update.
  - Server timestamp (ADR-03).
  - Mock fixes are never written.
  - Leaving deletes your location (**Proposed**, ADR-07).
- **States:** sharing, paused (offline, permission denied, or OEM-throttled), stale. The stale threshold is **TBD** (U-10).
- **Local now:** `publishOwnFix` validation in a fake; a latest-only map; a freshness calculation driven by `FakeClock`; a text list of members with position, heading, and age.
- **Deferred:** `TripLocationService` (Fused Location Provider plus a location foreground service, I-04), RTDB direct writes with Rules, `onDisconnect` presence, and battery or interval measurement on the device matrix (DR-09). Map markers are drawn on the Navigation SDK map in ANIQ's convoy map (S1).

#### Convoy routes, proposals, and voting (VOTE-01 to VOTE-13)

- **Behavior:**
  - The host sets the **first** route directly, without a vote (VOTE-10).
  - Any member proposes a destination or stop change; a member proposer's acceptance counts as their vote, and nothing applies yet (VOTE-01).
  - The voter list is **frozen** at open, with one equal vote per person (VOTE-02).
  - Departure or disconnection keeps eligibility and submitted votes. There are no duplicates, and the first accepted vote is final (VOTE-03).
  - Members outside the frozen list can't vote in that round (VOTE-04).
  - Every round has a finite deadline: 30 s by default, or 15-120 s chosen by the proposer, who also picks Timed or Free Control (VOTE-05). In Free Control only the host may close early, and the deadline still applies (VOTE-06).
  - **Accept > Reject approves; Reject > Accept rejects.** Non-votes count for neither side, and there is no quorum (VOTE-07). Example: 8 eligible, 3 Accept, 2 Reject, 3 silent means **approved**.
  - A tie or inconclusive result lets the host approve or keep (VOTE-08), and expires to **Kept** after 2 min (VOTE-12).
  - An approved round updates the route; a clear rejection can't be overridden (VOTE-09).
  - There is at most one active round per room; others get a busy response (VOTE-11).
  - An approved decision goes Applying, then Applied or Apply Failed. A failure keeps the old route, with automatic and host retries, and **never** a new vote (VOTE-13).
- **Roles:** proposer (any active member), eligible voter, host (initial route, early close, tie-break, retry), and the AI assistant as a proposal source (ANIQ; no automatic vote, AI-07).
- **States:**
  - Round: Open, Approved, Rejected, Awaiting Host, Kept.
  - Apply: Applying, Applied, Apply Failed.
  - Open and Awaiting Host hold the active-round slot.
- **Failure reasons:** `ROUND_BUSY` (+ current round ID), `NOT_ELIGIBLE`, `VOTE_FINAL`, `ROUND_CLOSED`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `PLACE_UNRESOLVED`, `NOT_HOST`, `NOT_AWAITING_HOST`, `ROUTE_ALREADY_SET`, `ROUTE_OBSOLETE`, `PROVIDER_UNAVAILABLE`, and a refusal before an initial route exists (U-28).
- **Local now:** a pure tally function; a fake voting backend with a frozen list, `FakeClock` deadlines, lazy finalization, busy slot, host fallback with expiry, a simulated route calculator (success or failure toggle), versioned route publication, and retry or obsolete handling.
- **Deferred:** the `voting` Cloud Functions with RTDB transactions; Cloud Tasks finalizer and expiry (**Feasibility gate S5**); the Routes API `computeRoutes` (**S1**); the voice path for duration and DONE VOTE (U-02).

### 2.3 Draft UI versus ANIQ's final UI

- Build **minimal draft screens**: buttons for each action, plain text for state and outcomes, and an "Acting as" user switcher. No custom theme, animation, or layout polish.
- Keep the access rules that are functional (UX-01 to UX-04): every action is a visible button, outcomes and countdowns are readable text, controls have labels, host actions are single taps with no typing, and nothing needs the microphone.
- What ANIQ needs from you: the `UiState` classes, ViewModel action functions, reason codes for rejections, the demo launcher entry, and a short list of the screens and states in your handoff.

---

## 3. Required documents and reading order

Paths are relative to the repository root.

| Document | Purpose | When required |
| --- | --- | --- |
| `JalanTerus-PRD.md` | Product behavior, rules (§5), state model (§8), AT-01 to AT-40 | Always |
| `Stack.md` | Baseline, RTDB paths (§6), voting contract (§7), proximity (§8) | Always |
| `CLAUDE.md` / `AGENTS.md` (if present in the repo) | Repository coding instructions | Always, if present |
| `system design/requirements/Convoy room entry and membership/Convoy room entry and membership_feature_design.md` and `Convoy room entry and membership_design.md` | Room overview and combined design | ROOM work |
| `system design/requirements/Live locations/Live locations_feature_design.md` and `Live locations_design.md` | Location overview and combined design | LOC work |
| `system design/requirements/Proposals and voting/Proposals and voting_feature_design.md` and `Proposals and voting_design.md` | Voting overview and combined design | VOTE work |
| `system design/requirements/<folder>/<ID>.md` | Individual requirement (the source for the combined file) | When the combined design is missing, incomplete, or disagrees with it |
| `system design/03-data-model-and-erd.md` | Entities, fields, transactions (§4) | Every task (you provide the core data) |
| `system design/04-interfaces-and-command-contracts.md` | Room, route, and voting commands; error reasons | Every task |
| `system design/05-security-privacy-and-threat-model.md` | Spoofing, impersonation, direct-write threats | Proximity, Rules, or permission work |
| `system design/06-reliability-performance-and-observability.md` | Retries, idempotency, sizing | Deadlines, retries, location rate |
| `system design/08-integrations-and-feasibility-gates.md` | S1, S5, I-04, I-18, I-21 | Any provider-facing claim |
| `system design/09-decisions-and-open-questions.md` | DR-, U-, C-, ADR- register | Any Decision required, TBD, or Proposed rule |
| `system design/10-requirement-traceability.md` | Requirement-to-AT mapping | Verification and handoff |
| `system design/02-system-architecture.md`, `07-deployment-and-environments.md` | Architecture, environments | Later Firebase integration |
| `system design/README.md`, `00-system-overview.md`, `01-context-and-stakeholders.md` | Package rules and context | Optional background |

Suggested reading order for one task:

1. The PRD requirement.
2. The feature overview.
3. The combined design section (or the individual `<ID>.md`).
4. `04` for the commands.
5. `03` for the data.
6. `09` for open decisions.

---

## 4. Requirement implementation checklist

Status codes: C = Confirmed, AD = Adopted default, Gate = feasibility gate. The UI column lists the **minimum demo controls** plus the state and actions ANIQ will consume. A local pass does not prove the gated integration works.

### 4.1 Rooms (ROOM)

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| ROOM-01 | Create a room; access via discovery, code, or invitation link (App Links + custom-scheme fallback; no Dynamic Links) | C; U-01 | Create, Join by code, Open invite token, Nearby list → `RoomUiState.room`, `code`, `inviteToken` | `createRoom` returns ID, code, and invite token; a code collision regenerates; a retry with the same request ID returns the same room (**Proposed**) | ANIQ shell for the demo route | AT-02 |
| ROOM-02 | Every first-time entrant within 100 m of the host; clear move-closer message | C; DR-10 | Request Join → `joinStatus`, reason text | Fixed coordinates at 99, 100, and 101 m: allow, allow (inclusive), `TOO_FAR` | ROOM-10 rules | AT-02; unit test (haversine boundaries) |
| ROOM-03 | Host approves individual requests and Accept All | C; U-20, U-26 | Host: pending list, Approve, Accept All → `pendingRequests` | Three pending; Accept All admits all three; a request arriving mid-command stays pending; a non-host gets `NOT_HOST` | — | AT-03 (supporting AT-27) |
| ROOM-04 | Approval Required, Anyone with the Link, Link Access Disabled | C; U-01 Decision required | Host: setting selector → `entryMode` | Matrix of setting × channel per the **Proposed** U-01 semantics, `TODO(U-01)`; disabled link gives `LINKS_DISABLED`; an old invite token is rejected | — | AT-03 |
| ROOM-05 | Verified membership persists; returning members skip proximity and approval | C; DR-01 | Leave, Rejoin → `participation` | Rejoin from 5 km succeeds; an unverified user gets `NOT_VERIFIED`; rejoin works with links disabled | — | AT-04 |
| ROOM-06 | Reconnect restores room info; verification never authorizes another room | C | Offline toggle → `connection`; restore list | Reconnect emits the current route version and active round; entering room B needs full checks | — | AT-04 |
| ROOM-07 | Backend-only discovery about 200 m; returns name, code, host name, never coordinates; index unreadable by clients | AD; U-13 | Nearby list → `List<NearbyRoom(name, code, hostName)>` | Rooms at 150 m and 250 m: only the first returned; an ended room or a stale host fix is excluded | — | AT-28 |
| ROOM-08 | Active or Ended; host ends, or 24 h inactivity ends; deletes all room data | AD; U-03, U-14 | Host: End Room; "+1 h" clock button → `roomStatus` | End deletes members, locations, route, rounds; the sweep keeps the room at 23 h 59 m and ends it at 24 h; location-only activity keeps it alive | — | AT-29 |
| ROOM-09 | No host transfer; host offline: room continues, timed rounds close, host actions wait, UI shows host offline | AD | Host offline toggle → `hostOnline` | Host offline: a timed round still finalizes; a member's `endVote` is rejected | VOTE fakes | AT-30 |
| ROOM-10 | Fixes ≤ 30 s old, accuracy ≤ 50 m, not mock, distance ≤ 100 m; otherwise retry; thresholds are constants | AD; C-02 | Fix editor (age, accuracy, mock) → reason | Boundaries at 30/31 s and 50/51 m; mock gives `LOCATION_MOCK`; host fix missing gives `HOST_LOCATION_UNAVAILABLE` | — | AT-31 (supporting AT-02); unit tests |
| ROOM-11 | Google Sign-In before any room or Co-Pilot action; stable uid | AD; DR-02 | Sign-in toggle → `currentUid` | Signed out: every room action gives `AUTH_REQUIRED`; Solo still works (ANIQ) | — | AT-32 (real only with Firebase Auth) |
| ROOM-12 | Leaver is Left: no reads of locations, route, rounds, SOS until rejoin; rejoin without checks | AD; ADR-07 | Leave → `RoomContext` flows stop for the leaver | A Left user's observe calls return a denied state; the leaver's location is removed; rejoin restores reads | — | AT-33 |

### 4.2 Live locations (LOC)

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| LOC-01 | Share coordinates and heading with the same room | C | "Publish fix" and "Auto-move members" → `observeLocations(roomId)` | Owner-only and Active-only; mock not written; latest-only (overwrite); the leaver's record is removed | ROOM-12 | AT-05 (supporting AT-27) |
| LOC-02 | Target about every 3-5 s under connected conditions | C; device gate; DR-09 | Interval setting (default about 4 s, **Proposed**) | The fake ticker publishes every 4 s of `FakeClock`; offline pauses, and reconnect publishes a fresh fix immediately | — | AT-05 (real interval needs a device; a local test only proves the logic) |
| LOC-03 | Show member positions so the group can spot separation | C; U-10; S1 | Member list: name, heading, age, "last updated" text → `MemberMarkerState` for ANIQ's map | Stop one member's updates: age grows and the stale label shows (threshold constant `TODO(U-10)`) | ANIQ draws the markers | AT-05; unit test (freshness) |

### 4.3 Proposals and voting (VOTE)

| ID | Behavior (summary) | Status | Demo controls → state / actions | Local fake scenario | Depends on | Verify |
| --- | --- | --- | --- | --- | --- | --- |
| VOTE-01 | Any member proposes; the proposer's accept counts as their vote; nothing applies yet | C; U-12 | Propose (place, change type) → `RoundSummary` | The member proposal opens with 1-0; the route version is unchanged; a retry doesn't duplicate | VOTE-10 route exists (U-28) | AT-06 |
| VOTE-02 | Freeze eligible IDs at open; equal votes | C | Eligible list shown | Snapshot = verified members with Active participation; later joins or leaves don't change it | ROOM | AT-07, AT-08 |
| VOTE-03 | Keep eligibility and votes after leaving or disconnecting; no duplicates; first vote final | C + AD; U-06 | Vote again, change vote → reason | The same choice again is a no-op; a different choice gives `VOTE_FINAL`; a Left voter keeps eligibility (`TODO(U-06)`) | ROOM | AT-08, AT-09, AT-34 |
| VOTE-04 | Members outside the frozen list are excluded until the next round | C | Act as newcomer → `iAmEligible = false` | The newcomer gets `NOT_ELIGIBLE` and is eligible in the next round | ROOM | AT-09 |
| VOTE-05 | Finite deadline; default 30 s; the proposer picks Timed/Free and 15-120 s | C + AD; Gate S5; U-02 | Mode toggle, duration buttons → `expiresAtMs`, countdown text | 14 s and 121 s give `INVALID_DURATION`; 15, 30, and 120 s accepted; changing the "device clock" has no effect | `FakeClock` | AT-10; unit tests |
| VOTE-06 | Free Control: only the host closes early (End Voting / DONE VOTE); the deadline still closes it | C; Gate S5 | Host End Voting → outcome | `endVote` on Timed gives `INVALID_MODE`; a member gives `NOT_HOST`; with no action, the deadline closes it | — | AT-10, AT-11 |
| VOTE-07 | Accept > Reject approves; Reject > Accept rejects; non-votes neutral; no quorum | C | Outcome text, e.g. "Approved 3-2, 3 did not vote" | Tallies 0-0, 1-1, 1-0, 0-1, and 3-2 with 3 absent | — | AT-07; unit tests (pure `tally`) |
| VOTE-08 | Tie or inconclusive: host approves or keeps; route kept until applied | C | Host Approve / Keep → `AWAITING_HOST` | Non-host gets `NOT_HOST`; a rejected round gets `NOT_AWAITING_HOST` | — | AT-12 |
| VOTE-09 | Approved updates destination, stops, route, ETA; rejection leaves the route; clear rejection not overridable | C | Route version shown | Double apply produces one new version; rejected leaves the version unchanged | Simulated route calculator | AT-07, AT-12, AT-13 |
| VOTE-10 | Host sets the first route without a vote; later changes use proposals | AD; U-25 | Host Set Initial Route (destination, stops, travel mode) | A member gets `NOT_HOST`; a second call gets `ROUTE_ALREADY_SET`; no host fix gives `HOST_LOCATION_UNAVAILABLE` | — | AT-34 |
| VOTE-11 | One active round (Open or Awaiting Host); others get busy with the current round | AD; ADR-11 | Second Propose → reason + current round ID | Parallel proposals give one round and `ROUND_BUSY`; the slot is released on Rejected, Kept, Applied, or Apply Failed | — | AT-34 |
| VOTE-12 | Awaiting Host expires after 2 min to Kept | AD; Gate S5 | "+2 min" clock → Kept | A late host decision gets `NOT_AWAITING_HOST`; the slot is released | `FakeClock` | AT-34 |
| VOTE-13 | Approved → Applying → Applied or Apply Failed (previous route kept, automatic and host retry, no new vote) | AD | Host Retry → `applyStatus` | Calculator fails, then succeeds on retry; another round applied in between gives `ROUTE_OBSOLETE` | — | AT-35 |

---

## 5. Project and file structure

### 5.1 Inspect first

At the time of writing, no application code existed. Before proposing files, the AI must inspect the actual checkout:

- Look for the Android project, its package name, and `core/model/SharedContracts.kt`.
- Look for any existing ViewModel factory or DI pattern, and for existing tests.

If code exists, **follow its structure** over the proposal below.

### 5.2 Common Android shell

**ANIQ creates and maintains the one shared shell**: project, `MainActivity`, navigation graph, theme, and a debug Demo launcher. Pull it from the shared repository and add your feature inside it. If the shell isn't available when you start, you may build in a private scratch project for testing, but push only your feature folders and tests. Never push a competing app foundation.

### 5.3 Proposed files (Proposed; `<pkg>` = the shell's package)

| Path (under `app/src/main/java/<pkg>/` unless noted) | Purpose | Owner |
| --- | --- | --- |
| `core/model/SharedContracts.kt` | Cross-member models and interfaces ([Section 6.2](#62-proposed-sharedcontractskt-keep-byte-identical)) | Shared, byte-identical |
| `data/fake/FakeClock.kt` | Controllable time (create only if none exists) | Shared helper |
| `data/room/RoomRepository.kt` | Room commands interface (create, discover, requestJoin, approve, acceptAll, settings, leave, rejoin, end) | AH SENG |
| `data/room/RoomRules.kt` | Pure: freshness, accuracy, mock, haversine distance, constants `MAX_FIX_AGE_SEC = 30`, `MAX_ACCURACY_M = 50`, `MAX_JOIN_DISTANCE_M = 100`, `DISCOVERY_RADIUS_M = 200` (Stack §8) | AH SENG |
| `data/room/FakeRoomBackend.kt` | In-memory backend simulation; implements `RoomRepository` and `RoomContext`; `actAs`, `failNext`, `latencyMs`, `offline`, `reset` | AH SENG |
| `data/room/RoomFixtures.kt` | Demo users (`host`, `m1`, `m2`, `newcomer`), positions, rooms | AH SENG (others reuse after merge) |
| `data/location/LocationRepository.kt`, `FakeLocationSource.kt` | Publish own fix and observe locations; fake ticker | AH SENG |
| `data/vote/VoteRepository.kt` | Route and voting commands interface (setInitialRoute, startVote, castVote, endVote, resolveInconclusiveVote, retryRouteApply) | AH SENG |
| `data/vote/Tally.kt` | Pure most-votes-wins tally | AH SENG |
| `data/vote/FakeVoteBackend.kt` | Rounds, frozen list, deadlines, lazy finalization, slot, expiry, simulated route calculator, versioned publish; implements `VoteRepository` and `VotingGateway` | AH SENG |
| `feature/room/RoomViewModel.kt`, `RoomUiState.kt`, `RoomDemoScreen.kt` | Draft room screen (**replaceable by ANIQ**) | AH SENG (logic) / ANIQ (final UI) |
| `feature/voting/VotingViewModel.kt`, `VotingUiState.kt`, `VotingDemoScreen.kt` | Draft voting screen (**replaceable**) | AH SENG / ANIQ |
| `feature/room/LocationDemoPanel.kt` | Draft member list with ages (**replaceable**; final markers go on ANIQ's map) | AH SENG / ANIQ |
| `app/src/test/java/<pkg>/…` | `RoomRulesTest`, `FakeRoomBackendTest`, `TallyTest`, `FakeVoteBackendTest`, `LocationFreshnessTest` | AH SENG |

Fakes live in the main source set so the debug demo can use them. Mark them demo-only; they are replaced by Firebase-backed repositories later. Don't create empty layers, and don't duplicate shared models.

How fakes are injected (no DI framework, Stack §4): ViewModels take the repository interfaces in their constructor. Your demo entry composable builds one `FakeRoomBackend`, `FakeVoteBackend`, and `FakeClock`, and passes them to the ViewModels, using the lifecycle `viewModel { … }` initializer if available, otherwise a `ViewModelProvider.Factory`. The same fake instances can serve as `RoomContext` and `VotingGateway` for other features' demos after the merge.

### 5.4 Shared files that need coordinated edits

| File | Rule |
| --- | --- |
| Gradle files, `libs.versions.toml` | ANIQ owns them. Add a dependency only if a requirement needs it, in a separate small commit noted in the handoff. Your fakes need no new dependency; `kotlinx-coroutines-test` for ViewModel tests is a test-only addition, so check whether it is already present. |
| `AndroidManifest.xml` | ANIQ owns it. The location permission and foreground service type come later with `TripLocationService`; describe the needs in your handoff. |
| `MainActivity.kt`, navigation graph, `DemoLauncherScreen.kt` | ANIQ owns them. Add only your one demo route line, in a separate commit. |
| `ui/theme/*`, `ui/components/*` | ANIQ owns them. Don't restyle. |
| `core/model/SharedContracts.kt` | Byte-identical. Changes need team agreement and an update to all four guides. |

---

## 6. Shared contracts and dependencies

### 6.1 Who provides and consumes what

| Contract (Proposed) | Provider | Consumers | Backed in production by |
| --- | --- | --- | --- |
| `RoomContext`: current uid, members and roles, latest locations, canonical route | **AH SENG** | ANIQ (convoy map, recovery), KHAI (SOS identity, sender location, host check), DANISH (host check) | Firebase Auth, RTDB listeners on `participants`, `locations`, `route` |
| `VotingGateway`: active round, AI submission, cast vote | **AH SENG** | ANIQ (AI-04, AI-05, AI-07) | `startVote(source = ai / recommendationRef)`, `castVote` |
| Room and vote repositories (full command sets) | **AH SENG** | Your own ViewModels; ANIQ's final UI | `rooms`, `voting` Cloud Functions |
| `PersonalNavigator` | ANIQ | KHAI, ANIQ | Navigation SDK. **You never** expose a client route write. |
| Speaking exceptions on round open/close (VOICE-04) | DANISH (voice handlers) | — | **Backend hook** in `startVote` / finalization (`04` §5). No Android coupling is needed locally. |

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

Notes for you as the provider:

- `RoomContext` is the **read-only** face of your room and location fakes. Your full `RoomRepository` and `VoteRepository` hold the commands. For a Left user, the observe flows must not leak live data (ROOM-12).
- `submitAiRecommendation` must open a round with **zero** votes (AI-07). Busy returns `Rejected("ROUND_BUSY", currentRoundId)`. A repeat for the same `recommendationId` returns the existing round, giving exactly-once behavior (AI-05).
- Keep the field names aligned with `03`. If you need a field that isn't here, propose the change to the team instead of creating a second model.

### 6.3 Cross-member rules you must respect

- ANIQ's navigation renders your route. Only your backend path (`setInitialRoute`, apply core) creates route versions. No client API may write the route (NAV-04).
- AI proposals use **your** ordinary voting. There is no separate AI vote process, and AI rounds can tie 0-0, which goes to host fallback (AI-07).
- KHAI reads your members (host role, sender name) and locations (the sender's live position). Leaving the room must **not** touch SOS records (SOS-10). That's KHAI's data, but your `leaveRoom` must not delete it.
- DANISH reads the host role from your members to gate music and voice host controls.
- Co-Pilot (ANIQ) is a separate session that never uses room membership (CP-06). Don't add room checks to it.

### 6.4 If a consumer needs your contract before you've pushed

Push `SharedContracts.kt` plus a working `FakeRoomBackend` / `FakeVoteBackend` early, even before every requirement is done. Until then, consumers write their own small stand-in fakes against the interfaces in Section 6.2.

---

## 7. Local demo and fake behavior

Data flow: a draft screen sends an action to the ViewModel. The ViewModel calls the repository interface, and the fake backend applies the rules and updates its `StateFlow`s. The ViewModel maps those into a `UiState`. Rules (proximity, tally, deadlines) live in `RoomRules.kt`, `Tally.kt`, and the fakes, **never in composables**.

Every fake has these simulation controls (Proposed):

- `actAs(uid)` to switch identities.
- `failNext` to force a rejection reason.
- `latencyMs` to show "Sending…".
- `offline` to simulate disconnection.
- `reset()` to restore the fixture.

All fakes share one `FakeClock` with "+10 s", "+2 min", and "+1 h" buttons. Label the demo **LOCAL SIMULATION: not real Firebase**.

| Feature | Fixture | Repeatable demo script | Reset |
| --- | --- | --- | --- |
| Rooms | Users `host`, `m1`, `m2`, `newcomer`; host at a fixed point; entrant positions at 50 m, 99 m, 100 m, 101 m, 5 km | Sign out and try Create: `AUTH_REQUIRED`. Sign in as host and create: code and invite token shown. As m1 at 99 m with Approval Required: pending; host approves. As m2 at 101 m: `TOO_FAR` with move-closer text. Fix 31 s old: `LOCATION_STALE`. Mock: `LOCATION_MOCK`. Disable links, then join by invite: `LINKS_DISABLED`. m1 leaves: reads denied. m1 rejoins from 5 km: allowed. Host offline: "Host offline" shown. Advance 24 h with no activity: room ended and data deleted | `reset()` |
| Live locations | 3 members on a short path | Auto-move: positions update every 4 s (fake clock). Stop m2: age grows, stale label. Act as m1, publish a mock fix: not written. m1 leaves: m1's record removed | `reset()` |
| Voting | Room with route v1; 8 eligible voters | Host sets the initial route (a second attempt gives `ROUTE_ALREADY_SET`). m1 proposes "add stop", Timed 30 s: 1-0. A second proposal: `ROUND_BUSY`. Votes 3 accept / 2 reject / 3 silent, +30 s: Approved, then Applied v2. Duplicate vote: no-op; changed vote: `VOTE_FINAL`; newcomer: `NOT_ELIGIBLE`. A tie, then +2 min: Kept. Free Control: member End Voting gives `NOT_HOST`, host closes. Route calculator set to fail: Apply Failed, host Retry gives Applied once; with another round applied between them, the retry gives `ROUTE_OBSOLETE` | `reset()` |

A local fake does **not** prove real authentication, Security Rules, cross-device consistency, deadline delivery, or GPS behavior.

---

## 8. Step-by-step coding workflow

Work on one requirement or one thin end-to-end slice at a time. Recommended order:

1. ROOM-10 and ROOM-02 rules.
2. Room fake (ROOM-01, 03, 04, 05, 06, 11, 12).
3. ROOM-07, ROOM-08, ROOM-09.
4. LOC.
5. Tally (VOTE-07).
6. Vote fake (VOTE-01 to 06, 10, 11).
7. VOTE-08, 09, 12, 13.

| Step | What to do | Why | How to run | Observable result |
| --- | --- | --- | --- | --- |
| 1 | Pick the slice and write its acceptance checks from the requirement file and AT IDs | Defines "done" | — | A checklist in the chat |
| 2 | Inspect the repo: Git status, packages, `SharedContracts.kt` | Reuse; avoid conflicts | `git status` | A list of files to touch |
| 3 | Write the pure rule (`RoomRules`, `Tally`) and its tests | The core business logic | `.\gradlew.bat testDebugUnitTest` (Windows) or `./gradlew testDebugUnitTest` | Boundary tests pass (99/100/101 m, 30/31 s, 3-2 with 3 absent) |
| 4 | Write the fake backend with role, failure, and idempotency cases | Simulates the trusted backend | Unit tests | Reasons match `04` |
| 5 | Write the ViewModel and `UiState`, keeping pending and confirmed distinct | A reusable state contract for ANIQ | ViewModel tests (`kotlinx-coroutines-test` if present) | Expected state transitions |
| 6 | Build the draft demo screen and add a demo launcher line | Manual exercise | `.\gradlew.bat installDebug` | The script in Section 7 works |
| 7 | Review the diff, remove unused code, record the results | Clean handoff | `git diff` | Results table filled in |
| 8 | Push and hand off | Team combination | Git | Branch URL recorded |

### Reusable prompts for AH SENG

1. **Start a feature:**

   ```text
   I'm AH SENG. I want to work on <feature or IDs>. Run the document preflight, summarize the behavior, success checks and open decisions, then propose the smallest plan.
   ```

2. **Implement one requirement:**

   ```text
   Implement <ID> only. Inspect the existing code first, write the pure rule and its boundary tests, then the fake backend, ViewModel and a draft demo control. Show the commands you ran and their output.
   ```

3. **Debug:**

   ```text
   This fails: <paste build log or test output>. Find the root cause, fix it once in the shared code, and rerun the failing check.
   ```

4. **Review:**

   ```text
   Review my change against <IDs>: tally and deadline correctness, frozen list, idempotency, role checks, reason codes, no client-side authority, unused code, and anything claimed as validated that is only simulated.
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

- `RoomRulesTest`: distance boundaries at 99/100/101 m with fixed coordinates (100 m is allowed; inclusive); age boundaries at 30/31 s; accuracy at 50/51 m; mock rejected; host fix missing.
- `FakeRoomBackendTest`: signed-out rejection; approval flow; Accept All with three pending; non-host denied; the entry-setting matrix (`TODO(U-01)`); verified rejoin from far away; room B needs full checks; Left user denied reads; end room deletes data; 24 h sweep boundary; host offline.
- `TallyTest`: 0-0, 1-1, 1-0, 0-1, and 3-2 with 3 absent (approved).
- `FakeVoteBackendTest`: proposer vote counted once; frozen list unchanged by joins and leaves; `VOTE_FINAL`; `NOT_ELIGIBLE`; duration bounds 14/15/120/121; Free Control host-only close; timed `endVote` gives `INVALID_MODE`; one active round; Awaiting Host expires at 2 min; apply failure keeps the version; a retry applies once; `ROUTE_OBSOLETE`; AI submission opens 0-0 and is exactly-once.
- `LocationFreshnessTest`: age computed from the fake server time; stale label past the threshold constant.

Record results like this:

| Check | Command or steps | Observed result | Date |
| --- | --- | --- | --- |
| Unit tests | `.\gradlew.bat testDebugUnitTest` | paste the real summary | |

**Ready for handoff** means:

- The selected functions work in the demo.
- The relevant tests pass with recorded output.
- The role and failure cases are shown.
- Open decisions are visible as `TODO(<ID>)`.
- ANIQ can consume your `UiState`, actions, `RoomContext`, and `VotingGateway`.

A functional draft UI is enough; styling is ANIQ's later job. **Integration complete** is separate: Cloud Functions, Rules tests, S1 and S5, and multi-device ATs. If a check cannot run, state the blocker and what remains.

---

## 10. Handoff, GitHub push, and later integration

### 10.1 Publishing your work to the shared repository

The repository is [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus), and everyone is already a collaborator. The AI guides AH SENG through these steps, using the **observed** remote, branch, and paths:

1. **Inspect.** Run `git status`, `git remote -v`, `git branch -a`, and `git remote show origin` (this shows the default branch; don't assume its name). If there is no checkout, clone it with `git clone https://github.com/aniqmustazar/JalanTerus.git`. Confirm the remote, and keep any uncommitted work (commit it or stash it first).
2. **Branch.** Use the team's existing workflow. If none is documented, propose `ahseng/<feature-slug>` (for example `ahseng/voting`), created from the latest default branch (`git fetch origin` then `git switch -c ahseng/voting origin/<default>`). ANIQ combines branches later. There is no mandatory pull-request policy unless the team adopts one.
3. **Stage deliberately.** Stage the source, tests, fixtures, demo harness, and setup notes needed to reproduce the feature: `git add <exact paths>`. Exclude `build/`, `.gradle/`, `.idea/`, `local.properties`, keystores, credentials, and unrelated changes. Put the one demo-launcher line in its own commit.
4. **Review, commit, push.** Review with `git diff --staged`, commit with `git commit -m "<IDs>: <summary>"`, then push with `git push -u origin <branch>`. Run these in a terminal at the repository root. If you hit an authentication, build, or push error, paste it and the AI helps fix the actual cause. **Never force-push**, and never overwrite teammates' work.
5. **Record.** Note the branch, commit (`git log -1 --oneline`), and the repository or PR link, plus test results and demo steps. A push is **not** a merge. If the AI cannot run Git, it gives the commands and checks your pasted output instead of claiming success.

### 10.2 Handoff template

```markdown
## Handoff: AH SENG — <feature> (<IDs>)
- Branch / commit / link: <branch> / <hash> / <URL>  (pushed: yes/no; merged: no)
- Changed files: <feature, data, tests, shared files>
- Demo steps: <launcher entry> → <script> → expected results
- Shared contracts: RoomContext / VotingGateway implemented by <classes>; SharedContracts.kt unchanged / proposed change + reason
- Verification: <command> → <observed output>; manual checks: <list>
- Known limitations: LOCAL SIMULATION (no Firebase Auth, Rules, Cloud Tasks, Routes API)
- Open decisions: <e.g. U-01, U-06, U-10, U-20, U-28>
- Dependencies: <e.g. ANIQ shell commit>
- Remaining integration: Cloud Functions rooms/voting/maintenance, Rules, S1, S5, TripLocationService, device ATs
- For ANIQ (final UI): UiState classes <list>, actions <list>, reason codes shown, draft screens to replace <list>, states needing visuals (pending, Closing…, Waiting for host, host offline, stale)
```

### 10.3 How Firebase and providers connect later (not in the local phase)

- **Rooms:** move the `RoomRules` and fake logic into TypeScript `functions/src/rooms.ts` plus `lib/geo.ts`: `createRoom`, `findNearbyRooms` (geofire-common), `requestJoin` (host fix read from `locations/{hostUid}`), `approveJoin`, `acceptAll`, `updateRoomSettings`, `leaveRoom`, `rejoinRoom`, `endRoom` (two-phase, ADR-08), and the scheduled `sweepExpiredRooms`. Add Firebase Auth with Google Sign-In through Credential Manager, App Links with `assetlinks.json` on Firebase Hosting, and Rules per `04` §12 (active-member reads, backend-only writes, `roomCodes` and `discoveryIndex` deny-all).
- **Live locations:** `TripLocationService` (Fused Location Provider plus the location foreground service type) writes `rooms/{r}/locations/{uid}` directly. Rules validate the owner, Active status, fields, `ts == now`, and `mock == false`. Add `onDisconnect` presence. There is no function per update. Measure the interval and battery on stock Android plus one Xiaomi, Oppo, or Vivo phone (DR-09).
- **Voting:** add `functions/src/voting.ts` plus `lib/tally.ts`, using RTDB transactions on the round node (ADR-10) and the `activeRoundId` slot. Add Cloud Tasks `finalizeVote`, `expireAwaitingHost`, and the route-apply retry (S5), lazy finalization, and Routes API `computeRoutes` with the Maps server key in Secret Manager (S1). Write `node:test` business-rule tests and `@firebase/rules-unit-testing` tests (votes, rounds, and route are not client-writable; AT-27).
- Swapping `FakeRoomBackend` for a Firebase repository does **not** by itself implement the trusted rules. The backend handlers and Security Rules must enforce them.

---

## Appendix: open decisions and gates for your features

| ID | Topic | Status | Affects |
| --- | --- | --- | --- |
| S1 | Route computation and token | Feasibility gate | VOTE-09, VOTE-10, VOTE-13 |
| S5 | Cloud Tasks finalizer timing and duplicates | Feasibility gate | VOTE-05, VOTE-06, VOTE-12, VOTE-13 |
| DR-01 | Host removal of a verified member | Decision required | ROOM-05, ROOM-06 |
| DR-02 | Identity recovery | Decision required | ROOM-11 |
| DR-05 | Rate limits for code lookup and discovery | Decision required | ROOM-01, ROOM-07 |
| DR-09 | Capacity and battery targets | Decision required | LOC-02 |
| DR-10 | Spoofing accepted as a limit | Decision required | ROOM-02, ROOM-10 |
| C-02 | PRD §13 vs ROOM-10 thresholds | Resolved in favor of ROOM-10, owner to confirm | ROOM-10 |
| U-01 | Entry-channel semantics | Decision required | ROOM-01, ROOM-04 |
| U-02 | Voice commands for duration and DONE VOTE | Decision required | VOTE-05, VOTE-06 |
| U-03 | Inactivity detection | Proposed | ROOM-08 |
| U-06 | Left voter can vote without rejoining? | Proposed | VOTE-03 |
| U-07 | Visibility of individual votes | Decision required | VOTE |
| U-10 | Stale-location threshold | TBD | LOC-03 |
| U-12 | Change types | Proposed | VOTE-01 |
| U-13 | Discovery with stale host fix | Proposed | ROOM-07 |
| U-14 | Room-ended UX | Proposed | ROOM-08 |
| U-16 | When sharing runs; pause control | Decision required | LOC-01 |
| U-20 | Decline or expire pending requests | Decision required | ROOM-03 |
| U-24, U-25 | Route origin when host fix is old; travel-mode choice | Proposed | VOTE-10, VOTE-13 |
| U-26 | Proximity re-check at approval | Proposed | ROOM-03 |
| U-28 | Proposals before an initial route | Proposed | VOTE-01, VOTE-10 |
