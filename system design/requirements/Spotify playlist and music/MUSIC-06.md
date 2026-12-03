# MUSIC-06 — Members listen through their own Spotify app

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-06 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10; §16 D-06 |
| Requirement text | "Members listen by opening the shared playlist in their own Spotify app with their own account. The host's current track and playback state are shown to members as metadata. This is a fallback relative to the MUSIC-03 intent of host-controlled listening." |
| Status | **Adopted default; requires product acceptance after S3** ([DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** members can hear the convoy's playlist without sharing the host's account.
- **Actors:** host app, members' apps, members' Spotify apps, RTDB.
- **Trigger:** host plays the shared playlist; member taps Listen.
- **Preconditions:** host connected ([MUSIC-01](MUSIC-01.md)); member has Spotify installed.
- **Postconditions:** members see host's current track and play state; members who choose Listen play the playlist on their own account, unsynchronized.
- **Out of scope:** synchronized playback; host-controlled playback on member phones.

## Rules and authorization

- Host app mirrors `trackName`, `artistName`, `isPlaying`, `playlistUrl`, `updatedAt` to `rooms/{r}/music` (host-only write).
- Members open `playlistUrl` in their Spotify app; their playback is independent of the host's.
- Host tokens remain on the host device (Stack §9.2).
- Spotify development mode limits API access to allow-listed users; this affects the host only, since members do not call the Web API (**Assumption**, verify in S3).

## Happy-path sequence

Host plays; member sees metadata and opens the playlist in their own Spotify.

```mermaid
sequenceDiagram
    participant HA as Host app
    participant HS as Host Spotify app
    participant DB as RTDB
    participant MA as Member app
    participant MS as Member Spotify app
    HA->>HS: App Remote play shared playlist
    HS-->>HA: player state (track, playing)
    HA->>DB: rooms/r/music metadata
    DB-->>MA: now playing (host)
    MA->>MS: open playlistUrl (member taps Listen)
    MS-->>MA: member playback on own account
    loop host changes track
        HS-->>HA: new state
        HA->>DB: update metadata
        DB-->>MA: updated now playing
    end
```

## Requirement-focused system architecture

Two independent playback paths joined only by metadata.

```mermaid
flowchart LR
    subgraph Host["Host device"]
        HA["Host music controls"]
        HS["Host Spotify app"]
    end
    subgraph GCP["Trusted backend"]
        Music[("RTDB: rooms/r/music")]
    end
    subgraph Member["Member device"]
        MA["Now playing panel"]
        MS["Member Spotify app: own account"]
    end
    HA -->|"App Remote control"| HS
    HS -->|"player state"| HA
    HA -->|"metadata write"| Music
    Music -->|"metadata read"| MA
    MA -->|"open playlistUrl"| MS
```

## State and data

- MUSIC_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); member listening choice device-local.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member on free account | Behaviour recorded in S3; no promise of identical tracks or order |
| Host offline | Metadata stale with timestamp |
| Product rejects fallback | Label "member listening not validated" ([MUSIC-05](MUSIC-05.md)) |

## Interfaces and contracts

- Host music write; member read ([04 §8](../../04-interfaces-and-command-contracts.md#8-music), [04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-38** (direct): a member listens through their own Spotify app while host's track metadata is visible; product acceptance recorded.
- S3 device test with free and Premium member accounts.

## Open questions and feasibility gates

- [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); S3.
