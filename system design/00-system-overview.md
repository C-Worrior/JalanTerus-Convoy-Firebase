# 00 — System overview

Back to [README](README.md). Sources: [PRD §1-4, §11](../JalanTerus-PRD.md), [Stack §1-2](../Stack.md).

## 1. Purpose

**Confirmed.** JalanTerus is a navigation and convoy coordination app. It helps people travel together, see one another's positions, agree on destinations and stops, and coordinate help during a journey. The key distinction is coordinated travel: one shared route and decision process for a convoy, alongside a separate driver-approved navigation session inside one vehicle.

## 2. Product modes

| Mode | What the user does | Control model | Authoritative owner |
| --- | --- | --- | --- |
| Solo | Navigates to a destination with optional stops | The user | Device (Navigation SDK) |
| Convoy | Joins a room, follows one shared route, sees members, votes on changes | Members propose and vote; host manages room and resolves inconclusive votes | Cloud Functions + RTDB |
| Co-Pilot | Shares a solo session with one passenger in the same vehicle | Passenger proposes; driver taps Approve | Cloud Functions (access, proposals) + driver device (navigation) |

Supporting capabilities: AI destination assistant (core differentiator), emergency SOS (core), host-managed Spotify experience (core intent, integration-gated), Walkie-Talkie group call (optional after core).

### Product mode map

```mermaid
flowchart TD
    Open["Open JalanTerus and sign in"] -->|"choose mode"| Mode{"Mode"}
    Mode -->|"solo"| Solo["Solo navigation"]
    Mode -->|"convoy"| Room["Create or join convoy room"]
    Solo -->|"optional QR invite"| CP["Co-Pilot session"]
    CP -->|"proposal"| Approve["Driver taps Approve"]
    Room -->|"verified entry"| Shared["Shared route and live member map"]
    Shared -->|"member or AI proposal"| Vote["One voting round"]
    Vote -->|"Accept wins"| Apply["Apply new route version"]
    Vote -->|"Reject wins"| Keep["Keep current route"]
    Vote -->|"tie"| HostFb["Host approves or keeps"]
    Shared -->|"emergency"| SOS["SOS incident"]
    Shared -->|"host only"| Music["Spotify host controls"]
    Shared -->|"optional"| Voice["Walkie-Talkie"]
```

The diagram shows modes and decision outcomes only. Co-Pilot never touches a convoy room; a co-pilot gains no convoy rights from that role (PRD §5.2).

## 3. Primary users

Convoy host, convoy driver or rider, convoy passenger, solo driver with a passenger, an undecided group, and a member needing help (PRD §2). These are product hypotheses, not market research. Every eligible convoy member has one vote regardless of driver/passenger role.

## 4. Feature and domain map

| Domain | Requirements | Backend handler group (Proposed) | Primary data |
| --- | --- | --- | --- |
| Identity | ROOM-11 | (Firebase Auth) | `users/{uid}` |
| Rooms and membership | ROOM-01..12 | `rooms` | `rooms/{r}/meta`, `joinRequests`, `verifiedMembers`, `participants`, `presence`, `roomCodes`, `discoveryIndex`, `userRooms` |
| Navigation and live location | NAV-01..05, LOC-01..03 | `voting` (route apply), none for location writes | `rooms/{r}/route`, `rooms/{r}/locations` |
| Proposals and voting | VOTE-01..13 | `voting` + task queues | `proposals`, `rounds/*` |
| Co-Pilot | CP-01..08 | `copilot` | `copilotSessions/*` |
| AI assistant | AI-01..09 | `assistant` | `aiSessions`, Cloud Storage audio |
| Music | MUSIC-01..06 | none required (host client writes) | `rooms/{r}/music` |
| Voice (optional) | VOICE-01..05 | `voice` | `rooms/{r}/voice` |
| SOS | SOS-01..10 | `sos` + FCM | `sos`, `sosResponses`, `users/{uid}/pushTokens` |
| Non-voice UX | UX-01..04 | cross-cutting | none |

## 5. Release scope

**Confirmed committed scope (PRD §4.1):** solo navigation; convoy rooms with entry settings and verification; live locations; shared routes, proposals, voting; separated-member navigation; Co-Pilot; AI assistant; SOS; Spotify experience (integration-gated); buttons/text alternatives. **Optional:** Walkie-Talkie.

**Confirmed v1 exclusions (PRD §4.2):**

- Multiple simultaneous co-pilots.
- Exact synchronized music playback across phones.
- Indefinitely open voting rounds.
- Automatic shared-route changes from one member's private detour.
- Automatic emergency-service dispatch.
- Offline synchronization between disconnected phones; full offline navigation.
- iOS, monetization, public social features.
- Host transfer (ROOM-09, Adopted default).

## 6. Confirmed platform and region

- **Platform:** native Android, Kotlin + Jetpack Compose (Stack §2). Minimum Android version is **Decision required** ([DR-03](09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)).
- **First region:** Malaysia (PRD D-02). Backend and RTDB in **asia-southeast1** (PRD §11, Stack §1).
- **Transport modes:** car and motorcycle (two-wheeler), subject to provider support in Malaysia (NAV-05, Feasibility gate S1).

## 7. Architectural drivers

| Driver | Source | Architectural consequence |
| --- | --- | --- |
| Votes and route changes must be correct under retries, disconnects, late tasks | PRD §8, VOTE-02..13 | Backend-only writes for rounds/votes/route; votes keyed by `uid`; versioned route transaction; Cloud Tasks finalizer plus lazy finalization |
| 100-metre first-join rule with no bypass | ROOM-02, ROOM-10 | Trusted `requestJoin` reads host fix from RTDB and validates both fixes |
| Verified membership separate from participation and presence | ROOM-05, ROOM-12, PRD §8 | Three RTDB records per member; presence cleanup never touches membership |
| Frequent location updates (~3-5 s) | LOC-02 | Direct owner-scoped RTDB writes under Security Rules; no function per update |
| Provider capabilities unproven | PRD §10, Stack §13 | Each integration has a gate and a fallback; failures isolated from map/SOS |
| Driver safety | UX-04 | Large single-tap host/driver actions; no typing in driver flows |
| Voice optional, speech still shared | AI-08, VOICE-05 | AI speech via Cloud Storage signed URLs, independent of LiveKit |
| Privacy and deletion | PRD §9, ROOM-08 | Latest location only; room end deletes room data and AI audio |

## 8. Constraints

- **Confirmed:** Firebase Dynamic Links must not be used (ROOM-01). No host credentials shared with members (MUSIC, PRD §10). No microphone auto-activation (rule 12). No raw voice recording (PRD §9).
- **Stack baseline:** one shared database (RTDB); Cloud Storage only for AI audio; Navigation SDK must not be combined with the standalone Maps SDK; Cloud Functions require the Firebase Blaze plan to deploy.
- **Feasibility gates:** S1 navigation/route token, S2 ILMU, S3 Spotify, S4 FCM, S5 Cloud Tasks ([08](08-integrations-and-feasibility-gates.md)).

## 9. Key assumptions

| ID | Assumption | Check |
| --- | --- | --- |
| A-01 | Working sizing: up to 20 members/room, 50 concurrent pilot rooms, 12-hour trips, ~4-second updates, 1 active round, at least 3 concurrent SOS per room (PRD §11.1, Adopted default sizing, not commitments) | Measure in prototype |
| A-02 | All users have a Google account usable with Firebase Auth | ROOM-11 rollout |
| A-03 | The host keeps the app open with location sharing at the meeting point so `requestJoin` can read a fresh host fix (Stack §8) | Device tests AT-02 |
| A-04 | Votes are not secret ballots; individual choices are readable by active members (follows Stack §6 rules) | [U-07](09-decisions-and-open-questions.md#newly-identified-unknowns) |

## 10. Top quality goals

| Priority | Quality goal | Concrete scenario (source-backed) |
| --- | --- | --- |
| 1 | Decision integrity | Zero duplicate counted votes, unauthorized route applications, unauthorized SOS resolutions, or simultaneous co-pilots in acceptance tests (PRD §11) |
| 2 | Consistency after reconnect | All devices eventually show the same route version, vote outcome, SOS status (PRD §11) |
| 3 | Safety and accessibility | Core tasks complete with buttons/text and no microphone (UX-02); driver/host actions single-tap (UX-04) |
| 4 | Privacy | Precise location visible only to active members of that room; latest location only; deletion at room end |
| 5 | Failure isolation | AI, Spotify, or voice failure never blocks map, navigation, or SOS (PRD §11) |

Latency, battery, and capacity targets are **TBD** until measured ([06](06-reliability-performance-and-observability.md)).
