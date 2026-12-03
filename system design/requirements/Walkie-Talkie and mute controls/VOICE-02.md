# VOICE-02 — Individual mute; host can disable voice or Mute All

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-02 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8 |
| Requirement text | "Allow individual mute/unmute when host restrictions are inactive. Let the host disable the feature or activate Mute All." |
| Status | **Confirmed, optional feature.** Provider per [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources). |

## Purpose and scope

- **User need:** members control their own mic; the host can quiet or turn off the channel.
- **Actors:** members, host, Cloud Functions (voice), LiveKit Cloud.
- **Trigger:** member toggles mute; host toggles Disable or Mute All.
- **Preconditions:** member in the call ([VOICE-01](VOICE-01.md)).
- **Postconditions:** member mute state changes locally; host actions update `voice` state and LiveKit permissions server-side.
- **Out of scope:** forcing anyone's microphone on.

## Rules and authorization

- Individual mute/unmute is a local track action, allowed when effective publish permission is true.
- `updateSpeakingPermissions` (host): `enabled` on/off, `muteAll` on/off; requires `requireHost`.
- Disable: `voice.enabled = false`; backend removes participants from the LiveKit room and `issueVoiceToken` returns `VOICE_DISABLED` (Proposed enforcement).
- Mute All: backend sets publish permission false for non-host participants via LiveKit server API (Proposed: host keeps publish permission); [VOICE-03](VOICE-03.md) covers enforcement details.
- Host controls single-tap ([UX-04](../Non-voice%20interaction/UX-04.md)).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- VOICE_STATE `enabled`, `muteAll`; member mic choice device-local ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit permission update fails | RTDB state not committed or retried (Proposed: write RTDB after LiveKit success); host sees error |
| Non-host calls | `NOT_HOST` |
| Host offline | Restrictions stay as last set |

## Interfaces and contracts

- `updateSpeakingPermissions`, `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); LiveKit participant management (I-20).

## Acceptance and test traceability

- **AT-21** (direct): mute controls work; host Mute All blocks self-unmute; host disable is enforced.
- Emulator: non-host call rejected (LiveKit stubbed, labelled).
- Device: modified client cannot publish during Mute All.

## Open questions and feasibility gates

- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources); whether the host keeps publish during Mute All (Proposed yes).
