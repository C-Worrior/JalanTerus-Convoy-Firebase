# Walkie-Talkie and mute controls — combined design

| Field | Value |
| --- | --- |
| Domain | Walkie-Talkie and mute controls (§6.8 of JalanTerus-PRD.md) |
| Requirements | VOICE-01 to VOICE-05 (5) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/VOICE-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [VOICE-01 — Walkie-Talkie group call without push-to-talk](#voice-01--walkie-talkie-group-call-without-push-to-talk)
- [VOICE-02 — Individual mute; host can disable voice or Mute All](#voice-02--individual-mute-host-can-disable-voice-or-mute-all)
- [VOICE-03 — Mute All prevents self-unmute](#voice-03--mute-all-prevents-self-unmute)
- [VOICE-04 — Temporary speaking permission during voting and AI sessions](#voice-04--temporary-speaking-permission-during-voting-and-ai-sessions)
- [VOICE-05 — Walkie-Talkie is optional and never blocks core tasks](#voice-05--walkie-talkie-is-optional-and-never-blocks-core-tasks)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## VOICE-01 — Walkie-Talkie group call without push-to-talk


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-01 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §4.1 (optional after core) |
| Requirement text | "Implement Walkie-Talkie, if included, as a group call without push-to-talk. Members join, speak while unmuted, and see speaking indicators." |
| Status | **Confirmed, optional feature.** Provider: LiveKit **Proposed** by the Stack; PRD says provider open ([C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources)). |

### Purpose and scope

- **User need:** talk to the convoy hands-free like a radio channel, without holding a button.
- **Actors:** members, Cloud Functions (voice), LiveKit Cloud.
- **Trigger:** member taps Join Walkie-Talkie.
- **Preconditions:** voice enabled by host; member Active; microphone permission requested only when the member first unmutes.
- **Postconditions:** member connected to the room's audio channel, subscribed to others, muted until they choose to unmute; speaking indicators visible.
- **Out of scope:** push-to-talk; recording (PRD §9); video.

### Rules and authorization

- `issueVoiceToken` requires `requireActiveMember` and `voice.enabled`; LiveKit token identity = uid, room = `voice.livekitRoomName`, subscribe allowed, publish per effective permission ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- LiveKit API secret only in Secret Manager.
- Joining never activates the microphone; the member taps unmute (rule 12).
- Speaking indicators from LiveKit active-speaker events (provider capability verified at implementation).

### Happy-path sequence

Member joins the call, hears others, and later unmutes voluntarily.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant Fn as Cloud Functions
    participant SM as Secret Manager
    participant LK as LiveKit Cloud
    M->>MA: Join Walkie-Talkie
    MA->>Fn: issueVoiceToken(roomId)
    Fn->>Fn: requireActiveMember, voice enabled
    alt allowed
        Fn->>SM: LiveKit API secret
        Fn-->>MA: participant token (subscribe, publish per permission)
        MA->>LK: connect with token (mic muted)
        LK-->>MA: remote audio, active speakers
        MA-->>M: speaking indicators
        M->>MA: tap Unmute
        MA->>LK: publish microphone track
    else voice disabled or not active
        Fn-->>MA: VOICE_DISABLED or NOT_ACTIVE_MEMBER
    end
```

### Requirement-focused system architecture

Backend issues scoped tokens; media flows directly between devices and LiveKit.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        VUI["Walkie-Talkie panel"]
        SDK["LiveKit Android SDK"]
    end
    subgraph GCP["Trusted backend"]
        Tok["Cloud Functions: issueVoiceToken"]
        SM["Secret Manager: LiveKit secret"]
        Voice[("RTDB: rooms/r/voice")]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud"]
    end
    VUI -->|"join request"| Tok
    Voice -->|"enabled, muteAll, exceptions"| Tok
    SM -->|"secret"| Tok
    Tok -->|"participant token"| SDK
    SDK -->|"audio media"| LK
    LK -->|"remote audio, speaker events"| SDK
    SDK -->|"indicators"| VUI
```

### State and data

- VOICE_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); microphone choice device-local; no audio stored.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit unavailable | Panel shows unavailable; core features unaffected ([VOICE-05](#voice-05--walkie-talkie-is-optional-and-never-blocks-core-tasks)) |
| Token expired | Request a new token |
| Microphone permission denied | Listen-only; buttons and text remain |
| Member leaves room | Token not reissued; backend may remove participant (Proposed) |

### Interfaces and contracts

- `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); LiveKit Android SDK and access tokens (I-20).

### Acceptance and test traceability

- **AT-21** (direct): if Walkie-Talkie ships, members talk without holding a button, see speaking state, and use mute controls.
- Device: three phones in a call; join leaves mic muted.

### Open questions and feasibility gates

- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources) provider choice; inclusion in release (optional).

---

## VOICE-02 — Individual mute; host can disable voice or Mute All


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-02 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8 |
| Requirement text | "Allow individual mute/unmute when host restrictions are inactive. Let the host disable the feature or activate Mute All." |
| Status | **Confirmed, optional feature.** Provider per [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources). |

### Purpose and scope

- **User need:** members control their own mic; the host can quiet or turn off the channel.
- **Actors:** members, host, Cloud Functions (voice), LiveKit Cloud.
- **Trigger:** member toggles mute; host toggles Disable or Mute All.
- **Preconditions:** member in the call ([VOICE-01](#voice-01--walkie-talkie-group-call-without-push-to-talk)).
- **Postconditions:** member mute state changes locally; host actions update `voice` state and LiveKit permissions server-side.
- **Out of scope:** forcing anyone's microphone on.

### Rules and authorization

- Individual mute/unmute is a local track action, allowed when effective publish permission is true.
- `updateSpeakingPermissions` (host): `enabled` on/off, `muteAll` on/off; requires `requireHost`.
- Disable: `voice.enabled = false`; backend removes participants from the LiveKit room and `issueVoiceToken` returns `VOICE_DISABLED` (Proposed enforcement).
- Mute All: backend sets publish permission false for non-host participants via LiveKit server API (Proposed: host keeps publish permission); [VOICE-03](#voice-03--mute-all-prevents-self-unmute) covers enforcement details.
- Host controls single-tap ([UX-04](../Non-voice%20interaction/UX-04.md)).

### Happy-path sequence

Member mutes and unmutes; host activates Mute All, then disables the feature.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant LK as LiveKit Cloud
    M->>MA: Mute / Unmute
    MA->>LK: mute or publish own track (allowed, no restrictions)
    HA->>Fn: updateSpeakingPermissions(muteAll on)
    Fn->>Fn: requireHost
    Fn->>DB: voice.muteAll true
    Fn->>LK: set publish false for non-host participants
    LK-->>MA: permission changed, track unpublished
    HA->>Fn: updateSpeakingPermissions(enabled off)
    Fn->>DB: voice.enabled false
    Fn->>LK: remove participants from room
    MA->>Fn: issueVoiceToken(roomId)
    Fn-->>MA: failed-precondition VOICE_DISABLED
```

### Requirement-focused system architecture

Local mute for self; server-side permission for host restrictions.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        MA["Member mute toggle"]
        HA["Host: Disable, Mute All"]
    end
    subgraph GCP["Trusted backend"]
        Perm["Cloud Functions: updateSpeakingPermissions"]
        Voice[("RTDB: rooms/r/voice")]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud"]
    end
    MA -->|"own track mute or publish"| LK
    HA -->|"host restriction"| Perm
    Perm -->|"enabled, muteAll"| Voice
    Perm -->|"participant permissions, removal"| LK
    Voice -->|"state for UI"| MA
```

### State and data

- VOICE_STATE `enabled`, `muteAll`; member mic choice device-local ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit permission update fails | RTDB state not committed or retried (Proposed: write RTDB after LiveKit success); host sees error |
| Non-host calls | `NOT_HOST` |
| Host offline | Restrictions stay as last set |

### Interfaces and contracts

- `updateSpeakingPermissions`, `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); LiveKit participant management (I-20).

### Acceptance and test traceability

- **AT-21** (direct): mute controls work; host Mute All blocks self-unmute; host disable is enforced.
- Emulator: non-host call rejected (LiveKit stubbed, labelled).
- Device: modified client cannot publish during Mute All.

### Open questions and feasibility gates

- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources); whether the host keeps publish during Mute All (Proposed yes).

---

## VOICE-03 — Mute All prevents self-unmute


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-03 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8 |
| Requirement text | "While Mute All is active, prevent member self-unmute. Only the host can restore access, except for the temporary voting/AI-session permission below. Members should request access when their vehicle is safely stopped." |
| Status | **Confirmed, optional feature.** Request mechanism **Decision required** ([U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

### Purpose and scope

- **User need:** the host can enforce quiet; members cannot bypass it with a modified client.
- **Actors:** members, host, Cloud Functions, LiveKit Cloud.
- **Trigger:** Mute All active and a member tries to unmute.
- **Preconditions:** voice enabled, `muteAll = true`, exceptions empty.
- **Postconditions:** member cannot publish audio; only host action (or a voting/AI exception, [VOICE-04](#voice-04--temporary-speaking-permission-during-voting-and-ai-sessions)) restores publishing.
- **Out of scope:** auto-unmuting anyone.

### Rules and authorization

- Enforcement is server-side: LiveKit participant publish permission false, plus tokens issued with publish false while effective permission is false. A UI icon alone is insufficient (Stack §9.3).
- Effective permission = `enabled AND (NOT muteAll OR exceptions non-empty)` ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Restoring: host turns Mute All off. Per-member grants and the in-app "request to speak" channel are not specified ([U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); this design shows a request button as **Proposed** only.
- The app reminds members to request access only when safely stopped (PRD text).

### Happy-path sequence

A member's unmute is blocked by server permission until the host lifts Mute All.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant LK as LiveKit Cloud
    participant Fn as Cloud Functions
    participant HA as Host app
    Note over LK: muteAll on, member publish permission false
    M->>MA: tap Unmute
    MA->>LK: publish microphone track
    LK-->>MA: rejected (no publish permission)
    MA-->>M: Muted by host. Request access when safely stopped
    opt request to speak (Proposed, U-29)
        M->>MA: Request to speak
        MA->>Fn: request (mechanism TBD)
        Fn-->>HA: pending request shown
    end
    HA->>Fn: updateSpeakingPermissions(muteAll off)
    Fn->>LK: publish permission true for members
    LK-->>MA: permission restored (mic stays muted)
    M->>MA: tap Unmute
    MA->>LK: publish track
```

### Requirement-focused system architecture

Provider-enforced permission is the gate; the app only reflects it.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Btn["Unmute button"]
        SDK["LiveKit SDK"]
    end
    subgraph GCP["Trusted backend"]
        Perm["Cloud Functions: updateSpeakingPermissions"]
        Voice[("RTDB: voice.muteAll, exceptions")]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud: participant permission"]
    end
    subgraph Host["Host device"]
        HC["Mute All toggle"]
    end
    Btn -->|"publish attempt"| SDK
    SDK -->|"publish"| LK
    LK -->|"rejected while restricted"| SDK
    HC -->|"muteAll off"| Perm
    Perm -->|"state"| Voice
    Perm -->|"grant publish"| LK
```

### State and data

- VOICE_STATE `muteAll`, `exceptions` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Modified client ignores UI | LiveKit rejects publish |
| Token issued before Mute All | Server-side permission update applies to the live participant |
| Host offline with Mute All on | Members stay muted except during voting/AI exceptions |

### Interfaces and contracts

- `updateSpeakingPermissions`, `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)).

### Acceptance and test traceability

- **AT-21** (direct): host Mute All blocks self-unmute.
- Device: attempt publish from a debug build during Mute All; verify rejection.

### Open questions and feasibility gates

- [U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns) request and per-member grant; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).

---

## VOICE-04 — Temporary speaking permission during voting and AI sessions


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-04 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §8 engineering rules; journey §7.4 steps 6-7 |
| Requirement text | "During voting or AI suggestion sessions, temporarily permit all members to speak. Preserve their choice to remain muted; do not automatically open microphones. Restore previous settings after the applicable session ends." |
| Status | **Confirmed, optional feature.** Overlap rule from PRD §8. |

### Purpose and scope

- **User need:** the group can discuss a decision even under Mute All, without anyone's mic opening on its own.
- **Actors:** voting and assistant handlers, voice handlers, LiveKit Cloud.
- **Trigger:** a round opens or an AI session starts; a round reaches a terminal state or an AI session closes.
- **Preconditions:** voice enabled.
- **Postconditions:** while any exception exists, members have publish permission but remain muted until they tap; when the last exception ends, prior restrictions return.
- **Out of scope:** changing members' individual mute choices.

### Rules and authorization

- Exception set `voice/exceptions/{sessionKey}` with keys `round_{roundId}` and `ai_{sessionId}` ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Added by `startVote` and AI session start; removed when the round leaves Open/Awaiting Host and when the AI session closes ([U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Effective permission recomputed after each add/remove; restrictions return only when the set is empty (PRD §8 overlap rule).
- Granting permission never publishes a track; when permission is withdrawn, the provider unpublishes any open microphone tracks.

### Happy-path sequence

Overlapping round and AI session keep permission until both end; no microphone opens automatically.

```mermaid
sequenceDiagram
    participant Vote as Voting handlers
    participant Asst as Assistant handlers
    participant Fn as Voice handlers
    participant DB as RTDB
    participant LK as LiveKit Cloud
    participant MA as Member app
    Note over DB: muteAll on, exceptions empty
    Asst->>Fn: add exception ai_s1
    Fn->>DB: exceptions {ai_s1}
    Fn->>LK: publish permission true (mics stay muted)
    LK-->>MA: may speak, mic still muted
    Vote->>Fn: add exception round_r1
    Fn->>DB: exceptions {ai_s1, round_r1}
    Vote->>Fn: remove round_r1 (round closed)
    Fn->>DB: exceptions {ai_s1}
    Note over Fn: set not empty, keep permission
    Asst->>Fn: remove ai_s1 (session closed)
    Fn->>DB: exceptions empty
    Fn->>LK: publish permission false (restore Mute All)
    LK-->>MA: unpublished if speaking, muted by host
```

### Requirement-focused system architecture

Exception set aggregates overlapping sessions into one permission.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Vote["Voting handlers"]
        Asst["Assistant handlers"]
        Perm["Voice handlers: recompute effective permission"]
        Exc[("RTDB: voice/exceptions")]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud"]
    end
    subgraph Device["Member device"]
        MA["Mic stays muted until tap"]
    end
    Vote -->|"add or remove round key"| Perm
    Asst -->|"add or remove AI key"| Perm
    Perm -->|"update set"| Exc
    Exc -->|"empty or not"| Perm
    Perm -->|"publish permission"| LK
    LK -->|"permission only"| MA
```

### State and data

- SPEAKING_EXCEPTION set within VOICE_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Remove called twice | Idempotent set removal |
| Round in a room without voice | Exception skipped |
| LiveKit update fails | Retry; RTDB set remains source of truth for recompute (Proposed) |
| Stale exception (crash) | Room end clears all; round finalization re-removes (Proposed) |

### Interfaces and contracts

- `updateSpeakingPermissions` internal add/remove ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); hooks in `startVote`, finalizer, assistant.

### Acceptance and test traceability

- **AT-22** (direct): voting/AI temporarily permits speaking without opening microphones; previous settings return, including overlapping sessions.
- Unit: effective-permission function over set operations.
- Device: verify no track publishes until tap.

### Open questions and feasibility gates

- [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns) AI session end; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).

---

## VOICE-05 — Walkie-Talkie is optional and never blocks core tasks


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-05 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §4.1; §11 failure isolation |
| Requirement text | "Keep Walkie-Talkie optional after core features. Its absence must not prevent button/text voting or text AI interaction. Shared AI speech remains a separate core integration requirement." |
| Status | **Confirmed.** This is a **dependency constraint**. |

### Purpose and scope

- **User need:** the app works fully without the group call.
- **Actors:** member app, voting and assistant handlers, Cloud Storage.
- **Trigger:** voice not shipped, disabled by host, or LiveKit unavailable.
- **Preconditions:** none.
- **Postconditions:** voting, AI text interaction, and shared AI speech operate normally.
- **Out of scope:** voice features themselves.

### Rules and authorization

- No core command depends on voice state; voice hooks in `startVote` and the assistant are skipped when voice is disabled or absent.
- Shared AI speech uses Cloud Storage and device playback ([AI-08](../AI%20destination%20assistant/AI-08.md)), never LiveKit.
- Release must list Walkie-Talkie as validated or excluded (PRD §17).
- The voice module is a separate feature package so it can be excluded from a build (Proposed).

### Happy-path sequence

With voice absent, a member votes by button and hears AI speech from Storage.

```mermaid
sequenceDiagram
    participant MA as Member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant ST as Cloud Storage
    Note over MA: Walkie-Talkie not available
    MA->>Fn: sendAssistantMessage(text)
    Fn->>DB: assistant reply, recommendation, speechPath
    Fn->>Fn: voice disabled, skip speaking exception
    DB-->>MA: text and recommendation
    MA->>Fn: getAssistantSpeech
    Fn-->>MA: signed URL
    MA->>ST: download and play
    MA->>Fn: castVote(accept) by button
    Fn->>DB: vote recorded
```

### Requirement-focused system architecture

Core paths with the voice provider removed.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Btn["Vote buttons and AI text"]
        Play["AI speech player"]
    end
    subgraph GCP["Trusted backend"]
        Vote["Voting handlers"]
        Asst["Assistant handlers"]
        ST[("Cloud Storage: AI speech")]
        Voice["Voice handlers (optional)"]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud (absent)"]
    end
    Btn -->|"castVote, sendAssistantMessage"| Vote
    Btn -->|"text messages"| Asst
    Asst -->|"speech objects"| ST
    ST -->|"signed URL audio"| Play
    Vote -.->|"skip if disabled"| Voice
    Voice -.->|"not required"| LK
```

### State and data

- No voice state required; VOICE_STATE absent or `enabled = false`.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit outage mid-trip | Voice panel unavailable; voting/AI/SOS unaffected ([06 §6](../../06-reliability-performance-and-observability.md#6-provider-outage-isolation)) |
| Voice excluded from release | Release notes state exclusion |

### Interfaces and contracts

- `castVote`, `sendAssistantMessage`, `getAssistantSpeech` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-26** (direct): an absent optional group call does not block voting, AI text interaction, duration selection, host closure, and SOS.
- Build test: app variant without voice module passes core flows (Proposed).

### Open questions and feasibility gates

- Walkie-Talkie inclusion decision for the release; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).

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

### Conflicts between sources

| ID | Conflict | Source A | Source B | Status | Recommendation |
| --- | --- | --- | --- | --- | --- |
| C-01 | Voice/RTC provider | PRD §10 table: "Provider selection remains open" | Stack §2, §9.3: recommends LiveKit Cloud + Android SDK | Decision required (Owner) | Treat LiveKit as **Proposed**; owner confirms when Walkie-Talkie is scheduled. VOICE requirement files use LiveKit as the proposed provider. |

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-11 | AI session lifecycle and concurrency (when a session ends; one active per room?) | AI-02..06, VOICE-04 | Proposed | Voice exceptions cannot be restored; overlapping sessions | One active AI session per room; `closeAssistantSession` command; session also closes when room ends | Owner confirmation | Owner | M4 |
| U-29 | How members request speaking access during Mute All, and whether the host can grant individual members | VOICE-03 | Decision required | Request path and per-member grants cannot be built | v1: host lifts Mute All globally; in-app request button and per-member grant only if owner wants them | Owner | Owner | M5 |

### Proposed architecture decisions

| ID | Decision | Rationale | Affected |
| --- | --- | --- | --- |
| ADR-05 | Voice speaking exceptions are a set `voice/exceptions/{sessionKey}`; effective permission = enabled AND (NOT muteAll OR exceptions non-empty) | Overlapping voting/AI sessions restore restrictions only when the last ends (PRD §8) | VOICE-03, VOICE-04 |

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
