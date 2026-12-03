# MUSIC-04 — Song requests by voice; only the host applies them

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-04 |
| Category | Spotify playlist and music |
| PRD source | §6.7 |
| Requirement text | "Members may request a song change through group voice when available; only the host may apply it. A human request is not permission for a member or AI to control Spotify directly." |
| Status | **Confirmed.** Depends on optional Walkie-Talkie ([VOICE-01](../Walkie-Talkie%20and%20mute%20controls/VOICE-01.md)). This is mainly a **permission constraint**. |

## Purpose and scope

- **User need:** members can ask for a song without gaining control.
- **Actors:** member, host, Walkie-Talkie (optional), host's Spotify.
- **Trigger:** member speaks a request in the group call.
- **Preconditions:** Walkie-Talkie available and the member allowed to speak ([VOICE-03](../Walkie-Talkie%20and%20mute%20controls/VOICE-03.md)).
- **Postconditions:** playback changes only if the host acts.
- **Out of scope:** an in-app song request feature (not specified); AI controlling Spotify.

## Rules and authorization

- No command, API, or RTDB path lets a member or the assistant change Spotify playback or the playlist.
- The assistant has no Spotify integration; spoken music requests to the AI are not acted on (Proposed reply: "ask the host").
- Without Walkie-Talkie, there is no specified in-app request channel; members ask in person.

## Happy-path sequence

A spoken request travels through the call; the host decides.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant LK as LiveKit Cloud
    participant HA as Host app
    actor H as Host
    participant SP as Host Spotify app
    M->>MA: unmute (if permitted), "Can we play song X?"
    MA->>LK: audio track
    LK-->>HA: audio
    HA-->>H: hears request
    alt host agrees
        H->>HA: search and add or play song X
        HA->>SP: App Remote play / Web API add
    else host declines
        Note over H: no change
    end
    Note over MA,SP: no member or AI path to Spotify exists
```

## Requirement-focused system architecture

The only control edge to Spotify originates from the host's tap.

```mermaid
flowchart LR
    subgraph Member["Member device"]
        Mic["Walkie-Talkie mic (optional)"]
    end
    subgraph Providers["External"]
        LK["LiveKit Cloud"]
        SpotAPI["Spotify"]
    end
    subgraph Host["Host device"]
        Ear["Call audio"]
        HC["Host music controls"]
    end
    subgraph GCP["Trusted backend"]
        Asst["Assistant handlers: no Spotify access"]
    end
    Mic -->|"spoken request"| LK
    LK -->|"audio"| Ear
    Ear -->|"host decides"| HC
    HC -->|"play or add"| SpotAPI
    Asst -.->|"no control path"| SpotAPI
```

## State and data

- No new data. Voice audio is not recorded (PRD §9).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Walkie-Talkie not shipped or disabled | No in-app request channel (scope as specified) |
| Mute All active | Member cannot speak; request later ([VOICE-03](../Walkie-Talkie%20and%20mute%20controls/VOICE-03.md)) |
| Spotify unavailable on host | Host cannot apply; nothing else affected |

## Interfaces and contracts

- None new. Relies on VOICE commands ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)) and host Spotify controls.

## Acceptance and test traceability

- **AT-20** (direct): a member can request music through available group voice, but the request itself does not change playback.
- Code review: no Spotify calls outside the host-gated music repository; assistant module has no Spotify client.

## Open questions and feasibility gates

- Voice provider [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources); Walkie-Talkie inclusion.
