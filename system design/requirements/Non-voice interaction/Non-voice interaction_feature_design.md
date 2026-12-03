# Non-voice interaction — feature design (UX-01 to UX-04)

Feature-level view of the whole non-voice interaction capability: one end-to-end sequence and one architecture diagram covering every UX requirement. Detailed per-requirement designs are in this folder: [UX-01](UX-01.md) · [UX-02](UX-02.md) · [UX-03](UX-03.md) · [UX-04](UX-04.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Non-voice interaction (cross-cutting UI and safety rules) |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.10; rule 12 in §5.1; §11 permissions, accessibility, driver safety |
| Stack source | [Stack.md](../../../Stack.md) §4 (`ui/components`: large tap targets, countdown, vote card, SOS banner), §5 (client responsibilities) |
| Overall status | Confirmed. These are **cross-cutting constraints**: they add no new backend commands; they define how every core feature must be operable. |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| UX-01 | Provide on-screen voting buttons and readable outcomes, AI text interaction, voting-duration controls, host End Voting, and clearly labelled SOS controls. | Confirmed |
| UX-02 | Core tasks must remain usable when microphone access is declined, audio cannot be heard, or a user chooses to stay muted. | Confirmed (constraint) |
| UX-03 | Co-Pilot route approval remains an explicit driver tap, even if other parts of the app support voice commands. | Confirmed (constraint) |
| UX-04 | Driver-facing and host actions (Approve, Reject, End Voting, host fallback, music controls) use large single-tap controls and require no text entry. Hosts and drivers are often the same person and may be driving. | Confirmed; setup text entry U-30 |

## Purpose and scope

- **User need:** everyone can take part by tapping and reading, including people who cannot or will not speak or hear audio; a host or driver who is driving can act with one safe tap; speech in the car can never approve a navigation change.
- **Actors:** all members; host; Co-Pilot driver; the Android app's shared UI components, ViewModels, and voice command handler; Android permissions; existing backend commands (voting, assistant, SOS, rooms, Co-Pilot) and Spotify App Remote.
- **Triggers:** any voting, AI, SOS, host, driver, or music interaction; microphone permission denied; audio unavailable; user stays muted; spoken words while a Co-Pilot proposal is pending.
- **Preconditions:** none beyond each feature's own.
- **Postconditions:** every core task completes through buttons and text; outcomes are readable as text; driver and host actions are single large taps (the host SOS end deliberately needs one confirmation tap); Co-Pilot approval only through the Approve tap.
- **Out of scope:** making every screen tap-only (members may type); Walkie-Talkie features that inherently need audio; designing voice commands themselves (U-02).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Each listed function has a visible control and a text outcome: vote buttons (Accept/Reject; AI labels "Yes, let's go" / "Suggest another place") -> `castVote`; mode and duration buttons (default 30 s, 15-120 s) -> `startVote`; host End Voting / DONE VOTE -> `endVote`; AI text field and quick replies -> `sendAssistantMessage`; labelled SOS controls -> `createSOS`, `respondToSOS`, `endSOS`. | UX-01 | Compose UI components |
| R2 | Outcomes are shown as text (for example "Approved 3-2, 3 did not vote", "Closing...", "Waiting for host", "Closed early by host"); never by colour or sound alone; every control has an accessibility label. | UX-01 | UI |
| R3 | A pending command shows progress and is never displayed as a final shared decision until the backend confirms. Rejections show a plain-text reason from the `reason` code. | UX-01 | ViewModels |
| R4 | Microphone permission is requested only at a voice task (AI speech input, Walkie-Talkie unmute), never at startup; denial is remembered without repeated prompts (Proposed). Every voice entry point has a button/text equivalent; all AI speech is also shown as text; staying muted never blocks voting or AI. | UX-02 | App |
| R5 | No voice-only command exists; voice paths, where offered, call the same commands as buttons. | UX-02 | Architecture |
| R6 | The voice grammar has no Co-Pilot approve intent; no voice handler, notification action, or timer can call `approveCopilotChange`. The backend checks only `driverUid == auth.uid`, so the tap-only guarantee rests on the app design and code review (honest limit). | UX-03 | App design, review |
| R7 | Driver and host actions use shared large single-tap components with no keyboard: Accept/Reject, End Voting, host fallback Approve/Keep, Co-Pilot Approve/Decline, Approve join / Accept All, Retry route apply, music play/pause/skip. Host ending another member's SOS adds one confirmation tap by design (SOS-05). Touch-target size TBD by the design system. | UX-04 | UI components |
| R8 | Setup flows that may involve typing (room name, initial destination search) happen at the meeting point; default room name and voice/recent-place search are offered so the host need not type (**Proposed**, U-30). | UX-04 | App |

## Happy-path sequence

One trip covering all four requirements: a member votes, uses the AI, and responds to an SOS by taps and text with the microphone denied; the driver's spoken "approve" is ignored and only a tap approves; the host, while driving, acts with single taps.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant OS as Android permissions
    actor H as Host or driver
    participant HA as Host or driver app
    participant VR as Voice command handler
    participant Fn as Cloud Functions
    participant DB as RTDB
    Note over M,DB: UX-02 microphone declined, member continues with text and buttons
    M->>MA: tap mic in assistant
    MA->>OS: request RECORD_AUDIO
    OS-->>MA: denied
    MA-->>M: voice unavailable, use text or quick replies
    Note over M,DB: UX-01 on-screen controls with readable outcomes
    M->>MA: type preference in AI chat
    MA->>Fn: sendAssistantMessage(text)
    Fn->>DB: assistant reply and recommendation (speech also stored)
    DB-->>MA: reply shown as text, AI audio muted on this device
    M->>MA: tap Propose, choose Free Control, tap 60 s
    MA->>Fn: startVote(change, mode free, durationSec 60)
    DB-->>MA: vote card with countdown in seconds
    M->>MA: tap Accept
    MA->>Fn: castVote(accept)
    Fn-->>MA: recorded (shown as Sending until confirmed)
    Note over H,DB: UX-04 host acts with large single taps while driving
    H->>HA: single tap End Voting
    HA->>Fn: endVote(roundId)
    Fn->>DB: closed by host
    DB-->>MA: outcome text: approved 3-2, 3 did not vote
    alt tie
        H->>HA: single tap Keep
        HA->>Fn: resolveInconclusiveVote(keep)
    end
    H->>HA: single tap Skip track (music)
    Note over M,DB: UX-01 labelled SOS controls
    DB-->>MA: SOS banner: help needed, flat tyre
    M->>MA: tap I Will Help
    MA->>Fn: respondToSOS(helping)
    DB-->>MA: responder list updated
    Note over H,DB: UX-03 Co-Pilot approval only by tap
    DB-->>HA: pending Co-Pilot proposal, large Approve and Decline
    H->>HA: says approve
    HA->>VR: transcript
    VR-->>HA: no Co-Pilot intent, ignored
    H->>HA: tap Approve
    HA->>Fn: approveCopilotChange(sessionId, p, approve)
    Fn->>DB: proposal approved (driverUid equals auth.uid)
```

## Requirement-focused system architecture

Whole non-voice slice: shared accessible UI components drive the existing commands; voice is an optional layer that calls the same commands, and it has no path to Co-Pilot approval.

```mermaid
flowchart LR
    subgraph Device["Android app (untrusted)"]
        Comp["Shared UI components: large tap targets, vote card, countdown, SOS banner"]
        VoteUI["Vote card and propose sheet: Accept, Reject, mode, duration"]
        HostUI["Host and driver controls: End Voting, Approve or Keep, Approve join, Retry, music"]
        CopUI["Co-Pilot Approve and Decline: tap handler only"]
        ChatUI["AI text field, quick replies, captions for AI speech"]
        SosUI["Labelled SOS controls"]
        VMs["ViewModels: pending vs confirmed, reason text"]
        Perm["Permission state: mic denied, audio muted"]
        Voice["Voice command handler (optional): no Co-Pilot approve intent"]
        Spot["Spotify App Remote (host)"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Voting["Cloud Functions: voting"]
        Asst["Cloud Functions: assistant"]
        Sos["Cloud Functions: sos"]
        Rooms["Cloud Functions: rooms"]
        Cop["Cloud Functions: copilot (driver check)"]
        DB[("RTDB: rounds, aiSessions, sos, proposals")]
    end
    Comp -->|"renders"| VoteUI
    Comp -->|"renders"| HostUI
    Comp -->|"renders"| SosUI
    VoteUI -->|"intents"| VMs
    HostUI -->|"intents"| VMs
    ChatUI -->|"intents"| VMs
    SosUI -->|"intents"| VMs
    VMs -->|"castVote, startVote, endVote, resolveInconclusiveVote, retryRouteApply"| Voting
    VMs -->|"sendAssistantMessage"| Asst
    VMs -->|"createSOS, respondToSOS, endSOS"| Sos
    VMs -->|"approveJoin, acceptAll"| Rooms
    CopUI -->|"approveCopilotChange on tap"| Cop
    HostUI -->|"play, pause, skip"| Spot
    Perm -->|"disables"| Voice
    Voice -.->|"same commands as buttons when allowed"| VMs
    Voice -.->|"cannot approve"| Cop
    DB -->|"readable outcomes as text"| VMs
```

## State and data

| Data | Where | Kind | Requirement |
| --- | --- | --- | --- |
| Rounds, AI sessions, SOS incidents, Co-Pilot proposals | RTDB (see each feature) | Canonical, rendered as text | UX-01, UX-03 |
| Pending-command state | ViewModels | Device-local | UX-01 |
| Microphone permission, AI audio mute, individual mic choice | Device | Device-local preferences | UX-02 |
| Accessibility labels, touch-target sizes | UI components | Design configuration (sizes TBD) | UX-01, UX-04 |

No new backend data is introduced by these requirements. Device-local state: [03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Command pending or slow | UX-01 | Progress shown; outcome not shown as final until confirmed | RTDB state |
| Command rejected | UX-01 | Plain-text reason from `reason` code | Unchanged |
| Microphone permission denied | UX-02 | Voice inputs disabled; text and buttons remain | — |
| Audio output unavailable | UX-02 | Text remains; no audio-only state | — |
| Permission granted later | UX-02 | Voice inputs enabled | — |
| Driver speaks "approve" | UX-03 | Ignored; driver must tap | Proposal pending |
| Driver cannot look at screen | UX-03 | Proposal waits; navigation unchanged | Pending |
| Accidental double tap | UX-03, UX-04 | Commands idempotent (`PROPOSAL_NOT_PENDING`, `ROUND_CLOSED`) | First action |
| Mis-tap on a host control | UX-04 | Outcome shown as short text; commands idempotent | RTDB state |

## Interfaces and contracts

No new commands. The controls bind to existing interfaces:

| Control group | Commands | Contract |
| --- | --- | --- |
| Voting and duration | `startVote`, `castVote`, `endVote`, `resolveInconclusiveVote`, `retryRouteApply` | [04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §4](../../04-interfaces-and-command-contracts.md#4-shared-route) |
| AI text | `sendAssistantMessage`, `getAssistantSpeech` | [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant) |
| SOS | `createSOS`, `respondToSOS`, `endSOS` | [04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications) |
| Host entry | `approveJoin`, `acceptAll` | [04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join) |
| Co-Pilot approval | `approveCopilotChange` | [04 §6](../../04-interfaces-and-command-contracts.md#6-co-pilot) |
| Music | Spotify App Remote (host device) | [04 §8](../../04-interfaces-and-command-contracts.md#8-music) |

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| UX-01 | AT-11, AT-26 | UI tests for each control; host closes Free Control by button, member command rejected; basic screen-reader pass |
| UX-02 | AT-26 | Device: complete voting, AI text, duration selection, host closure, and SOS with microphone permission denied and media volume at zero |
| UX-03 | AT-15 | Code review and UI test: spoken "approve" during a pending proposal has no effect; only the tap approves |
| UX-04 | AT-40 | UI tests per driver/host action (single tap, no keyboard); usability session with a driving-scenario setup |

## Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice command recognition path (must exclude Co-Pilot approval).
- [U-30](../../09-decisions-and-open-questions.md#newly-identified-unknowns) text entry in host setup flows.
- Minimum touch-target size: TBD by the design system; accessibility guidance is a reference, not a compliance claim.
