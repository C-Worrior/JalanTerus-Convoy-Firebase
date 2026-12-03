# VOTE-05 — Finite deadline, default 30 seconds, proposer-selected mode and duration

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-05 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 7 in §5.1; §16 D-04 |
| Requirement text | "Give every round a finite deadline, defaulting to 30 seconds. Support selecting another duration before opening the round through voice and on-screen controls. **Adopted default:** the proposer selects the mode (Timed or Free Control) and a duration from 15 to 120 seconds before opening." |
| Status | **Confirmed** + **Adopted default**. **Feasibility gate S5** (task timing). Voice path **Decision required** ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** quick decisions with a predictable end; flexibility for longer discussions.
- **Actors:** proposer (member or the assistant core), Cloud Functions, Cloud Tasks.
- **Trigger:** proposer opens the propose sheet.
- **Preconditions:** as [VOTE-01](VOTE-01.md).
- **Postconditions:** round stores `mode`, `durationSec`, `openedAt`, `expiresAt = openedAt + durationSec`; finalizer enqueued.
- **Out of scope:** indefinitely open rounds (PRD §4.2); changing duration after opening.

## Rules and authorization

- `durationSec` integer 15-120 inclusive; default 30 if omitted. Out of range -> `INVALID_DURATION` (AT-10).
- Mode `timed` or `free`; Free Control still has this finite deadline ([VOTE-06](VOTE-06.md)).
- `openedAt` and `expiresAt` use server time. The Android countdown is display-only, derived from `expiresAt` and the RTDB server-time offset (Proposed).
- On-screen controls: preset buttons (for example 15, 30, 60, 120) and a stepper, single-tap, no typing ([UX-04](../Non-voice%20interaction/UX-04.md)).
- Voice selection maps a spoken duration to the same field through a deterministic grammar after speech-to-text; mechanism **Decision required** ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- AI proposals use the default duration unless a member selects otherwise (**Proposed**).

## Happy-path sequence

Proposer picks Free Control and 60 seconds by button or voice; backend fixes the deadline.

```mermaid
sequenceDiagram
    actor P as Proposer
    participant PA as Proposer app
    participant SR as Speech recognizer (TBD)
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant TQ as Cloud Tasks
    alt on-screen
        P->>PA: tap Free Control, tap 60 s
    else voice
        P->>PA: say "sixty seconds"
        PA->>SR: audio
        SR-->>PA: transcript, grammar maps to 60
    end
    PA->>Fn: startVote(change, mode free, durationSec 60)
    alt 15 to 120 seconds
        Fn->>DB: round openedAt now, expiresAt now plus 60 s
        Fn->>TQ: enqueue finalizeVote at expiresAt
        Fn-->>PA: roundId, expiresAt
        PA->>PA: countdown from expiresAt with server offset
    else out of range
        Fn-->>PA: invalid-argument INVALID_DURATION
    end
```

## Requirement-focused system architecture

Duration is chosen on the device, validated and fixed in the backend, enforced by server time.

```mermaid
flowchart LR
    subgraph Device["Proposer device"]
        Sheet["Propose sheet: mode and duration buttons"]
        Voice["Voice input (optional, TBD)"]
        Count["Countdown display"]
    end
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Meta[("RTDB: rounds/id/meta: mode, durationSec, expiresAt")]
        TQ["Cloud Tasks: vote-finalize queue"]
    end
    Voice -->|"parsed duration"| Sheet
    Sheet -->|"startVote(mode, durationSec)"| Start
    Start -->|"server openedAt, expiresAt"| Meta
    Start -->|"task at expiresAt"| TQ
    Meta -->|"expiresAt"| Count
```

## State and data

- ROUND fields `mode`, `durationSec`, `openedAt`, `expiresAt` ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Client clock changed | No effect; countdown uses server offset; votes judged by server |
| Task late or never runs | Lazy finalization; votes after `expiresAt` rejected regardless (S5) |
| Voice not recognized | Buttons remain; no default change without confirmation |
| Duration omitted | 30 s |

## Interfaces and contracts

- `startVote(mode, durationSec)`; `finalizeVote` task ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-10** (direct): default closes after 30 s; custom 15-120 retained; outside bounds rejected; Free Control expires without DONE VOTE; tested with clients disconnected and a changed client clock.
- Unit: bounds 14/15/120/121; default.
- Emulator/S5: delay distribution; vote at `expiresAt + ε` rejected before task runs.

## Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice path; S5.
