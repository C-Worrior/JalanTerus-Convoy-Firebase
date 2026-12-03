# Spotify playlist and music — feature design (MUSIC-01 to MUSIC-06)

Feature-level view of the whole music capability: one end-to-end sequence and one architecture diagram covering every music requirement. Detailed per-requirement designs are in this folder: [MUSIC-01](MUSIC-01.md) · [MUSIC-02](MUSIC-02.md) · [MUSIC-03](MUSIC-03.md) · [MUSIC-04](MUSIC-04.md) · [MUSIC-05](MUSIC-05.md) · [MUSIC-06](MUSIC-06.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | Spotify playlist and music |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.7; §5.2 permission matrix; §10 Spotify implementation boundary; §13; §16 D-06 |
| Stack source | [Stack.md](../../../Stack.md) §6 (music path and Rules), §9.2 (Spotify), §13 spike S3 |
| Overall status | Core product intent, **integration-gated (S3)**. Member listening uses the MUSIC-06 fallback, which still needs product acceptance (DR-06). |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| MUSIC-01 | Let the host manage the shared playlist and group playback through the host's Spotify account. | Confirmed intent; gate S3 |
| MUSIC-02 | Only the host may add, remove, reorder, play, pause, skip, or change tracks in the shared experience. | Confirmed (permission constraint); gate S3 for playlist permissions |
| MUSIC-03 | Let members choose whether to listen on their phones, mute group music, or use their own playlist. Exact playback synchronization is not required. | Confirmed intent; host-controlled listening not demonstrated; gate S3 |
| MUSIC-04 | Members may request a song change through group voice when available; only the host may apply it. A human request is not permission for a member or AI to control Spotify directly. | Confirmed; depends on optional Walkie-Talkie |
| MUSIC-05 | Treat cross-phone listening as an integration-gated requirement. Do not declare it implemented merely because track metadata or the host's player controls are displayed. | Confirmed (completion-criteria constraint); gate S3 |
| MUSIC-06 | Members listen by opening the shared playlist in their own Spotify app with their own account. The host's current track and playback state are shown to members as metadata. This is a fallback relative to MUSIC-03. | Adopted default; needs product acceptance after S3 (DR-06) |

## Purpose and scope

- **User need:** the host runs the convoy's music from their own Spotify; each member decides whether and how to listen; nobody else can take control.
- **Actors:** host (only controller); members (listeners); host's Spotify app (App Remote); Spotify Accounts and Web API; members' own Spotify apps; Security Rules; Walkie-Talkie (optional, for spoken requests); QA and product owner (S3 gate and acceptance).
- **Triggers:** host taps Connect Spotify; host edits the playlist or controls playback; host's player state changes; member chooses Listen, Mute, or Own; member asks for a song in the call; S3 spike and release review.
- **Preconditions:** host has Spotify installed (Premium for playback control, verify in S3) and is an allow-listed tester while the Spotify app is in development mode; members are Active in the room.
- **Postconditions:** host controls work on the host phone; `rooms/{r}/music` mirrors the host's track and play state; members' choices stay on their own phones; listening is claimed only for account types validated in S3.
- **Out of scope:** backend Spotify calls; sharing host tokens; synchronized playback (PRD §4.2); relaying Spotify audio through LiveKit; AI control of Spotify; an in-app song request feature (not specified).

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Spotify authorization uses Authorization Code with PKCE on the host phone; no client secret in the APK. Host tokens stay on the host device (encrypted storage, Proposed) and never reach RTDB or the backend. | MUSIC-01 | Host app |
| R2 | Spotify calls (Web API playlist/player operations, App Remote playback) happen only on the host phone; exact endpoints and scopes from current Spotify docs. | MUSIC-01 | Host app |
| R3 | Only the host app writes `rooms/{r}/music` (Rules: `auth.uid == meta.hostUid`); allowed fields are metadata only (`playlistUrl`, `trackName`, `artistName`, `isPlaying`, `updatedAt`); no token fields. | MUSIC-01, 02, 06 | Security Rules |
| R4 | Four layers keep control with the host: credentials only on the host phone; host-only Rules write; no member controls in the UI; shared playlist created non-collaborative so members cannot edit it in their own Spotify (**Proposed**, verify in S3). Driver, co-pilot, and AI roles carry no music authority. | MUSIC-02 | Host app, Rules, Spotify settings |
| R5 | Member listening choice (`listen`, `mute`, `own`) is device-local and never synced. `listen` opens `playlistUrl` in the member's own Spotify app (MUSIC-06); `mute` hides group-music prompts (Proposed meaning); `own` leaves the member's Spotify independent. | MUSIC-03, 06 | Member app |
| R6 | Song requests travel only as speech in the optional group call; no command, API, or RTDB path lets a member or the assistant change Spotify. The assistant has no Spotify client. | MUSIC-04 | Architecture, code review |
| R7 | Listening is "implemented" only with S3 evidence of members actually hearing audio per account type; metadata or host controls alone do not count. Without acceptance, release notes say "member listening not validated". | MUSIC-05 | Release process (G0, G5) |
| R8 | Host music controls are large single-tap buttons (UX-04). | MUSIC-02 | App |

## Happy-path sequence

One music session covering all six requirements: host authorization and control, metadata mirroring, member listening choices, a denied member write, a spoken song request, and the S3 acceptance gate.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant SW as Spotify Accounts and Web API
    participant HS as Host Spotify app
    participant DB as RTDB with Rules
    participant MA as Member app
    participant MS as Member Spotify app
    participant LK as LiveKit Cloud
    actor PO as Product owner
    Note over H,HS: MUSIC-01 host connects and controls playback on the host phone
    H->>HA: Connect Spotify
    HA->>SW: authorize with PKCE
    SW-->>HA: tokens kept on host device only
    HA->>SW: create or select shared playlist (non-collaborative)
    SW-->>HA: playlist id and link
    HA->>HS: App Remote: play shared playlist
    alt playback starts
        HS-->>HA: player state (track, playing)
    else not Premium or Spotify unavailable
        HS-->>HA: error, music unavailable, other features unaffected
    end
    Note over HA,MA: MUSIC-06 host state mirrored as metadata
    HA->>DB: set rooms/r/music (playlistUrl, trackName, artistName, isPlaying)
    DB-->>MA: now playing (host)
    Note over MA,MS: MUSIC-03 member chooses how to listen
    alt Listen
        MA->>MS: open playlistUrl with member's own account
        MS-->>MA: independent playback, not synchronized
    else Mute group music
        MA->>MA: save mute locally, hide prompts
    else Use own playlist
        MA->>MA: save own locally
    end
    Note over HA,DB: MUSIC-02 only the host changes the shared music
    H->>HA: Skip
    HA->>HS: skip next
    HS-->>HA: new track state
    HA->>DB: update music metadata
    opt member app tries to write music state
        MA->>DB: set rooms/r/music
        DB-->>MA: PERMISSION_DENIED
    end
    Note over MA,HA: MUSIC-04 spoken request through the optional call
    MA->>LK: member speaks: can we play song X?
    LK-->>HA: call audio
    alt host agrees
        H->>HA: add or play song X
        HA->>HS: App Remote play or Web API add
    else host declines
        HA->>HA: no change
    end
    Note over HA,PO: MUSIC-05 listening claimed only after S3 evidence
    PO->>PO: review S3 results per account type (host controls, free and Premium member listening)
    alt results acceptable
        PO->>PO: accept MUSIC-06 for tested account types (DR-06)
    else not acceptable
        PO->>PO: release notes: member listening not validated
    end
```

## Requirement-focused system architecture

Whole music slice: all Spotify traffic stays on the host phone, members join with their own accounts, and only metadata is shared through RTDB.

```mermaid
flowchart LR
    subgraph Host["Host device"]
        HC["Host music controls: single tap"]
        Repo["MusicRepository"]
        Tok["Encrypted token store"]
        HS["Host Spotify app: App Remote"]
        Ear["Walkie-Talkie audio (optional)"]
    end
    subgraph Member["Member device"]
        Panel["Now playing panel: Listen, Mute, Own"]
        Pref["Local listening preference"]
        MS["Member Spotify app: own account"]
        Mic["Walkie-Talkie mic (optional)"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Rules["Security Rules: music write only by hostUid"]
        Music[("RTDB: rooms/r/music (metadata only)")]
        Asst["Assistant handlers: no Spotify client"]
    end
    subgraph Providers["External providers"]
        SA["Spotify Accounts: PKCE"]
        WA["Spotify Web API: playlist, player"]
        LK["LiveKit Cloud (optional)"]
    end
    subgraph Records["Project records"]
        S3["S3 spike results"]
        DR["DR-06 product acceptance"]
    end
    HC -->|"commands"| Repo
    Repo -->|"PKCE authorize"| SA
    SA -->|"tokens"| Tok
    Tok -->|"bearer token"| Repo
    Repo -->|"playlist edits"| WA
    Repo -->|"play, pause, skip"| HS
    HS -->|"player state"| Repo
    Repo -->|"metadata mirror"| Rules
    Rules -->|"valid write"| Music
    Music -->|"metadata read"| Panel
    Panel -->|"choice"| Pref
    Panel -->|"open playlistUrl"| MS
    Panel -.->|"write denied"| Rules
    Mic -->|"spoken song request"| LK
    LK -->|"audio"| Ear
    Ear -.->|"host decides"| HC
    Asst -.->|"no control path"| WA
    S3 -->|"evidence"| DR
```

## State and data

| Data | Where | Kind | Writer | Retention | Requirement |
| --- | --- | --- | --- | --- | --- |
| MUSIC_STATE: `playlistUrl`, `trackName`, `artistName`, `isPlaying`, `updatedAt` | `rooms/{r}/music` | Mirror of host device state | Host app (Rules) | Deleted at room end | MUSIC-01, 02, 06 |
| Spotify access and refresh tokens | Host device | Secret, device-local | Host app | Until sign-out or expiry | MUSIC-01 |
| Shared playlist | Host's Spotify account | External | Host | Owned by host in Spotify | MUSIC-01, 02 |
| Member listening choice | Member device | Device-local | Member | Local preference | MUSIC-03 |
| Song request speech | Walkie-Talkie media | Live audio, not recorded | — | Never stored (PRD §9) | MUSIC-04 |
| S3 results, DR-06 decision | Project records | Evidence | QA, product owner | Project lifetime | MUSIC-05 |

Entity detail: [03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot); device-local data: [03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| Authorization fails / Spotify unavailable | MUSIC-01 | Explain music unavailability; navigation, voting, SOS unaffected (PRD §13); no fake playback | No music state |
| Host not Premium | MUSIC-01 | Playback-control limits recorded in S3 | — |
| Token expires | MUSIC-01 | Refresh on host device | — |
| Host offline | MUSIC-01, 06 | Metadata stale, shown with its time; nobody else can control (no host transfer) | Last metadata |
| Member writes music state | MUSIC-02 | `PERMISSION_DENIED` | Unchanged |
| Playlist accidentally collaborative | MUSIC-02 | Checked in S3; host app sets non-collaborative on create (Proposed) | — |
| Spotify not installed on member phone | MUSIC-03 | Offer install link or mute (Proposed) | Local choice |
| Free member account limits | MUSIC-03, 06 | Recorded in S3; no promise of identical tracks or order | — |
| Walkie-Talkie absent or Mute All on | MUSIC-04 | No in-app request channel; member asks in person or later | Unchanged |
| S3 inconclusive / Spotify policy change | MUSIC-05 | Repeat with documented accounts; recheck docs; no claim meanwhile | Not validated |
| Product rejects fallback | MUSIC-06 | Release notes: "member listening not validated" | Host controls + metadata only |

## Interfaces and contracts

| Interface | Caller | Purpose | Notes | Requirement |
| --- | --- | --- | --- | --- |
| Spotify Accounts (Authorization Code with PKCE) | Host app | Host authorization | No client secret | MUSIC-01 (I-14) |
| Spotify Web API (playlist and player) | Host app | Create/edit shared playlist | Endpoints and scopes from current docs | MUSIC-01, 02 (I-14) |
| Spotify App Remote | Host app | Play, pause, skip on installed Spotify | Control only, not broadcasting | MUSIC-01, 02 (I-15) |
| Direct write `rooms/{r}/music` | Host app | Mirror metadata | Rules: host only, metadata fields only | MUSIC-01, 06 |
| Listener on `rooms/{r}/music` | Member apps | Show now playing | Active members | MUSIC-03, 06 |
| Android intent to open `playlistUrl` | Member app | Listen with own account | Device | MUSIC-03, 06 (I-16) |
| `issueVoiceToken`, `updateSpeakingPermissions` | Members / host | Optional call for spoken requests | See Walkie-Talkie feature | MUSIC-04 |

No backend command is required for music. Full contracts: [04 §8 Music](../../04-interfaces-and-command-contracts.md#8-music), [04 §12 client access](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| MUSIC-01 | AT-19 | S3: Premium host authorizes, edits playlist, plays/pauses/skips; Rules: non-host music write denied |
| MUSIC-02 | AT-19 | Rules: member and co-pilot writes denied; S3: member account cannot edit the shared playlist |
| MUSIC-03 | AT-19 | Device (S3): free and Premium members open the shared playlist; local choice does not affect host control |
| MUSIC-04 | AT-20 | Device: spoken request does not change playback until the host acts; code review: no Spotify calls outside the host repository, none in the assistant |
| MUSIC-05 | AT-19 | S3 record per account type and device; DR-06 entry before any listening claim |
| MUSIC-06 | AT-38 | Device (S3): member listens in own Spotify while host metadata is visible; product acceptance recorded |

## Open questions and feasibility gates

- **S3 Spotify** — host PKCE, playlist edit, App Remote control, free and Premium member listening, transfer-playback behaviour; fallback is host controls plus metadata labelled "member listening not validated" ([08](../../08-integrations-and-feasibility-gates.md)).
- [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) product acceptance of MUSIC-06.
- [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources) voice provider choice, which affects MUSIC-04.
- Spotify development-mode tester limit must be checked; members are assumed not to need allow-listing because they do not call the Web API (Assumption, verify in S3).
