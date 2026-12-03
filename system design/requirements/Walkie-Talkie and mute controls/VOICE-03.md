# VOICE-03 — Mute All prevents self-unmute

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-03 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8 |
| Requirement text | "While Mute All is active, prevent member self-unmute. Only the host can restore access, except for the temporary voting/AI-session permission below. Members should request access when their vehicle is safely stopped." |
| Status | **Confirmed, optional feature.** Request mechanism **Decision required** ([U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** the host can enforce quiet; members cannot bypass it with a modified client.
- **Actors:** members, host, Cloud Functions, LiveKit Cloud.
- **Trigger:** Mute All active and a member tries to unmute.
- **Preconditions:** voice enabled, `muteAll = true`, exceptions empty.
- **Postconditions:** member cannot publish audio; only host action (or a voting/AI exception, [VOICE-04](VOICE-04.md)) restores publishing.
- **Out of scope:** auto-unmuting anyone.

## Rules and authorization

- Enforcement is server-side: LiveKit participant publish permission false, plus tokens issued with publish false while effective permission is false. A UI icon alone is insufficient (Stack §9.3).
- Effective permission = `enabled AND (NOT muteAll OR exceptions non-empty)` ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Restoring: host turns Mute All off. Per-member grants and the in-app "request to speak" channel are not specified ([U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); this design shows a request button as **Proposed** only.
- The app reminds members to request access only when safely stopped (PRD text).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- VOICE_STATE `muteAll`, `exceptions` ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Modified client ignores UI | LiveKit rejects publish |
| Token issued before Mute All | Server-side permission update applies to the live participant |
| Host offline with Mute All on | Members stay muted except during voting/AI exceptions |

## Interfaces and contracts

- `updateSpeakingPermissions`, `issueVoiceToken` ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)).

## Acceptance and test traceability

- **AT-21** (direct): host Mute All blocks self-unmute.
- Device: attempt publish from a debug build during Mute All; verify rejection.

## Open questions and feasibility gates

- [U-29](../../09-decisions-and-open-questions.md#newly-identified-unknowns) request and per-member grant; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).
