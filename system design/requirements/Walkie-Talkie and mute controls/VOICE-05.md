# VOICE-05 — Walkie-Talkie is optional and never blocks core tasks

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-05 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §4.1; §11 failure isolation |
| Requirement text | "Keep Walkie-Talkie optional after core features. Its absence must not prevent button/text voting or text AI interaction. Shared AI speech remains a separate core integration requirement." |
| Status | **Confirmed.** This is a **dependency constraint**. |

## Purpose and scope

- **User need:** the app works fully without the group call.
- **Actors:** member app, voting and assistant handlers, Cloud Storage.
- **Trigger:** voice not shipped, disabled by host, or LiveKit unavailable.
- **Preconditions:** none.
- **Postconditions:** voting, AI text interaction, and shared AI speech operate normally.
- **Out of scope:** voice features themselves.

## Rules and authorization

- No core command depends on voice state; voice hooks in `startVote` and the assistant are skipped when voice is disabled or absent.
- Shared AI speech uses Cloud Storage and device playback ([AI-08](../AI%20destination%20assistant/AI-08.md)), never LiveKit.
- Release must list Walkie-Talkie as validated or excluded (PRD §17).
- The voice module is a separate feature package so it can be excluded from a build (Proposed).

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- No voice state required; VOICE_STATE absent or `enabled = false`.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| LiveKit outage mid-trip | Voice panel unavailable; voting/AI/SOS unaffected ([06 §6](../../06-reliability-performance-and-observability.md#6-provider-outage-isolation)) |
| Voice excluded from release | Release notes state exclusion |

## Interfaces and contracts

- `castVote`, `sendAssistantMessage`, `getAssistantSpeech` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

## Acceptance and test traceability

- **AT-26** (direct): an absent optional group call does not block voting, AI text interaction, duration selection, host closure, and SOS.
- Build test: app variant without voice module passes core flows (Proposed).

## Open questions and feasibility gates

- Walkie-Talkie inclusion decision for the release; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).
