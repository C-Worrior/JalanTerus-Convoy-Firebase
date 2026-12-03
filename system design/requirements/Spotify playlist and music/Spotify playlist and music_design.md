# Spotify playlist and music — combined design

| Field | Value |
| --- | --- |
| Domain | Spotify playlist and music (§6.7 of JalanTerus-PRD.md) |
| Requirements | MUSIC-01 to MUSIC-06 (6) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/MUSIC-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [MUSIC-01 — Host manages the shared playlist and playback](#music-01--host-manages-the-shared-playlist-and-playback)
- [MUSIC-02 — Only the host controls the shared music](#music-02--only-the-host-controls-the-shared-music)
- [MUSIC-03 — Members choose how they listen](#music-03--members-choose-how-they-listen)
- [MUSIC-04 — Song requests by voice; only the host applies them](#music-04--song-requests-by-voice-only-the-host-applies-them)
- [MUSIC-05 — Cross-phone listening is integration-gated](#music-05--cross-phone-listening-is-integration-gated)
- [MUSIC-06 — Members listen through their own Spotify app](#music-06--members-listen-through-their-own-spotify-app)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## MUSIC-01 — Host manages the shared playlist and playback


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-01 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10 Spotify boundary |
| Requirement text | "Let the host manage the shared playlist and group playback through the host's Spotify account." |
| Status | **Confirmed** product intent. **Feasibility gate S3.** |

### Purpose and scope

- **User need:** the host runs the convoy's music from their own Spotify.
- **Actors:** host, host's Spotify app (App Remote), Spotify Accounts and Web API, RTDB.
- **Trigger:** host taps Connect Spotify in the room.
- **Preconditions:** host has Spotify installed; Premium for playback control (verify in S3); host is an allow-listed tester while the Spotify app is in development mode (Stack §9.2).
- **Postconditions:** host can edit the shared playlist and control playback; track metadata mirrored to `rooms/{r}/music`.
- **Out of scope:** backend Spotify calls; sharing host tokens; synchronized playback.

### Rules and authorization

- Authorization Code with PKCE on the host phone; no client secret in the APK (Stack §9.2).
- Host tokens stay on the host device (Proposed: encrypted local storage); never in RTDB or the backend.
- Only the host app writes `rooms/{r}/music` (Rules: `auth.uid == meta.hostUid`); fields limited to metadata ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)).
- Spotify API calls and scopes are taken from current Spotify documentation at implementation; none assumed here.

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- MUSIC_STATE (mirror of host device state); tokens device-local on host only.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Authorization fails | Explain; navigation, voting, SOS unaffected (PRD §13) |
| Host not Premium | Playback control limits recorded in S3; no fake playback |
| Token expires | Refresh on device |
| Host offline | Metadata stale; members see last update time (Proposed) |

### Interfaces and contracts

- Spotify Accounts (PKCE), Web API, App Remote (I-14, I-15); host music write ([04 §8](../../04-interfaces-and-command-contracts.md#8-music), [04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-19** (direct): only the host edits the playlist or applies playback changes; listening demonstrated with the validated design.
- S3: Premium host authorizes, edits playlist, plays/pauses/skips.
- Rules: non-host music write denied.

### Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## MUSIC-02 — Only the host controls the shared music


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-02 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §5.2 permission matrix |
| Requirement text | "Only the host may add, remove, reorder, play, pause, skip, or change tracks in the shared experience." |
| Status | **Confirmed.** Playlist-permission behaviour verified in **Feasibility gate S3**. This is a **permission constraint**. |

### Purpose and scope

- **User need:** one person controls the music; no tug-of-war while driving.
- **Actors:** host, members, Security Rules, Spotify.
- **Trigger:** any attempt to change the shared playlist or playback.
- **Preconditions:** host connected Spotify ([MUSIC-01](#music-01--host-manages-the-shared-playlist-and-playback)).
- **Postconditions:** only host actions take effect.
- **Out of scope:** members' own Spotify playback ([MUSIC-03](#music-03--members-choose-how-they-listen)).

### Rules and authorization

- Enforcement layers: (1) Spotify credentials exist only on the host phone; (2) `rooms/{r}/music` writable only by the host; (3) member UI shows no controls; (4) the shared playlist is created non-collaborative so members cannot edit it through their own Spotify accounts (**Proposed**, verify in S3).
- Driver role, co-pilot role, and AI have no music authority (PRD §5.2, MUSIC-04).
- Host controls are large single-tap ([UX-04](../Non-voice%20interaction/UX-04.md)).

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- MUSIC_STATE host-written; playlist owned by host's Spotify account.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member write | Denied by Rules |
| Host offline | No control by anyone else (no host transfer, ROOM-09) |
| Playlist collaborative by mistake | S3 check; host app sets non-collaborative when creating (Proposed) |

### Interfaces and contracts

- Host music write Rules ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)); Spotify Web API and App Remote on host device.

### Acceptance and test traceability

- **AT-19** (direct): only the host edits the playlist or applies play/pause/skip/track changes; members' local choices do not take over control.
- Rules tests: member and co-pilot writes denied.
- S3: member account cannot edit the shared playlist.

### Open questions and feasibility gates

- S3 playlist permissions.

---

## MUSIC-03 — Members choose how they listen


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-03 |
| Category | Spotify playlist and music |
| PRD source | §6.7 |
| Requirement text | "Let members choose whether to listen on their phones, mute group music, or use their own playlist. Exact playback synchronization is not required." |
| Status | **Confirmed** intent. Host-controlled listening on members' phones is **not demonstrated**; working design is the [MUSIC-06](#music-06--members-listen-through-their-own-spotify-app) fallback (**Feasibility gate S3**, [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

### Purpose and scope

- **User need:** each member decides whether group music plays for them.
- **Actors:** member app, member's Spotify app.
- **Trigger:** member opens the music panel.
- **Preconditions:** member Active; host music metadata present (optional).
- **Postconditions:** member's choice stored locally and applied on that device only.
- **Out of scope:** synchronized playback; host credentials on member phones; relaying audio through LiveKit (PRD §10).

### Rules and authorization

- Choice is **device-local** (`listen`, `mute`, `own`) and never written to RTDB.
- `listen` (under MUSIC-06): opens the shared playlist in the member's own Spotify app with their own account.
- `mute`: hides group-music prompts and does not open Spotify (Proposed meaning of "mute group music" under MUSIC-06).
- `own`: the member uses their own Spotify independently; the app shows host metadata only if they want.
- No member choice changes shared control ([MUSIC-02](#music-02--only-the-host-controls-the-shared-music)).

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- Device-local preference only ([03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared)); MUSIC_STATE read-only.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Spotify not installed on member phone | Offer install link or mute (Proposed) |
| Free account limits | Recorded in S3; no claim of host-controlled listening |
| No host metadata | Panel shows "host music not active" |

### Interfaces and contracts

- Read `rooms/{r}/music` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)); Android intent to open Spotify (device).

### Acceptance and test traceability

- **AT-19** (direct): members' local listening choices do not take over shared control; listening demonstrated with the validated design.
- Device (S3): free and Premium member accounts open the shared playlist.

### Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## MUSIC-04 — Song requests by voice; only the host applies them


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-04 |
| Category | Spotify playlist and music |
| PRD source | §6.7 |
| Requirement text | "Members may request a song change through group voice when available; only the host may apply it. A human request is not permission for a member or AI to control Spotify directly." |
| Status | **Confirmed.** Depends on optional Walkie-Talkie ([VOICE-01](../Walkie-Talkie%20and%20mute%20controls/VOICE-01.md)). This is mainly a **permission constraint**. |

### Purpose and scope

- **User need:** members can ask for a song without gaining control.
- **Actors:** member, host, Walkie-Talkie (optional), host's Spotify.
- **Trigger:** member speaks a request in the group call.
- **Preconditions:** Walkie-Talkie available and the member allowed to speak ([VOICE-03](../Walkie-Talkie%20and%20mute%20controls/VOICE-03.md)).
- **Postconditions:** playback changes only if the host acts.
- **Out of scope:** an in-app song request feature (not specified); AI controlling Spotify.

### Rules and authorization

- No command, API, or RTDB path lets a member or the assistant change Spotify playback or the playlist.
- The assistant has no Spotify integration; spoken music requests to the AI are not acted on (Proposed reply: "ask the host").
- Without Walkie-Talkie, there is no specified in-app request channel; members ask in person.

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- No new data. Voice audio is not recorded (PRD §9).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Walkie-Talkie not shipped or disabled | No in-app request channel (scope as specified) |
| Mute All active | Member cannot speak; request later ([VOICE-03](../Walkie-Talkie%20and%20mute%20controls/VOICE-03.md)) |
| Spotify unavailable on host | Host cannot apply; nothing else affected |

### Interfaces and contracts

- None new. Relies on VOICE commands ([04 §10](../../04-interfaces-and-command-contracts.md#10-optional-voice-if-walkie-talkie-ships)) and host Spotify controls.

### Acceptance and test traceability

- **AT-20** (direct): a member can request music through available group voice, but the request itself does not change playback.
- Code review: no Spotify calls outside the host-gated music repository; assistant module has no Spotify client.

### Open questions and feasibility gates

- Voice provider [C-01](../../09-decisions-and-open-questions.md#conflicts-between-sources); Walkie-Talkie inclusion.

---

## MUSIC-05 — Cross-phone listening is integration-gated


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-05 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10 Spotify boundary |
| Requirement text | "Treat cross-phone listening as an integration-gated requirement. Do not declare it implemented merely because track metadata or the host's player controls are displayed. See Section 10." |
| Status | **Confirmed.** **Feasibility gate S3.** This is a **completion-criteria constraint**, enforced through the release process rather than runtime code. |

### Purpose and scope

- **User need:** honest claims about what music experience works.
- **Actors:** QA, product owner, engineering lead.
- **Trigger:** S3 spike and release readiness review.
- **Preconditions:** host controls implemented ([MUSIC-01](#music-01--host-manages-the-shared-playlist-and-playback)).
- **Postconditions:** listening status recorded as validated for specific account types, accepted fallback (MUSIC-06), or "member listening not validated".
- **Out of scope:** synchronized playback; relaying Spotify audio.

### Rules and authorization

- Evidence required: actual members hearing playlist audio on their phones per the chosen design; metadata display or host controls alone do not count (PRD §15).
- Spotify transfer playback requires Premium and targets one device per request; it does not establish broadcasting to every member (PRD §10).
- Product acceptance of the fallback is recorded in [09](../../09-decisions-and-open-questions.md) ([DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) before the release notes claim listening.

### Happy-path sequence

Validation and acceptance flow that gates the claim.

```mermaid
sequenceDiagram
    actor QA as QA tester
    participant HA as Host app
    participant SP as Spotify
    participant MA as Member app (free and Premium)
    actor PO as Product owner
    QA->>HA: host authorizes, plays shared playlist
    HA->>SP: App Remote, Web API
    QA->>MA: open shared playlist in member's own Spotify
    MA->>SP: member playback with own account
    QA->>QA: record per account type: hears audio yes or no
    QA->>SP: record transfer-playback behaviour
    QA->>PO: S3 results
    alt results acceptable
        PO->>PO: accept MUSIC-06 for tested account types (DR-06)
    else not acceptable
        PO->>PO: label "member listening not validated" in release notes
    end
```

### Requirement-focused system architecture

Evidence flows from devices into the decision register and release notes.

```mermaid
flowchart LR
    subgraph Devices["Test devices"]
        HA["Host app + Spotify Premium"]
        MF["Member app + Spotify free"]
        MP["Member app + Spotify Premium"]
    end
    subgraph Records["Project records"]
        S3["S3 spike record"]
        DR["Decision register DR-06"]
        RN["Release notes scope statement"]
    end
    HA -->|"host control results"| S3
    MF -->|"listening result"| S3
    MP -->|"listening result"| S3
    S3 -->|"evidence"| DR
    DR -->|"accepted or not validated"| RN
```

### State and data

- No runtime data. Project records: S3 results, DR-06 decision.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| S3 inconclusive | Repeat with documented accounts/devices; no claim meanwhile |
| Spotify policy change | Recheck docs; update [08](../../08-integrations-and-feasibility-gates.md) |

### Interfaces and contracts

- None at runtime; see I-14..I-16 in [08](../../08-integrations-and-feasibility-gates.md).

### Acceptance and test traceability

- **AT-19** (direct): demonstrate listening using the validated provider design.
- Evidence: S3 record per account type and device; DR-06 entry.

### Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## MUSIC-06 — Members listen through their own Spotify app


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-06 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10; §16 D-06 |
| Requirement text | "Members listen by opening the shared playlist in their own Spotify app with their own account. The host's current track and playback state are shown to members as metadata. This is a fallback relative to the MUSIC-03 intent of host-controlled listening." |
| Status | **Adopted default; requires product acceptance after S3** ([DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

### Purpose and scope

- **User need:** members can hear the convoy's playlist without sharing the host's account.
- **Actors:** host app, members' apps, members' Spotify apps, RTDB.
- **Trigger:** host plays the shared playlist; member taps Listen.
- **Preconditions:** host connected ([MUSIC-01](#music-01--host-manages-the-shared-playlist-and-playback)); member has Spotify installed.
- **Postconditions:** members see host's current track and play state; members who choose Listen play the playlist on their own account, unsynchronized.
- **Out of scope:** synchronized playback; host-controlled playback on member phones.

### Rules and authorization

- Host app mirrors `trackName`, `artistName`, `isPlaying`, `playlistUrl`, `updatedAt` to `rooms/{r}/music` (host-only write).
- Members open `playlistUrl` in their Spotify app; their playback is independent of the host's.
- Host tokens remain on the host device (Stack §9.2).
- Spotify development mode limits API access to allow-listed users; this affects the host only, since members do not call the Web API (**Assumption**, verify in S3).

### Happy-path sequence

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

### Requirement-focused system architecture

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

### State and data

- MUSIC_STATE ([03 §3.5](../../03-data-model-and-erd.md#35-music-voice-sos-co-pilot)); member listening choice device-local.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member on free account | Behaviour recorded in S3; no promise of identical tracks or order |
| Host offline | Metadata stale with timestamp |
| Product rejects fallback | Label "member listening not validated" ([MUSIC-05](#music-05--cross-phone-listening-is-integration-gated)) |

### Interfaces and contracts

- Host music write; member read ([04 §8](../../04-interfaces-and-command-contracts.md#8-music), [04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-38** (direct): a member listens through their own Spotify app while host's track metadata is visible; product acceptance recorded.
- S3 device test with free and Premium member accounts.

### Open questions and feasibility gates

- [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); S3.

---

## Appendix A — Status labels

| Label | Meaning |
| --- | --- |
| **Confirmed** | Owner-confirmed product rule or requirement from the PRD. |
| **Adopted default** | PRD working default for a formerly open decision; changeable without reopening owner rules. |
| **Proposed** | Design choice made in this package or recommended by the Stack; not owner-approved. |
| **Assumption** | Taken as true to proceed; must be checked. |
| **Feasibility gate** | Depends on an unproven provider or device capability (Stack spikes S1-S5 and related checks). |
| **Decision required** | Cannot be completed correctly until someone decides. Tracked by ID in the decision register. |
| **TBD** | Value not given by the sources; do not invent it in code. |

## Appendix B — Decisions referenced in this domain

Copied from `09-decisions-and-open-questions.md`. That register is authoritative if it changes.

### Open decisions from PRD 16 and Stack 14

| ID | Issue | Source | Status | Consequence if undecided | Recommended option(s) | Evidence needed | Decision owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| DR-06 | Product acceptance of MUSIC-06 Spotify fallback | PRD §16 D-06, MUSIC-06; Stack §14 | Decision required (after S3) | MUSIC-03/05/06 cannot be declared complete | Accept MUSIC-06 for tested account types, or label "member listening not validated" | S3 results | Owner | M4 |

### Conflicts between sources

| ID | Conflict | Source A | Source B | Status | Recommendation |
| --- | --- | --- | --- | --- | --- |
| C-01 | Voice/RTC provider | PRD §10 table: "Provider selection remains open" | Stack §2, §9.3: recommends LiveKit Cloud + Android SDK | Decision required (Owner) | Treat LiveKit as **Proposed**; owner confirms when Walkie-Talkie is scheduled. VOICE requirement files use LiveKit as the proposed provider. |

## Appendix C — Error categories

Copied from `04-interfaces-and-command-contracts.md` (Proposed). Commands return an HttpsError code plus a stable `reason`.

| HttpsError code | `reason` values |
| --- | --- |
| `unauthenticated` | `AUTH_REQUIRED` |
| `permission-denied` | `NOT_ACTIVE_MEMBER`, `NOT_VERIFIED`, `NOT_HOST`, `NOT_DRIVER`, `NOT_COPILOT`, `NOT_ELIGIBLE`, `NOT_SOS_AUTHORITY` |
| `not-found` | `ROOM_NOT_FOUND` (includes ended and deleted), `ROUND_NOT_FOUND`, `SESSION_NOT_FOUND`, `INCIDENT_NOT_FOUND`, `PROPOSAL_NOT_FOUND` |
| `failed-precondition` | `ROOM_ENDED`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`, `TOO_FAR`, `LINKS_DISABLED`, `ROUND_BUSY`, `ROUND_CLOSED`, `NOT_AWAITING_HOST`, `ROUTE_ALREADY_SET`, `ROUTE_OBSOLETE`, `SLOT_OCCUPIED`, `TOKEN_INVALID`, `SESSION_ENDED`, `PROPOSAL_NOT_PENDING`, `SOS_NOT_ACTIVE`, `CONFIRMATION_REQUIRED`, `PLACE_UNRESOLVED`, `VOICE_DISABLED`, `AI_SESSION_BUSY` |
| `already-exists` | `VOTE_FINAL` (a different choice after an accepted vote) |
| `invalid-argument` | `INVALID_FIX`, `INVALID_DURATION`, `INVALID_MODE`, `INVALID_CHANGE`, `INVALID_INPUT` |
| `resource-exhausted` | `RATE_LIMITED` |
| `unavailable` | `PROVIDER_UNAVAILABLE` (Routes, Places, ILMU, LiveKit, FCM); retryable |
