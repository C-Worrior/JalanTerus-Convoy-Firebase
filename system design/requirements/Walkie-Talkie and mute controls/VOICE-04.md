# VOICE-04 — Temporary speaking permission during voting and AI sessions

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOICE-04 |
| Category | Walkie-Talkie and mute controls |
| PRD source | §6.8; §8 engineering rules; journey §7.4 steps 6-7 |
| Requirement text | "During voting or AI suggestion sessions, temporarily permit all members to speak. Preserve their choice to remain muted; do not automatically open microphones. Restore previous settings after the applicable session ends." |
| Status | **Confirmed, optional feature.** Overlap rule from PRD §8. |

## Purpose and scope

- **User need:** the group can discuss a decision even under Mute All, without anyone's mic opening on its own.
- **Actors:** voting and assistant handlers, voice handlers, LiveKit Cloud.
- **Trigger:** a round opens or an AI session starts; a round reaches a terminal state or an AI session closes.
- **Preconditions:** voice enabled.
- **Postconditions:** while any exception exists, members have publish permission but remain muted until they tap; when the last exception ends, prior restrictions return.
- **Out of scope:** changing members' individual mute choices.

## Rules and authorization

- Exception set `voice/exceptions/{sessionKey}` with keys `round_{roundId}` and `ai_{sessionId}` ([ADR-05](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- Added by `startVote` and AI session start; removed when the round leaves Open/Awaiting Host and when the AI session closes ([U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Effective permission recomputed after each add/remove; restrictions return only when the set is empty (PRD §8 overlap rule).
- Granting permission never publishes a track; when permission is withdrawn, the provider unpublishes any open microphone tracks.

## Happy-path sequence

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

## Requirement-focused system architecture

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

## State and data

- SPEAKING_EXCEPTION set within VOICE_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Remove called twice | Idempotent set removal |
| Round in a room without voice | Exception skipped |
| LiveKit update fails | Retry; RTDB set remains source of truth for recompute (Proposed) |
| Stale exception (crash) | Room end clears all; round finalization re-removes (Proposed) |

## Interfaces and contracts

- `updateSpeakingPermissions` internal add/remove ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)); hooks in `startVote`, finalizer, assistant.

## Acceptance and test traceability

- **AT-22** (direct): voting/AI temporarily permits speaking without opening microphones; previous settings return, including overlapping sessions.
- Unit: effective-permission function over set operations.
- Device: verify no track publishes until tap.

## Open questions and feasibility gates

- [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns) AI session end; [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources).
