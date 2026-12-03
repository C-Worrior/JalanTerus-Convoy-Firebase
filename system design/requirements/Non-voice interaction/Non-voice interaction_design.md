# Non-voice interaction — combined design

| Field | Value |
| --- | --- |
| Domain | Non-voice interaction (§6.10 of JalanTerus-PRD.md) |
| Requirements | UX-01 to UX-04 (4) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/UX-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [UX-01 — On-screen controls for voting, AI, host actions, and SOS](#ux-01--on-screen-controls-for-voting-ai-host-actions-and-sos)
- [UX-02 — Core tasks work without microphone or audio](#ux-02--core-tasks-work-without-microphone-or-audio)
- [UX-03 — Co-Pilot approval stays an explicit driver tap](#ux-03--co-pilot-approval-stays-an-explicit-driver-tap)
- [UX-04 — Large single-tap driver and host controls, no typing](#ux-04--large-single-tap-driver-and-host-controls-no-typing)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## UX-01 — On-screen controls for voting, AI, host actions, and SOS


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | UX-01 |
| Category | Non-voice interaction |
| PRD source | §6.10 |
| Requirement text | "Provide on-screen voting buttons and readable outcomes, AI text interaction, voting-duration controls, host End Voting, and clearly labelled SOS controls." |
| Status | **Confirmed.** This is a **cross-cutting UI requirement**; the design maps each control to its command. |

### Purpose and scope

- **User need:** every core decision can be made by tapping and reading.
- **Actors:** all members; host for End Voting.
- **Trigger:** any voting, AI, or SOS interaction.
- **Preconditions:** none beyond each feature's own.
- **Postconditions:** each listed function has a visible control and a text outcome.
- **Out of scope:** voice paths (optional complements, [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Rules and authorization

| Control | Command | Readable outcome |
| --- | --- | --- |
| Accept / Reject (AI labels: Yes, let's go / Suggest another place) | `castVote` | "Approved 3-2 (3 did not vote)", "Closing...", "Waiting for host" |
| Mode and duration buttons (default 30 s, 15-120 s) | `startVote` | Countdown with seconds remaining in text |
| End Voting / DONE VOTE (host, Free Control) | `endVote` | "Closed early by host" |
| AI text field and quick replies | `sendAssistantMessage` | Assistant text, recommendation card |
| SOS: send, type, Seen, I Will Help, Navigate to Member, Problem Resolved, Cancel SOS, host End SOS | `createSOS`, `respondToSOS`, `endSOS` | Status text and responder list |

- Outcomes never rely on colour or sound alone (PRD §11 accessibility); every control has an accessibility label.
- Host-only controls are shown only to the host; the backend still enforces roles.

### Happy-path sequence

One member completes a vote and an SOS response using only taps and text.

```mermaid
sequenceDiagram
    actor M as Member
    participant UI as Compose screens
    participant VM as ViewModels
    participant Fn as Cloud Functions
    participant DB as RTDB
    DB-->>UI: open round with countdown text
    M->>UI: tap Accept
    UI->>VM: vote intent
    VM->>Fn: castVote(accept)
    Fn-->>VM: recorded
    DB-->>UI: outcome text "Approved 3-2, 3 did not vote"
    DB-->>UI: SOS banner "Help needed: Ali, flat tyre"
    M->>UI: tap I Will Help
    VM->>Fn: respondToSOS(helping)
    DB-->>UI: responder list updated
```

### Requirement-focused system architecture

UI components bound to commands and readable state.

```mermaid
flowchart LR
    subgraph Device["Android app UI"]
        Vote["Vote card: buttons, countdown, outcome text"]
        Dur["Duration and mode buttons"]
        EndV["Host End Voting"]
        Chat["AI text and quick replies"]
        SosC["Labelled SOS controls"]
    end
    subgraph GCP["Trusted backend"]
        Voting["Cloud Functions: voting"]
        Asst["Cloud Functions: assistant"]
        Sos["Cloud Functions: sos"]
        DB[("RTDB: rounds, aiSessions, sos")]
    end
    Vote -->|"castVote"| Voting
    Dur -->|"startVote"| Voting
    EndV -->|"endVote"| Voting
    Chat -->|"sendAssistantMessage"| Asst
    SosC -->|"createSOS, respondToSOS, endSOS"| Sos
    DB -->|"readable outcomes"| Vote
```

### State and data

- No new data; renders ROUND, AI_SESSION, SOS_INCIDENT ([03](../../03-data-model-and-erd.md)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Command pending | Button shows progress; outcome not shown as final until confirmed |
| Command rejected | Plain-text reason from `reason` code |

### Interfaces and contracts

- Voting, assistant, SOS commands ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant), [04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

### Acceptance and test traceability

- **AT-11** (direct): host closes Free Control early by button; member command rejected.
- **AT-26** (direct): complete voting, AI text, duration selection, host closure, and SOS without microphone/audio.
- UI tests for each control; basic screen-reader pass (PRD §11).

### Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice complements.

---

## UX-02 — Core tasks work without microphone or audio


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | UX-02 |
| Category | Non-voice interaction |
| PRD source | §6.10; rule 12 in §5.1 |
| Requirement text | "Core tasks must remain usable when microphone access is declined, audio cannot be heard, or a user chooses to stay muted." |
| Status | **Confirmed.** **Constraint**; design shows the fallback paths. |

### Purpose and scope

- **User need:** people who cannot or will not use voice participate fully.
- **Actors:** member app.
- **Trigger:** microphone permission denied, audio muted/unavailable, or user muted.
- **Preconditions:** none.
- **Postconditions:** voting, AI interaction (text), SOS, and room actions all completable.
- **Out of scope:** Walkie-Talkie features that inherently need audio.

### Rules and authorization

- Microphone permission requested only at a voice task (AI speech input or Walkie-Talkie unmute), never at startup (PRD §11).
- Every voice entry point has a visible button/text equivalent; AI speech always has the same text displayed ([AI-03](../AI%20destination%20assistant/AI-03.md)).
- Denial is remembered; the app does not nag repeatedly (Proposed).
- Staying muted never blocks voting or AI participation (VOICE-04).

### Happy-path sequence

Microphone declined; member still completes AI and voting tasks.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant OS as Android permissions
    participant Fn as Cloud Functions
    M->>MA: tap mic in assistant
    MA->>OS: request RECORD_AUDIO
    OS-->>MA: denied
    MA-->>M: voice unavailable, use text or quick replies
    M->>MA: type preference
    MA->>Fn: sendAssistantMessage(text)
    Fn-->>MA: reply text (speech also generated)
    MA-->>M: text shown, audio muted on device
    M->>MA: tap Yes, let's go
    MA->>Fn: castVote(accept)
```

### Requirement-focused system architecture

Voice is an optional layer over text-first paths.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Perm["Permission state: mic denied"]
        Text["Text and buttons (always present)"]
        Voice["Voice inputs (optional)"]
        Captions["Text for all AI speech"]
    end
    subgraph GCP["Trusted backend"]
        Cmds["Cloud Functions: voting, assistant, sos"]
    end
    Perm -->|"disables"| Voice
    Text -->|"commands"| Cmds
    Voice -.->|"same commands when allowed"| Cmds
    Cmds -->|"replies as text"| Captions
```

### State and data

- Permission and mute preferences device-local.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Audio output unavailable | Text remains; no audio-only state |
| Permission later granted | Voice inputs enabled |

### Interfaces and contracts

- Same commands as UX-01; no voice-only command exists.

### Acceptance and test traceability

- **AT-26** (direct): complete voting, AI text interaction, duration selection, host closure, and SOS actions without microphone/audio.
- Device: run AT-26 with mic permission denied and media volume at zero.

### Open questions and feasibility gates

None identified from the source documents.

---

## UX-03 — Co-Pilot approval stays an explicit driver tap


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | UX-03 |
| Category | Non-voice interaction |
| PRD source | §6.10; CP-04 |
| Requirement text | "Co-Pilot route approval remains an explicit driver tap, even if other parts of the app support voice commands." |
| Status | **Confirmed.** **Constraint** enforced in the client design; the backend can verify only that the driver's account sent the approval. |

### Purpose and scope

- **User need:** no accidental route changes from speech in the car.
- **Actors:** driver, driver app, Cloud Functions.
- **Trigger:** a pending Co-Pilot proposal.
- **Preconditions:** session occupied.
- **Postconditions:** approval only via the on-screen Approve tap.
- **Out of scope:** voice approval for Co-Pilot (excluded).

### Rules and authorization

- The voice command grammar ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) has no Co-Pilot approve intent; no voice handler, notification action, or auto-timer calls `approveCopilotChange` (Proposed code rule, checked in review).
- `approveCopilotChange` requires `driverUid == auth.uid`; the backend cannot distinguish a tap from other client actions, so the guarantee depends on the app (honest limit).
- The Approve button is large and single-tap ([UX-04](#ux-04--large-single-tap-driver-and-host-controls-no-typing)).

### Happy-path sequence

Spoken "approve" does nothing; only the tap approves.

```mermaid
sequenceDiagram
    actor D as Driver
    participant DA as Driver app
    participant VR as Voice command handler
    participant Fn as Cloud Functions
    participant DB as RTDB
    DB-->>DA: pending Co-Pilot proposal
    D->>DA: says "approve"
    DA->>VR: transcript
    VR-->>DA: no Co-Pilot intent (ignored)
    DA-->>D: tap Approve to accept
    D->>DA: tap Approve
    DA->>Fn: approveCopilotChange(sessionId, p, approve)
    Fn->>Fn: driverUid equals auth.uid
    Fn->>DB: proposal approved
```

### Requirement-focused system architecture

The only path to approval runs through the tap handler.

```mermaid
flowchart LR
    subgraph Device["Driver device"]
        Tap["Approve button tap handler"]
        Voice["Voice command handler: no approve intent"]
        Notif["Notification actions: none for approve"]
    end
    subgraph GCP["Trusted backend"]
        Appr["Cloud Functions: approveCopilotChange (driver check)"]
        Props[("RTDB: copilotSessions/s/proposals")]
    end
    Tap -->|"approve"| Appr
    Voice -.->|"cannot call"| Appr
    Notif -.->|"cannot call"| Appr
    Appr -->|"approved"| Props
```

### State and data

- COPILOT_PROPOSAL ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Driver cannot look at screen | Proposal waits; navigation unchanged |
| Accidental double tap | Second call returns `PROPOSAL_NOT_PENDING` |

### Interfaces and contracts

- `approveCopilotChange` ([04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot)).

### Acceptance and test traceability

- **AT-15** (direct): a co-pilot proposal does not change the route until the driver taps Approve; other roles cannot substitute.
- Code review and UI test: voice "approve" during a pending proposal has no effect.

### Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) grammar must exclude Co-Pilot approval.

---

## UX-04 — Large single-tap driver and host controls, no typing


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | UX-04 |
| Category | Non-voice interaction |
| PRD source | §6.10; §11 driver safety |
| Requirement text | "Driver-facing and host actions (Approve, Reject, End Voting, host fallback, music controls) use large single-tap controls and require no text entry. Hosts and drivers are often the same person and may be driving." |
| Status | **Confirmed.** Setup flows with text entry: [U-30](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

### Purpose and scope

- **User need:** a host who is driving can act safely with one tap.
- **Actors:** host, Co-Pilot driver.
- **Trigger:** any listed action becomes available.
- **Preconditions:** none.
- **Postconditions:** the action completes with one tap, no keyboard.
- **Out of scope:** making every screen tap-only (members may type; setup at the meeting point, [U-30](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Rules and authorization

| Action | Control | Command |
| --- | --- | --- |
| Accept / Reject vote | Two large buttons | `castVote` |
| End Voting / DONE VOTE | One large button | `endVote` |
| Host fallback Approve / Keep | Two large buttons | `resolveInconclusiveVote` |
| Approve / Decline Co-Pilot change | Two large buttons | `approveCopilotChange` |
| Approve join / Accept All | Large buttons | `approveJoin`, `acceptAll` |
| Retry route apply | One button | `retryRouteApply` |
| Music play, pause, skip | Large transport buttons | Spotify App Remote |
| End another member's SOS | Button plus a confirmation tap (two taps by design, SOS-05) | `endSOS` |

- Minimum touch-target size **TBD** by design system; Android accessibility guidance is a reference, not a claim.
- Host SOS end deliberately needs a second confirmation tap (SOS-05); still no typing.
- Room name and initial destination search involve typing at setup; **Proposed:** default room name and voice/recent-place search so the host need not type ([U-30](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Happy-path sequence

Host, while driving, resolves a tie and closes a Free Control vote by single taps.

```mermaid
sequenceDiagram
    actor H as Host driving
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    DB-->>HA: round awaitingHost
    HA-->>H: large Approve / Keep buttons
    H->>HA: single tap Keep
    HA->>Fn: resolveInconclusiveVote(keep)
    Fn->>DB: kept
    DB-->>HA: Free Control round open
    H->>HA: single tap End Voting
    HA->>Fn: endVote(roundId)
    Fn->>DB: closed by host
```

### Requirement-focused system architecture

Shared large-button components route to host and driver commands.

```mermaid
flowchart LR
    subgraph Device["Host or driver device"]
        Big["Large single-tap button components"]
        Confirm["Confirmation step: host End SOS only"]
    end
    subgraph GCP["Trusted backend"]
        Voting["Cloud Functions: voting"]
        Rooms["Cloud Functions: rooms"]
        Cop["Cloud Functions: copilot"]
        Sos["Cloud Functions: sos"]
    end
    subgraph Host["Host device apps"]
        Spot["Spotify App Remote"]
    end
    Big -->|"castVote, endVote, resolveInconclusiveVote, retryRouteApply"| Voting
    Big -->|"approveJoin, acceptAll"| Rooms
    Big -->|"approveCopilotChange"| Cop
    Big -->|"play, pause, skip"| Spot
    Big -->|"End SOS"| Confirm
    Confirm -->|"endSOS hostConfirmed"| Sos
```

### State and data

- No new data.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Mis-tap | Commands idempotent; final actions show outcome text |
| Glance-only use | Outcome visible as short text |

### Interfaces and contracts

- Commands listed above ([04](../../04-interfaces-and-command-contracts.md)).

### Acceptance and test traceability

- **AT-40** (direct): driver and host core actions complete with single taps and no text entry.
- UI tests per action; usability session with a driving-scenario simulator (PRD §14).

### Open questions and feasibility gates

- [U-30](../../09-decisions-and-open-questions.md#newly-identified-unknowns) setup text entry; touch-target size **TBD**.

---

## Appendix A — Status labels

| Label | Meaning |
| --- | --- |
| **Confirmed** | Owner-confirmed product rule or requirement from the PRD. |
| **Adopted default** | PRD working default for a formerly open decision; changeable without reopening owner rules. |
| **Proposed** | Design choice made in this package or recommended by the Stack; not owner-approved. |
| **Assumption** | Taken as true to proceed; must be checked. |
| **Feasibility gate** | Depends on an unproven provider or device capability (Stack spikes S1-S5 and related checks). |
| **Decision required** | Cannot be completed correctly until someone decides. Tracked by ID in the decision register. |
| **TBD** | Value not given by the sources; do not invent it in code. |

## Appendix B — Decisions referenced in this domain

Copied from `09-decisions-and-open-questions.md`. That register is authoritative if it changes.

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-02 | Voice command recognition for voting, duration selection, and host End Voting | VOTE-05 ("through voice"), AT-11, UX-01 | Decision required | Voice paths for voting cannot be built; buttons still work | Deterministic command grammar (accept, reject, duration N seconds, end voting) over STT: ILMU STT via backend (S2) or Android on-device recognizer; buttons always present | S2 results; latency on device | Owner + Eng | M2 |
| U-30 | Text entry in host setup flows (room name, initial destination search) | UX-04, PRD §11 driver safety | Proposed | Host setup might require typing | Default room name; voice and recent-place search; typing allowed but not required at the meeting point | Owner confirmation | Owner | M1 |

## Appendix C — Error categories

Copied from `04-interfaces-and-command-contracts.md` (Proposed). Commands return an HttpsError code plus a stable `reason`.

| HttpsError code | `reason` values |
| --- | --- |
| `unauthenticated` | `AUTH_REQUIRED` |
| `permission-denied` | `NOT_ACTIVE_MEMBER`, `NOT_VERIFIED`, `NOT_HOST`, `NOT_DRIVER`, `NOT_COPILOT`, `NOT_ELIGIBLE`, `NOT_SOS_AUTHORITY` |
| `not-found` | `ROOM_NOT_FOUND` (includes ended and deleted), `ROUND_NOT_FOUND`, `SESSION_NOT_FOUND`, `INCIDENT_NOT_FOUND`, `PROPOSAL_NOT_FOUND` |
| `failed-precondition` | `ROOM_ENDED`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `LINKS_DISABLED`, `ROUND_BUSY`, `ROUND_CLOSED`, `NOT_AWAITING_HOST`, `ROUTE_ALREADY_SET`, `ROUTE_OBSOLETE`, `SLOT_OCCUPIED`, `TOKEN_INVALID`, `SESSION_ENDED`, `PROPOSAL_NOT_PENDING`, `SOS_NOT_ACTIVE`, `CONFIRMATION_REQUIRED`, `PLACE_UNRESOLVED`, `VOICE_DISABLED`, `AI_SESSION_BUSY` |
| `already-exists` | `VOTE_FINAL` (a different choice after an accepted vote) |
| `invalid-argument` | `INVALID_FIX`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `INVALID_INPUT` |
| `resource-exhausted` | `RATE_LIMITED` |
| `unavailable` | `PROVIDER_UNAVAILABLE` (Routes, Places, ILMU, LiveKit, FCM); retryable |
