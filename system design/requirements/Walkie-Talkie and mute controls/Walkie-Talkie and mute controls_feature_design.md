# Walkie-Talkie and mute controls — feature design (VOICE-01 to VOICE-05)

Feature-level view of the whole optional voice capability: one end-to-end sequence and one architecture diagram covering every voice requirement. Detailed per-requirement designs are in this folder: [VOICE-01](VOICE-01.md) · [VOICE-02](VOICE-02.md) · [VOICE-03](VOICE-03.md) · [VOICE-04](VOICE-04.md) · [VOICE-05](VOICE-05.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Walkie-Talkie group call and mute controls |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.8; rule 12 in §5.1; §4.1 (optional after core); §8 engineering rules (overlap); §9 (no recording); §10 voice provider row |
| Stack source | [Stack.md](../../../Stack.md) §9.3 (optional Walkie-Talkie), §5 (voice commands), §11 (LiveKit configuration) |
| Overall status | **Optional after core features.** Provider LiveKit is **Proposed** by the Stack; the PRD says provider selection is open (C-01). |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| VOICE-01 | Implement Walkie-Talkie, if included, as a group call without push-to-talk. Members join, speak while unmuted, and see speaking indicators. | Confirmed, optional |
| VOICE-02 | Allow individual mute/unmute when host restrictions are inactive. Let the host disable the feature or activate Mute All. | Confirmed, optional |
| VOICE-03 | While Mute All is active, prevent member self-unmute. Only the host can restore access, except for the temporary voting/AI-session permission. Members should request access when their vehicle is safely stopped. | Confirmed, optional; request channel U-29 |
| VOICE-04 | During voting or AI suggestion sessions, temporarily permit all members to speak. Preserve their choice to remain muted; do not automatically open microphones. Restore previous settings after the applicable session ends. | Confirmed, optional |
| VOICE-05 | Keep Walkie-Talkie optional after core features. Its absence must not prevent button/text voting or text AI interaction. Shared AI speech remains a separate core integration requirement. | Confirmed (dependency constraint) |

## Purpose and scope

- **User need:** convoy members talk hands-free like a radio channel; the host can quiet the channel; decisions can still be discussed under Mute All; nobody's microphone ever opens on its own; and the whole app works without voice.
- **Actors:** members (listeners and speakers); host (enable/disable, Mute All); Cloud Functions (voice handlers issuing tokens and permissions; voting and assistant handlers adding exceptions); LiveKit Cloud (media and enforced publish permission); Secret Manager (LiveKit secret); Cloud Storage (AI speech, unrelated to voice).
- **Triggers:** member taps Join, Mute, or Unmute; host toggles Disable or Mute All; a voting round opens or closes; an AI session starts or closes; LiveKit unavailable or voice not shipped.
- **Preconditions:** member Active in the room; voice enabled by host; microphone permission requested only when a member first unmutes.
- **Postconditions:** members connected muted by default; publish permission always reflects `enabled AND (NOT muteAll OR exceptions non-empty)`; core voting, AI text, and AI speech unaffected by voice state.
- **Out of scope:** push-to-talk; recording (PRD §9); video; relaying Spotify or AI audio through the call; per-member speaking grants and an in-app request channel (U-29).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | `issueVoiceToken` requires active membership and `voice.enabled`; token identity = uid, room = `voice.livekitRoomName`, subscribe allowed, publish = current effective permission. LiveKit secret only in Secret Manager. | VOICE-01 | Voice handlers |
| R2 | Joining never opens the microphone; the member taps Unmute to publish. Speaking indicators come from LiveKit active-speaker events (verify at implementation). | VOICE-01, VOICE-04 | App |
| R3 | Individual mute/unmute is a local track action, allowed only while effective publish permission is true. | VOICE-02 | App + LiveKit |
| R4 | `updateSpeakingPermissions` (host, `requireHost`): `enabled` on/off and `muteAll` on/off. Disable removes participants and makes `issueVoiceToken` return `VOICE_DISABLED` (Proposed enforcement). Mute All sets publish false for non-host participants via the LiveKit server API; host keeps publish (Proposed). | VOICE-02, VOICE-03 | Voice handlers |
| R5 | Mute All is enforced by the provider permission, not by a UI icon; a modified client's publish attempt is rejected. Only the host lifts Mute All; request-to-speak channel and per-member grants are Decision required (U-29). | VOICE-03 | LiveKit permission |
| R6 | Exceptions are a set `voice/exceptions/{sessionKey}` (`round_{roundId}`, `ai_{sessionId}`). `startVote` and AI session start add a key; a round leaving Open/Awaiting Host and an AI session closing remove it. Effective permission is recomputed after each change; restrictions return only when the set is empty (PRD §8 overlap rule, ADR-05). | VOICE-04 | Voice handlers |
| R7 | Granting permission never publishes a track; withdrawing it unpublishes open microphone tracks. | VOICE-04 | LiveKit |
| R8 | No core command depends on voice state; voice hooks are skipped when voice is disabled or absent. AI speech uses Cloud Storage and device playback (AI-08), never LiveKit. The voice module can be excluded from a build (Proposed); the release lists Walkie-Talkie as validated or excluded (PRD §17). | VOICE-05 | Architecture, release gate |
| R9 | Host controls are large single-tap buttons (UX-04). | VOICE-02 | App |

## Happy-path sequence

One voice session covering all five requirements: joining muted, individual mute, Mute All enforcement, overlapping voting and AI exceptions without opening microphones, disabling voice, and core features continuing without it.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant HA as Host app
    participant VH as Voice handlers
    participant CH as Voting and assistant handlers
    participant DB as RTDB
    participant LK as LiveKit Cloud
    participant ST as Cloud Storage
    Note over M,LK: VOICE-01 join a group call without push-to-talk
    M->>MA: Join Walkie-Talkie
    MA->>VH: issueVoiceToken(roomId)
    alt active member and voice enabled
        VH-->>MA: participant token (subscribe, publish per effective permission)
        MA->>LK: connect with microphone muted
        LK-->>MA: remote audio, active speakers, speaking indicators
    else voice disabled or member not active
        VH-->>MA: VOICE_DISABLED or NOT_ACTIVE_MEMBER
    end
    Note over M,LK: VOICE-02 individual mute while no restriction
    M->>MA: tap Unmute
    MA->>LK: publish microphone track
    M->>MA: tap Mute
    MA->>LK: mute own track
    Note over HA,LK: VOICE-03 host activates Mute All
    HA->>VH: updateSpeakingPermissions(muteAll on)
    VH->>DB: voice.muteAll true
    VH->>LK: publish false for non-host participants
    M->>MA: tap Unmute
    MA->>LK: publish microphone track
    LK-->>MA: rejected, muted by host, request access when safely stopped
    Note over CH,LK: VOICE-04 temporary permission for overlapping voting and AI sessions
    CH->>VH: add exception ai_s1 (AI session started)
    VH->>DB: exceptions ai_s1
    VH->>LK: publish true, microphones stay muted
    CH->>VH: add exception round_r1 (round opened)
    VH->>DB: exceptions ai_s1, round_r1
    opt member chooses to speak
        M->>MA: tap Unmute
        MA->>LK: publish track
    end
    CH->>VH: remove round_r1 (round closed)
    VH->>DB: exceptions ai_s1, set not empty, keep permission
    CH->>VH: remove ai_s1 (AI session closed)
    VH->>DB: exceptions empty
    VH->>LK: publish false, Mute All restored, open tracks unpublished
    Note over HA,ST: VOICE-05 voice disabled, core features continue
    HA->>VH: updateSpeakingPermissions(enabled off)
    VH->>DB: voice.enabled false
    VH->>LK: remove participants
    MA->>CH: castVote(accept) by button, sendAssistantMessage(text)
    CH->>CH: voice disabled, skip speaking exceptions
    MA->>CH: getAssistantSpeech
    CH-->>MA: signed URL
    MA->>ST: download and play AI speech
```

## Requirement-focused system architecture

Whole voice slice: backend-issued tokens and server-side permissions on LiveKit, an exception set fed by voting and AI sessions, and core paths that bypass voice entirely.

```mermaid
flowchart LR
    subgraph Device["Member and host devices (untrusted)"]
        Panel["Walkie-Talkie panel: Join, Mute, Unmute, speaking indicators"]
        SDK["LiveKit Android SDK"]
        HostC["Host controls: Disable voice, Mute All"]
        Core["Vote buttons, AI text, AI speech player"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Tok["Voice handlers: issueVoiceToken"]
        Perm["Voice handlers: updateSpeakingPermissions, recompute permission"]
        CoreFn["Voting and assistant handlers"]
        Sec["Secret Manager: LiveKit key and secret"]
        Voice[("RTDB: rooms/r/voice: enabled, muteAll, exceptions")]
        ST[("Cloud Storage: AI speech")]
    end
    subgraph Providers["External providers"]
        LK["LiveKit Cloud: media and publish permission"]
    end
    Panel -->|"join request"| Tok
    Voice -->|"effective permission inputs"| Tok
    Sec -->|"secret"| Tok
    Tok -->|"participant token"| SDK
    Panel -->|"mute or publish own track"| SDK
    SDK -->|"audio media"| LK
    LK -->|"remote audio, speaker events, permission changes"| SDK
    HostC -->|"enable, Mute All"| Perm
    CoreFn -->|"add or remove round and AI exception keys"| Perm
    Perm -->|"enabled, muteAll, exceptions"| Voice
    Sec -->|"secret"| Perm
    Perm -->|"participant permissions, removal"| LK
    Core -->|"castVote, sendAssistantMessage, getAssistantSpeech"| CoreFn
    CoreFn -->|"speech objects"| ST
    ST -->|"signed URL audio, not via LiveKit"| Core
```

## State and data

| Data | Where | Kind | Writer | Retention | Requirement |
| --- | --- | --- | --- | --- | --- |
| VOICE_STATE: `enabled`, `muteAll`, `livekitRoomName` | `rooms/{r}/voice` | Canonical for permissions | Voice handlers | Deleted at room end | VOICE-01, 02, 03 |
| SPEAKING_EXCEPTION: `exceptions/{round_x or ai_x}: true` | `rooms/{r}/voice/exceptions` | Canonical set | Voice handlers (from voting/assistant hooks) | Cleared as sessions end; room end clears all | VOICE-04 |
| Individual microphone choice | Member device (and LiveKit track state) | Device-local | Member | Session | VOICE-02, 04 |
| Participant token | Member device | Short-lived credential | Voice handlers | Expires; reissued on request | VOICE-01 |
| Call audio | LiveKit media | Live, never recorded | — | Not stored (PRD §9) | VOICE-01 |

Effective member publish permission = `enabled AND (NOT muteAll OR exceptions non-empty)` ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)). Readable by active members; written only by the backend. Entity detail: [03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| LiveKit unavailable | VOICE-01, 05 | Panel shows unavailable; voting, AI, SOS unaffected | RTDB voice state |
| Token expired | VOICE-01 | Request a new token | — |
| Microphone permission denied | VOICE-01, 02 | Listen-only; buttons and text remain | — |
| Member leaves room | VOICE-01 | Token not reissued; backend may remove participant (Proposed) | — |
| Non-host changes permissions | VOICE-02 | `NOT_HOST` | Unchanged |
| LiveKit permission update fails | VOICE-02, 04 | RTDB written after LiveKit success, or retried; RTDB set is the recompute source (Proposed) | RTDB voice state |
| Modified client ignores Mute All | VOICE-03 | LiveKit rejects publish | Restricted |
| Token issued before Mute All | VOICE-03 | Server-side permission update applies to the live participant | Restricted |
| Host offline with Mute All on | VOICE-03 | Members stay muted except during voting/AI exceptions | Restricted |
| Exception removed twice / round in room without voice | VOICE-04 | Idempotent set removal / exception skipped | Correct set |
| Stale exception after a crash | VOICE-04 | Round finalization re-removes; room end clears all (Proposed) | Correct set |
| Voice excluded from release | VOICE-05 | Release notes state the exclusion | No voice |

## Interfaces and contracts

| Command / interface | Caller | Purpose | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| `issueVoiceToken(roomId)` | Active member | LiveKit participant token | `VOICE_DISABLED`, `NOT_ACTIVE_MEMBER` | VOICE-01 |
| `updateSpeakingPermissions(enabled?, muteAll?)` | Host | Disable voice, Mute All | `NOT_HOST` | VOICE-02, 03 |
| `updateSpeakingPermissions` internal add/remove exception | Voting and assistant handlers | Temporary permission | idempotent | VOICE-04 |
| LiveKit server API (tokens, participant permissions, removal) | Backend | Enforce permissions | provider errors | VOICE-01 to 04 (I-20) |
| LiveKit Android SDK (connect, publish, mute, speaker events) | App | Media | — | VOICE-01, 02 |
| `castVote`, `sendAssistantMessage`, `getAssistantSpeech` | Members | Core paths without voice | as voting/AI | VOICE-05 |

Full contracts: [04 §10 optional voice](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships), [04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| VOICE-01 | AT-21 | Device: three phones in a call; joining leaves the microphone muted; speaking indicators shown |
| VOICE-02 | AT-21 | Emulator (LiveKit stubbed, labelled): non-host rejected; device: host disable enforced |
| VOICE-03 | AT-21 | Device: debug build cannot publish during Mute All |
| VOICE-04 | AT-22 | Unit: effective-permission function over set operations including overlap; device: no track published until tap; restrictions return after both sessions end |
| VOICE-05 | AT-26 | Build without voice module completes voting, AI text, duration selection, host closure, SOS; AI speech plays from Storage |

## Open questions and feasibility gates

- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources) voice provider: PRD says open, Stack recommends LiveKit.
- [U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns) request-to-speak channel and per-member grants.
- [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns) when an AI session ends (needed to remove its exception).
- [ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions) exception-set model.
- Whether the host keeps publish permission during Mute All (Proposed yes); Walkie-Talkie inclusion in the release (optional, PRD §17).
