# MUSIC-02 — Only the host controls the shared music

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-02 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §5.2 permission matrix |
| Requirement text | "Only the host may add, remove, reorder, play, pause, skip, or change tracks in the shared experience." |
| Status | **Confirmed.** Playlist-permission behaviour verified in **Feasibility gate S3**. This is a **permission constraint**. |

## Purpose and scope

- **User need:** one person controls the music; no tug-of-war while driving.
- **Actors:** host, members, Security Rules, Spotify.
- **Trigger:** any attempt to change the shared playlist or playback.
- **Preconditions:** host connected Spotify ([MUSIC-01](MUSIC-01.md)).
- **Postconditions:** only host actions take effect.
- **Out of scope:** members' own Spotify playback ([MUSIC-03](MUSIC-03.md)).

## Rules and authorization

- Enforcement layers: (1) Spotify credentials exist only on the host phone; (2) `rooms/{r}/music` writable only by the host; (3) member UI shows no controls; (4) the shared playlist is created non-collaborative so members cannot edit it through their own Spotify accounts (**Proposed**, verify in S3).
- Driver role, co-pilot role, and AI have no music authority (PRD §5.2, MUSIC-04).
- Host controls are large single-tap ([UX-04](../Non-voice%20interaction/UX-04.md)).

## Happy-path sequence

Host skips a track; a member's write and edit attempts fail.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant SP as Spotify app (App Remote)
    participant DB as RTDB with Rules
    participant MA as Member app
    participant MS as Member's Spotify app
    H->>HA: Skip
    HA->>SP: skip next
    SP-->>HA: new track state
    HA->>DB: rooms/r/music trackName, isPlaying
    DB-->>MA: metadata updated
    alt member app writes music state
        MA->>DB: set rooms/r/music
        DB-->>MA: PERMISSION_DENIED
    else member edits playlist in own Spotify
        MS->>MS: playlist not collaborative, edit unavailable (verify S3)
    end
```

## Requirement-focused system architecture

Control capability exists only where the host's credentials are.

```mermaid
flowchart LR
    subgraph Host["Host device"]
        HC["Host music controls"]
        SP["Spotify app: App Remote"]
    end
    subgraph Member["Member device"]
        MV["Music view: metadata only"]
    end
    subgraph GCP["Trusted backend"]
        Rules["Rules: write if auth.uid equals hostUid"]
        Music[("RTDB: rooms/r/music")]
    end
    subgraph Providers["Spotify"]
        PL["Shared playlist: non-collaborative"]
    end
    HC -->|"play, pause, skip"| SP
    HC -->|"add, remove, reorder"| PL
    HC -->|"metadata write"| Rules
    Rules -->|"allowed"| Music
    Music -->|"read"| MV
    MV -.->|"write denied"| Rules
```

## State and data

- MUSIC_STATE host-written; playlist owned by host's Spotify account.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member write | Denied by Rules |
| Host offline | No control by anyone else (no host transfer, ROOM-09) |
| Playlist collaborative by mistake | S3 check; host app sets non-collaborative when creating (Proposed) |

## Interfaces and contracts

- Host music write Rules ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)); Spotify Web API and App Remote on host device.

## Acceptance and test traceability

- **AT-19** (direct): only the host edits the playlist or applies play/pause/skip/track changes; members' local choices do not take over control.
- Rules tests: member and co-pilot writes denied.
- S3: member account cannot edit the shared playlist.

## Open questions and feasibility gates

- S3 playlist permissions.
