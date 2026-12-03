# 09 — Decisions and open questions

Back to [README](README.md). Sources: [PRD §16](../JalanTerus-PRD.md), [Stack §14](../Stack.md), plus gaps found while writing this package. Nothing in this register is owner-approved unless it links to a PRD adopted default. "Owner" means the product owner unless stated; "Eng" means the engineering lead.

## Open decisions from PRD 16 and Stack 14

| ID | Issue | Source | Status | Consequence if undecided | Recommended option(s) | Evidence needed | Decision owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| DR-01 | Host-initiated removal of a verified member | PRD §16 D-01; Stack §14 | Decision required | No way to remove a disruptive member; verified membership persists until room end | (a) No removal in v1 (current behaviour); (b) host `removeMember` that deletes verification and participation, with rejoin requiring a fresh first join | Usability sessions; abuse scenarios | Owner | M1 (ROOM-05/06 completeness) |
| DR-02 | Identity recovery if a Google account is lost | PRD §16 D-01, §9; Stack §14 | Decision required | Lost account loses all verified memberships | (a) Accept: user re-joins as new user with first-join checks; (b) support-assisted re-link (heavier) | Owner policy | Owner | Public release |
| DR-03 | Minimum Android version | PRD §16 D-02; Stack §14 | Decision required | Build config cannot be finalized | Highest minimum among selected SDKs (Navigation, Places, Firebase BoM, LiveKit if used, Code Scanner) | Each SDK's current setup page | Eng | M0/M1 |
| DR-04 | Acceptance of per-device route deviation after S1 | PRD §16 D-02, NAV-05; Stack §14 | Decision required (after S1) | NAV-05 cannot be declared accepted; AT-40 deviation criterion undefined | Accept "same destination and stops; paths may differ" if S1 shows deviation | S1 results on two devices | Owner | M1 |
| DR-05 | Rate limits for room-code lookup and discovery | PRD §16 D-03; Stack §14 | Decision required | Code enumeration and discovery scanning unthrottled (T-19) | Per-uid limits on `requestJoin`-by-code and `findNearbyRooms`; values **TBD** after pilot | Expected usage; abuse tests | Owner + Eng | M1 |
| DR-06 | Product acceptance of MUSIC-06 Spotify fallback | PRD §16 D-06, MUSIC-06; Stack §14 | Decision required (after S3) | MUSIC-03/05/06 cannot be declared complete | Accept MUSIC-06 for tested account types, or label "member listening not validated" | S3 results | Owner | M4 |
| DR-07 | ILMU model, speech access, languages, audio formats | PRD §16 D-07; Stack §14 | Decision required (after S2) | AI-01/03/08 incomplete; STT input conversion unknown | Choose model meeting category-first and structured-output needs in English and Malay; record formats | S2 results | Owner + Eng | M4 (spike M0) |
| DR-08 | Analytics retention (and analytics tool) | PRD §9, §16 D-10; Stack §14 | Decision required | Telemetry cannot ship to production | Aggregate events only (see [06](06-reliability-performance-and-observability.md)); retention period **TBD** | Privacy review | Owner | Public release |
| DR-09 | Measured capacity and battery targets | PRD §11.1, §16 D-10; Stack §14 | Decision required (after prototype) | Sizing stays assumption; no battery guarantee | Measure on device matrix during M1/M5 | Prototype measurements | Owner + Eng | M5 / release |
| DR-10 | Location spoofing accepted as documented limit | Stack §14; PRD §11 | Decision required | Proximity rule's strength undefined in release notes | Accept as documented limit with mock-flag rejection; optionally add Play Integrity | Threat review | Owner | M1 |

## Conflicts between sources

| ID | Conflict | Source A | Source B | Status | Recommendation |
| --- | --- | --- | --- | --- | --- |
| C-01 | Voice/RTC provider | PRD §10 table: "Provider selection remains open" | Stack §2, §9.3: recommends LiveKit Cloud + Android SDK | Decision required (Owner) | Treat LiveKit as **Proposed**; owner confirms when Walkie-Talkie is scheduled. VOICE requirement files use LiveKit as the proposed provider. |
| C-02 | First-join thresholds described as undecided | PRD §13 first row: "Accuracy and freshness thresholds require a decision" | PRD ROOM-10 and §16 D-03: 30 s / 50 m adopted; Stack §8 constants | Resolved in favour of ROOM-10 (later, explicit adopted default) — owner to confirm | Update PRD §13 wording in next revision; this package uses 30 s / 50 m / 100 m. |
| C-03 | Route token use for members away from the origin | PRD §10 navigation gate: "A route token is computed from one origin; members elsewhere are rerouted onto it" | Stack §8: "A device may use the stored route token only when it is near the route's origin; otherwise it navigates to the same waypoints without the token" | Decision required (after S1) | Follow Stack until S1 shows token behaviour for distant devices; record result and align both documents. |

## Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-01 | Entry-channel semantics: which channels (discovery, code, link) need host approval under each setting; how link entry is distinguished from code entry; who may share the link | ROOM-04, ROOM-01 | Decision required | Link Access Disabled could be bypassed by typing a code embedded in the link; approval behaviour per channel ambiguous | Link carries a separate backend-validated invite token ([ADR-02](#proposed-architecture-decisions)). Approval Required: all channels need approval. Anyone with the Link: no approval for any channel. Link Access Disabled: link rejected; code and discovery need approval. Any active member may share the link. | Owner confirmation | Owner | M1 |
| U-02 | Voice command recognition for voting, duration selection, and host End Voting | VOTE-05 ("through voice"), AT-11, UX-01 | Decision required | Voice paths for voting cannot be built; buttons still work | Deterministic command grammar (accept, reject, duration N seconds, end voting) over STT: ILMU STT via backend (S2) or Android on-device recognizer; buttons always present | S2 results; latency on device | Owner + Eng | M2 |
| U-03 | Room inactivity detection without per-write functions | ROOM-08; Stack §6 (`lastActivityAt`, no function per location write) | Proposed | Rooms with only location activity could be ended early if sweep reads only `lastActivityAt` | Sweep computes latest of `meta/lastActivityAt`, newest `locations/*/ts`, newest `presence/*/lastChanged` | Emulator test | Eng | M1 |
| U-04 | Co-Pilot session retention and abandoned-session cleanup | Not in PRD §9 or Stack | Decision required | Ended or abandoned sessions persist indefinitely | Delete session data at `endCopilot`; sweep sessions with no activity for a period (**TBD**) | Owner policy | Owner | M3 |
| U-05 | Can an SOS sender with Left participation still resolve own SOS? | SOS-05, SOS-10 vs ROOM-12 | Decision required | Sender who left cannot read the incident; resolution path unclear | Sender rejoins (no checks, ROOM-05) then ends; host can always end with confirmation | Owner confirmation | Owner | M3 |
| U-06 | Can a frozen-list voter with Left participation vote without rejoining? | VOTE-03 vs ROOM-12 | Proposed | Ambiguous authorization for `castVote` | Backend checks frozen list + verified membership; client must rejoin to read the round, so in practice rejoins first | Owner confirmation | Owner | M2 |
| U-07 | Visibility of individual votes | Stack §6 rules (votes readable by active members); PRD silent | Decision required | Privacy expectation unclear | Follow Stack (readable) for v1, or restrict reads to tally only | Owner preference | Owner | M2 |
| U-08 | SOS emergency type list | SOS-01 | Decision required | Type selector cannot be finalized | Short fixed list (values **TBD** by owner) plus "Other" | Owner | Owner | M3 |
| U-09 | Push notification on SOS resolution | SOS-06, SOS-08 | Proposed | Members with app closed learn resolution only on next open | v1: RTDB status only; notification opens current state | Owner confirmation | Owner | M3 |
| U-10 | Stale-location display threshold | LOC-03, PRD §11 | TBD | "Last updated" state lacks a cut-off | Measure update gaps in M1; choose threshold from data | Device measurements | Eng | M1 |
| U-11 | AI session lifecycle and concurrency (when a session ends; one active per room?) | AI-02..06, VOICE-04 | Proposed | Voice exceptions cannot be restored; overlapping sessions | One active AI session per room; `closeAssistantSession` command; session also closes when room ends | Owner confirmation | Owner | M4 |
| U-12 | Proposal change types | VOTE-01 ("destination or stop change") | Proposed | Contract for `change` incomplete | `setDestination`, `addStop`, `removeStop`; reorder **TBD** | Owner confirmation | Owner | M2 |
| U-13 | Discovery when host's live fix is stale or inaccurate | ROOM-07, Stack §6 | Proposed | Discovery may show a room whose join would fail | Exclude such rooms from results | — | Eng | M1 |
| U-14 | Room-ended UX after data deletion | ROOM-08, PRD §13 | Proposed | Backend cannot distinguish ended from never-existed | No tombstone; clients see `status = ended` then deletion; later lookups return "ended or not available" | Owner confirmation | Owner | M1 |
| U-15 | Signed URL lifetime and audio format for AI speech | AI-08 | TBD | Playback contract incomplete | Short lifetime (value **TBD**); format from S2 | S2 | Eng | M4 |
| U-16 | When location sharing runs and whether a member can pause it | LOC-01, PRD §11 | Decision required | Foreground-service lifecycle and privacy controls unclear | Runs while user has Active participation in a room; stops on leave or room end; pause control **TBD** | Owner preference | Owner | M1 |
| U-17 | Co-Pilot proposal decline and supersede semantics | CP-04, UX-04 | Proposed | Driver lacks explicit Reject; multiple pending proposals | `approveCopilotChange` takes `approve` or `decline`; a new proposal supersedes an older pending one | Owner confirmation | Owner | M3 |
| U-18 | Whether the shared ETA refreshes after apply | NAV-02 | Proposed | Shared ETA may become stale on long trips | Shared ETA computed at apply; each device also shows its own Navigation SDK ETA | Owner confirmation | Owner | M1 |
| U-19 | How mock-location detections are "reported to the backend" | Stack §8 | Proposed | Telemetry undefined | `requestJoin` carries `isMock`; aggregate count in telemetry without coordinates | — | Eng | M1 |
| U-20 | Declining or expiring pending join requests | ROOM-03 | Decision required | Pending requests can accumulate; host cannot refuse explicitly | Host Decline action (new command) and/or expiry after a period (**TBD**) | Owner | Owner | M1 |
| U-21 | How the driver obtains a reissued Co-Pilot join token when the token path is client-unreadable | CP-07; Stack §10, §6 | Proposed | Driver cannot display the new QR | New command `getCopilotJoinToken` (driver only) | — | Eng | M3 |
| U-22 | RTDB backups vs deletion at room end | ROOM-08, PRD §9 | Decision required if backups are proposed | Backups would retain deleted room data | No automated RTDB backups in v1, or bounded retention accepted by owner | Owner | Owner | Release |
| U-23 | Whether Use My Own Route includes the remaining shared stops | NAV-03 ("leads to the convoy destination") | Decision required | Recovery guidance may skip agreed stops or contradict member expectations | Destination only, per PRD wording; offer "include stops" if owner prefers | Usability sessions | Owner | M1 |
| U-24 | Route origin when the host has no recent valid fix (for example host offline) | NAV-05 ("host's latest valid location"), ROOM-09 | Proposed | Approved changes could fail to apply while the host is offline | Use the host's most recent stored fix and record its age; origin affects only display polyline and ETA | S1 results | Owner + Eng | M1 |
| U-25 | Where convoy travel mode (car or two-wheeler) is chosen and whether it can change | NAV-05 | Proposed | Route builder lacks an authoritative mode | Host chooses at `setInitialRoute`; fixed for the room in v1 | Owner confirmation | Owner | M1 |
| U-26 | Whether proximity is re-validated when the host approves a pending request | ROOM-03, ROOM-02 | Proposed | An entrant who walked away before approval could still join | No re-check: proximity validated at request time | Owner confirmation | Owner | M1 |
| U-27 | Mode and duration for AI-sourced rounds | AI-05, VOTE-05 | Proposed | Unclear who chooses Timed/Free Control for AI proposals | Default Timed 30 s unless the member submitting a pending recommendation chooses otherwise | Owner confirmation | Owner | M4 |
| U-28 | Proposals before an initial route exists | VOTE-10, VOTE-01 | Proposed | Ambiguous `startVote` behaviour with no route | Refuse with `failed-precondition` until the host sets the initial route | — | Eng | M2 |
| U-29 | How members request speaking access during Mute All, and whether the host can grant individual members | VOICE-03 | Decision required | Request path and per-member grants cannot be built | v1: host lifts Mute All globally; in-app request button and per-member grant only if owner wants them | Owner | Owner | M5 |
| U-30 | Text entry in host setup flows (room name, initial destination search) | UX-04, PRD §11 driver safety | Proposed | Host setup might require typing | Default room name; voice and recent-place search; typing allowed but not required at the meeting point | Owner confirmation | Owner | M1 |

## Proposed architecture decisions

These are engineering proposals made by this package. They are not owner-approved and can change without reopening product rules, provided requirement behaviour is preserved.

| ID | Decision | Rationale | Affected |
| --- | --- | --- | --- |
| ADR-01 | Deploy handlers grouped by domain (rooms, voting incl. task handlers, copilot, assistant, sos, voice, maintenance), not one function per command | Stack §5 guidance; fewer cold starts and deployments | All |
| ADR-02 | Invitation links carry a random invite token mapped in backend-only `roomInvites/{token}`; disabling links deletes the mapping | Lets Link Access Disabled stop link entry without disabling code entry (U-01) | ROOM-01, ROOM-04 |
| ADR-03 | Location and presence records use the RTDB server timestamp for `ts`/`lastChanged`, validated by Rules (`== now`) | Freshness checks independent of device clocks | LOC-01, ROOM-10 |
| ADR-04 | `sweepExpiredRooms` enumerates Active rooms via `discoveryIndex` keys (one per Active room) | Avoids reading the whole `rooms/` tree; reuses an existing backend-only index | ROOM-07, ROOM-08 |
| ADR-05 | Voice speaking exceptions are a set `voice/exceptions/{sessionKey}`; effective permission = enabled AND (NOT muteAll OR exceptions non-empty) | Overlapping voting/AI sessions restore restrictions only when the last ends (PRD §8) | VOICE-03, VOICE-04 |
| ADR-06 | Separate Firebase projects for dev, staging, prod plus local emulator | Isolation of data, keys, quotas | Deployment |
| ADR-07 | `leaveRoom` deletes the leaver's `locations/{uid}` and `presence/{uid}` | Privacy; a left member should not appear live on others' maps | ROOM-12, LOC-01 |
| ADR-08 | `endRoom` and sweep are two-phase: set `status = ended`, then idempotent multi-path delete of room data, indexes, `userRooms` entries, and the Storage folder | Clients observe the end before data disappears; partial failures are resumable | ROOM-08 |
| ADR-09 | Votes, SOS responses, join requests, and verified memberships keyed by `uid` | Natural idempotency on retry (Stack §6) | VOTE-03, SOS-02, ROOM-03 |
| ADR-10 | `castVote` and finalization both transact on `rooms/{r}/rounds/{roundId}` | Serializes votes against closure without cross-path transactions | VOTE-02, VOTE-03, VOTE-07 |
| ADR-11 | `startVote` writes the round record first, then claims `meta/activeRoundId`; a failed claim deletes the unclaimed record | A crash can never leave `activeRoundId` pointing at a missing round; orphan records are unreferenced and harmless | VOTE-01, VOTE-11 |

## Settled decisions (PRD adopted defaults)

| PRD ID | Settled default | Requirement files |
| --- | --- | --- |
| D-01 | Google Sign-In; host ends room or 24 h inactivity; no host transfer | [ROOM-11](requirements/Convoy%20room%20entry%20and%20membership/ROOM-11.md), [ROOM-08](requirements/Convoy%20room%20entry%20and%20membership/ROOM-08.md), [ROOM-09](requirements/Convoy%20room%20entry%20and%20membership/ROOM-09.md) |
| D-02 | Google Navigation SDK; canonical route per NAV-05; car and motorcycle; Malaysia first | [NAV-05](requirements/Navigation/NAV-05.md) |
| D-03 | 30 s / 50 m fixes, mock rejection; backend-only discovery about 200 m; code and link valid while Active and links enabled | [ROOM-10](requirements/Convoy%20room%20entry%20and%20membership/ROOM-10.md), [ROOM-07](requirements/Convoy%20room%20entry%20and%20membership/ROOM-07.md), [ROOM-04](requirements/Convoy%20room%20entry%20and%20membership/ROOM-04.md) |
| D-04 | Host sets initial route; proposer chooses mode and 15-120 s; no vote editing; one active round | [VOTE-10](requirements/Proposals%20and%20voting/VOTE-10.md), [VOTE-05](requirements/Proposals%20and%20voting/VOTE-05.md), [VOTE-03](requirements/Proposals%20and%20voting/VOTE-03.md), [VOTE-11](requirements/Proposals%20and%20voting/VOTE-11.md) |
| D-05 | Apply Failed with automatic and host retry; Awaiting Host expires to Kept after 2 min; Apply Failed releases slot; obsolete retry refused | [VOTE-13](requirements/Proposals%20and%20voting/VOTE-13.md), [VOTE-12](requirements/Proposals%20and%20voting/VOTE-12.md) |
| D-06 | Member's own Spotify app plus host metadata (needs acceptance, DR-06) | [MUSIC-06](requirements/Spotify%20playlist%20and%20music/MUSIC-06.md) |
| D-07 | Backend-only ILMU; speech once per message played on each device; English and Malay targeted | [AI-08](requirements/AI%20destination%20assistant/AI-08.md), [AI-01](requirements/AI%20destination%20assistant/AI-01.md) |
| D-08 | Single-use QR token reissued per free slot; network drop keeps slot | [CP-07](requirements/Co-Pilot/CP-07.md), [CP-08](requirements/Co-Pilot/CP-08.md) |
| D-09 | Multiple incidents; one notification attempt each; live sender location; incident survives sender leaving | [SOS-08](requirements/Emergency%20SOS/SOS-08.md), [SOS-09](requirements/Emergency%20SOS/SOS-09.md), [SOS-10](requirements/Emergency%20SOS/SOS-10.md) |
| D-10 | Latest location only; delete all room data at end; no voice recording; leavers lose read access; working sizing | [ROOM-12](requirements/Convoy%20room%20entry%20and%20membership/ROOM-12.md), [LOC-01](requirements/Live%20locations/LOC-01.md) |
| AI-07 | AI proposal records no automatic vote | [AI-07](requirements/AI%20destination%20assistant/AI-07.md) |
