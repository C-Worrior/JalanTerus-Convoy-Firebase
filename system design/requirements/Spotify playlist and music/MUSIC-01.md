# MUSIC-01 — Host manages the shared playlist and playback

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-01 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10 Spotify boundary |
| Requirement text | "Let the host manage the shared playlist and group playback through the host's Spotify account." |
| Status | **Confirmed** product intent. **Feasibility gate S3.** |

## Purpose and scope

- **User need:** the host runs the convoy's music from their own Spotify.
- **Actors:** host, host's Spotify app (App Remote), Spotify Accounts and Web API, RTDB.
- **Trigger:** host taps Connect Spotify in the room.
- **Preconditions:** host has Spotify installed; Premium for playback control (verify in S3); host is an allow-listed tester while the Spotify app is in development mode (Stack §9.2).
- **Postconditions:** host can edit the shared playlist and control playback; track metadata mirrored to `rooms/{r}/music`.
- **Out of scope:** backend Spotify calls; sharing host tokens; synchronized playback.

## Rules and authorization

- Authorization Code with PKCE on the host phone; no client secret in the APK (Stack §9.2).
- Host tokens stay on the host device (Proposed: encrypted local storage); never in RTDB or the backend.
- Only the host app writes `rooms/{r}/music` (Rules: `auth.uid == meta.hostUid`); fields limited to metadata ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).
- Spotify API calls and scopes are taken from current Spotify documentation at implementation; none assumed here.

## Happy-path sequence

Host connects Spotify, starts the playlist, and mirrors metadata.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant SA as Spotify Accounts
    participant WA as Spotify Web API
    participant SP as Spotify app (App Remote)
    participant DB as RTDB
    H->>HA: Connect Spotify
    HA->>SA: authorize with PKCE
    SA-->>HA: access and refresh token (kept on device)
    HA->>WA: create or select shared playlist
    WA-->>HA: playlist id and link
    HA->>SP: connect App Remote, play playlist
    alt playback starts
        SP-->>HA: player state (track, playing)
        HA->>DB: rooms/r/music {playlistUrl, trackName, artistName, isPlaying}
    else not Premium or Spotify unavailable
        SP-->>HA: error
        HA-->>H: music unavailable, other features unaffected
    end
```

## Requirement-focused system architecture

All Spotify traffic stays on the host phone; only metadata is shared.

```mermaid
flowchart LR
    subgraph Host["Host device"]
        HA["MusicRepository"]
        Tok["Encrypted token store"]
        SP["Spotify app: App Remote"]
    end
    subgraph Providers["Spotify"]
        SA["Accounts: PKCE"]
        WA["Web API: playlist, player"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Rules: host-only music write"]
        Music[("RTDB: rooms/r/music")]
    end
    HA -->|"PKCE authorize"| SA
    SA -->|"tokens"| Tok
    Tok -->|"bearer token"| HA
    HA -->|"playlist edits"| WA
    HA -->|"play, pause, skip"| SP
    SP -->|"player state"| HA
    HA -->|"metadata mirror"| Rules
    Rules -->|"valid write"| Music
```

## State and data

- MUSIC_STATE (mirror of host device state); tokens device-local on host only.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Authorization fails | Explain; navigation, voting, SOS unaffected (PRD §13) |
| Host not Premium | Playback control limits recorded in S3; no fake playback |
| Token expires | Refresh on device |
| Host offline | Metadata stale; members see last update time (Proposed) |

## Interfaces and contracts

- Spotify Accounts (PKCE), Web API, App Remote (I-14, I-15); host music write ([04 §8](../../04-interfaces-and-command-contracts.md#8-music), [04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-19** (direct): only the host edits the playlist or applies playback changes; listening demonstrated with the validated design.
- S3: Premium host authorizes, edits playlist, plays/pauses/skips.
- Rules: non-host music write denied.

## Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
