# VOICE-01 — Walkie-Talkie group call without push-to-talk

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-01 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §4.1 (optional after core) |
| Requirement text | "Implement Walkie-Talkie, if included, as a group call without push-to-talk. Members join, speak while unmuted, and see speaking indicators." |
| Status | **Confirmed, optional feature.** Provider: LiveKit **Proposed** by the Stack; PRD says provider open ([C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources)). |

## Purpose and scope

- **User need:** talk to the convoy hands-free like a radio channel, without holding a button.
- **Actors:** members, Cloud Functions (voice), LiveKit Cloud.
- **Trigger:** member taps Join Walkie-Talkie.
- **Preconditions:** voice enabled by host; member Active; microphone permission requested only when the member first unmutes.
- **Postconditions:** member connected to the room's audio channel, subscribed to others, muted until they choose to unmute; speaking indicators visible.
- **Out of scope:** push-to-talk; recording (PRD §9); video.

## Rules and authorization

- `issueVoiceToken` requires `requireActiveMember` and `voice.enabled`; LiveKit token identity = uid, room = `voice.livekitRoomName`, subscribe allowed, publish per effective permission ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- LiveKit API secret only in Secret Manager.
- Joining never activates the microphone; the member taps unmute (rule 12).
- Speaking indicators from LiveKit active-speaker events (provider capability verified at implementation).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- VOICE_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); microphone choice device-local; no audio stored.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit unavailable | Panel shows unavailable; core features unaffected ([VOICE-05](VOICE-05.md)) |
| Token expired | Request a new token |
| Microphone permission denied | Listen-only; buttons and text remain |
| Member leaves room | Token not reissued; backend may remove participant (Proposed) |

## Interfaces and contracts

- `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); LiveKit Android SDK and access tokens (I-20).

## Acceptance and test traceability

- **AT-21** (direct): if Walkie-Talkie ships, members talk without holding a button, see speaking state, and use mute controls.
- Device: three phones in a call; join leaves mic muted.

## Open questions and feasibility gates

- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources) provider choice; inclusion in release (optional).
