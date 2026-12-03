# MUSIC-03 — Members choose how they listen

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-03 |
| Category | Spotify playlist and music |
| PRD source | §6.7 |
| Requirement text | "Let members choose whether to listen on their phones, mute group music, or use their own playlist. Exact playback synchronization is not required." |
| Status | **Confirmed** intent. Host-controlled listening on members' phones is **not demonstrated**; working design is the [MUSIC-06](MUSIC-06.md) fallback (**Feasibility gate S3**, [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** each member decides whether group music plays for them.
- **Actors:** member app, member's Spotify app.
- **Trigger:** member opens the music panel.
- **Preconditions:** member Active; host music metadata present (optional).
- **Postconditions:** member's choice stored locally and applied on that device only.
- **Out of scope:** synchronized playback; host credentials on member phones; relaying audio through LiveKit (PRD §10).

## Rules and authorization

- Choice is **device-local** (`listen`, `mute`, `own`) and never written to RTDB.
- `listen` (under MUSIC-06): opens the shared playlist in the member's own Spotify app with their own account.
- `mute`: hides group-music prompts and does not open Spotify (Proposed meaning of "mute group music" under MUSIC-06).
- `own`: the member uses their own Spotify independently; the app shows host metadata only if they want.
- No member choice changes shared control ([MUSIC-02](MUSIC-02.md)).

## Happy-path sequence

Member selects one of three listening options.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant DB as RTDB
    participant MS as Member's Spotify app
    DB-->>MA: rooms/r/music metadata (playlistUrl, track)
    M->>MA: open music panel
    alt Listen
        M->>MA: Listen
        MA->>MA: save choice listen (local)
        MA->>MS: open playlistUrl with own account
        MS-->>M: plays independently, not synchronized
    else Mute group music
        M->>MA: Mute
        MA->>MA: save choice mute, hide prompts
    else Own playlist
        M->>MA: Use my own
        MA->>MA: save choice own
    end
```

## Requirement-focused system architecture

Choice and playback stay on the member device.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Music[("RTDB: rooms/r/music")]
    end
    subgraph Member["Member device"]
        Panel["Music panel"]
        Pref["Local preference store"]
        MS["Member's Spotify app"]
    end
    Music -->|"metadata, playlist link"| Panel
    Panel -->|"listen, mute, own"| Pref
    Panel -->|"open playlist (listen)"| MS
    Pref -.->|"never synced"| Music
```

## State and data

- Device-local preference only ([03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared)); MUSIC_STATE read-only.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Spotify not installed on member phone | Offer install link or mute (Proposed) |
| Free account limits | Recorded in S3; no claim of host-controlled listening |
| No host metadata | Panel shows "host music not active" |

## Interfaces and contracts

- Read `rooms/{r}/music` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)); Android intent to open Spotify (device).

## Acceptance and test traceability

- **AT-19** (direct): members' local listening choices do not take over shared control; listening demonstrated with the validated design.
- Device (S3): free and Premium member accounts open the shared playlist.

## Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
