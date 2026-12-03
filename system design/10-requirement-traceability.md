# 10 — Requirement traceability

Back to [README](README.md). Sources: [PRD §6, §14](../JalanTerus-PRD.md). **No requirement is implemented and no acceptance test has been run.** The "Evidence" column for every row is *Not started*; update it only with links to real test output.

Legend — Status: **C** Confirmed, **AD** Adopted default, **Opt** Optional, **Gate** feasibility-gated (spike in brackets). Acceptance: **direct** from PRD §14 coverage column; *supporting* (italic) where a test exercises the requirement indirectly (AT-27 covers PRD §5 permissions and §11 integrity). Concerns reference threats `T-xx` in [05](05-security-privacy-and-threat-model.md), scenarios `QS-xx` in [06](06-reliability-performance-and-observability.md), and decisions in [09](09-decisions-and-open-questions.md).

## 1. Requirement matrix

| Req | Status | Design | Components | Data entities ([03](03-data-model-and-erd.md)) | Interfaces ([04](04-interfaces-and-command-contracts.md)) | Security / reliability | Acceptance | Evidence |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| NAV-01 | C, Gate [S1] | [NAV-01](requirements/Navigation/NAV-01.md) | Android app, Navigation SDK, Places SDK | device-local navigation | Places SDK, Navigation SDK | Provider isolation | AT-01 | Not started |
| NAV-02 | C, Gate [S1] | [NAV-02](requirements/Navigation/NAV-02.md) | Cloud Functions: voting, RTDB, Routes API, Navigation SDK | SHARED_ROUTE | route listener, applyApprovedRoute | T-05, T-09, QS-11 | AT-13 | Not started |
| NAV-03 | C | [NAV-03](requirements/Navigation/NAV-03.md) | Android app, Navigation SDK, RTDB | SHARED_ROUTE (read), LATEST_LOCATION | route listener; local guidance | T-05 | AT-13 | Not started |
| NAV-04 | C | [NAV-04](requirements/Navigation/NAV-04.md) | Android app, Navigation SDK, Security Rules | SHARED_ROUTE, SOS_INCIDENT | backend-only route writes | T-05 | AT-13 | Not started |
| NAV-05 | AD, Gate [S1] | [NAV-05](requirements/Navigation/NAV-05.md) | Cloud Functions: voting, Routes API, RTDB, Navigation SDK | SHARED_ROUTE | setInitialRoute, applyApprovedRoute | C-03, DR-04 | AT-40 | Not started |
| ROOM-01 | C | [ROOM-01](requirements/Convoy%20room%20entry%20and%20membership/ROOM-01.md) | Android app, Cloud Functions: rooms, Firebase Hosting, RTDB | ROOM, ROOM_CODE, INVITE_LINK, DISCOVERY_ENTRY | createRoom, findNearbyRooms, requestJoin | T-19, U-01 | AT-02 | Not started |
| ROOM-02 | C | [ROOM-02](requirements/Convoy%20room%20entry%20and%20membership/ROOM-02.md) | TripLocationService, Cloud Functions: rooms, RTDB | JOIN_REQUEST, LATEST_LOCATION | requestJoin | T-02, DR-10 | AT-02 | Not started |
| ROOM-03 | C | [ROOM-03](requirements/Convoy%20room%20entry%20and%20membership/ROOM-03.md) | Host app, Cloud Functions: rooms, RTDB | JOIN_REQUEST, VERIFIED_MEMBER | approveJoin, acceptAll | U-20 | AT-03; *AT-27* | Not started |
| ROOM-04 | C | [ROOM-04](requirements/Convoy%20room%20entry%20and%20membership/ROOM-04.md) | Cloud Functions: rooms, RTDB | ROOM.settings, INVITE_LINK | updateRoomSettings, requestJoin | U-01, ADR-02 | AT-03 | Not started |
| ROOM-05 | C | [ROOM-05](requirements/Convoy%20room%20entry%20and%20membership/ROOM-05.md) | Cloud Functions: rooms, RTDB | VERIFIED_MEMBER, PARTICIPATION, USER_ROOM | rejoinRoom, requestJoin | DR-01 | AT-04 | Not started |
| ROOM-06 | C | [ROOM-06](requirements/Convoy%20room%20entry%20and%20membership/ROOM-06.md) | Android app, RTDB, Cloud Functions: rooms | USER_ROOM, room subtrees | rejoinRoom, listeners | QS-04 | AT-04 | Not started |
| ROOM-07 | AD | [ROOM-07](requirements/Convoy%20room%20entry%20and%20membership/ROOM-07.md) | Cloud Functions: rooms, RTDB | DISCOVERY_ENTRY | findNearbyRooms | T-13, U-13 | AT-28 | Not started |
| ROOM-08 | AD | [ROOM-08](requirements/Convoy%20room%20entry%20and%20membership/ROOM-08.md) | Cloud Functions: rooms, maintenance; Cloud Scheduler; RTDB; Cloud Storage | all room-scoped entities | endRoom, sweepExpiredRooms | ADR-08, U-03, QS-09 | AT-29 | Not started |
| ROOM-09 | AD | [ROOM-09](requirements/Convoy%20room%20entry%20and%20membership/ROOM-09.md) | RTDB presence, Cloud Functions: voting, Cloud Tasks | PRESENCE, ROUND | presence listener, finalizeVote, expireAwaitingHost | QS-08 | AT-30 | Not started |
| ROOM-10 | AD | [ROOM-10](requirements/Convoy%20room%20entry%20and%20membership/ROOM-10.md) | TripLocationService, Cloud Functions: rooms | LATEST_LOCATION, JOIN_REQUEST | requestJoin | T-02, ADR-03 | AT-31; *AT-02* | Not started |
| ROOM-11 | AD | [ROOM-11](requirements/Convoy%20room%20entry%20and%20membership/ROOM-11.md) | Android app, Firebase Auth | USER | Firebase Auth sign-in | T-01, DR-02 | AT-32 | Not started |
| ROOM-12 | AD | [ROOM-12](requirements/Convoy%20room%20entry%20and%20membership/ROOM-12.md) | Cloud Functions: rooms, Security Rules | PARTICIPATION | leaveRoom, rejoinRoom | T-14, ADR-07 | AT-33 | Not started |
| LOC-01 | C | [LOC-01](requirements/Live%20locations/LOC-01.md) | TripLocationService, Security Rules, RTDB | LATEST_LOCATION | direct owner write | T-06, ADR-03 | AT-05; *AT-27* | Not started |
| LOC-02 | C, device gate | [LOC-02](requirements/Live%20locations/LOC-02.md) | TripLocationService, RTDB | LATEST_LOCATION | direct owner write | QS-05, DR-09 | AT-05 | Not started |
| LOC-03 | C | [LOC-03](requirements/Live%20locations/LOC-03.md) | Android app, Navigation SDK map, RTDB | LATEST_LOCATION, PRESENCE | listeners | U-10 | AT-05 | Not started |
| VOTE-01 | C | [VOTE-01](requirements/Proposals%20and%20voting/VOTE-01.md) | Cloud Functions: voting, RTDB | PROPOSAL, ROUND, VOTE | startVote | T-05, T-20 | AT-06; *AT-27* | Not started |
| VOTE-02 | C | [VOTE-02](requirements/Proposals%20and%20voting/VOTE-02.md) | Cloud Functions: voting, RTDB | ELIGIBLE_VOTER, VOTE | startVote, castVote | T-07 | AT-07, AT-08 | Not started |
| VOTE-03 | C + AD | [VOTE-03](requirements/Proposals%20and%20voting/VOTE-03.md) | Cloud Functions: voting, RTDB | VOTE | castVote | T-07, U-06, ADR-10 | AT-08, AT-09, AT-34; *AT-27* | Not started |
| VOTE-04 | C | [VOTE-04](requirements/Proposals%20and%20voting/VOTE-04.md) | Cloud Functions: voting | ELIGIBLE_VOTER | castVote | T-05 | AT-09 | Not started |
| VOTE-05 | C + AD, Gate [S5] | [VOTE-05](requirements/Proposals%20and%20voting/VOTE-05.md) | Android app, Cloud Functions: voting, Cloud Tasks | ROUND | startVote, finalizeVote | T-08, U-02 | AT-10 | Not started |
| VOTE-06 | C, Gate [S5] | [VOTE-06](requirements/Proposals%20and%20voting/VOTE-06.md) | Cloud Functions: voting, Cloud Tasks | ROUND | endVote, finalizeVote | T-03 | AT-10, AT-11 | Not started |
| VOTE-07 | C | [VOTE-07](requirements/Proposals%20and%20voting/VOTE-07.md) | Cloud Functions: voting (tally) | ROUND.tally, VOTE | finalizeVote | QS-01 | AT-07 | Not started |
| VOTE-08 | C | [VOTE-08](requirements/Proposals%20and%20voting/VOTE-08.md) | Cloud Functions: voting, Cloud Tasks | ROUND, HOST_DECISION | resolveInconclusiveVote | T-03 | AT-12 | Not started |
| VOTE-09 | C | [VOTE-09](requirements/Proposals%20and%20voting/VOTE-09.md) | Cloud Functions: voting, Routes API, RTDB | SHARED_ROUTE, ROUND | applyApprovedRoute | T-09 | AT-07, AT-12, AT-13; *AT-27* | Not started |
| VOTE-10 | AD | [VOTE-10](requirements/Proposals%20and%20voting/VOTE-10.md) | Cloud Functions: rooms, Routes API | SHARED_ROUTE | setInitialRoute | T-03 | AT-34 | Not started |
| VOTE-11 | AD | [VOTE-11](requirements/Proposals%20and%20voting/VOTE-11.md) | Cloud Functions: voting | ROOM.activeRoundId | startVote | T-20 | AT-34 | Not started |
| VOTE-12 | AD | [VOTE-12](requirements/Proposals%20and%20voting/VOTE-12.md) | Cloud Functions: voting, Cloud Tasks | ROUND | expireAwaitingHost | QS-08 | AT-34 | Not started |
| VOTE-13 | AD | [VOTE-13](requirements/Proposals%20and%20voting/VOTE-13.md) | Cloud Functions: voting, Cloud Tasks, Routes API | ROUND.applyStatus, SHARED_ROUTE | applyApprovedRoute, retryRouteApply | QS-03 | AT-35 | Not started |
| CP-01 | C | [CP-01](requirements/Co-Pilot/CP-01.md) | Driver app, Cloud Functions: copilot, RTDB | COPILOT_SESSION | createCopilotSession | T-22 | AT-14 | Not started |
| CP-02 | C | [CP-02](requirements/Co-Pilot/CP-02.md) | Co-pilot app (Code Scanner), Cloud Functions: copilot | COPILOT_SESSION, JOIN_TOKEN | joinCopilot | T-04 | AT-14 | Not started |
| CP-03 | C, Gate [S1] | [CP-03](requirements/Co-Pilot/CP-03.md) | Driver app, Navigation SDK, RTDB | COPILOT_ROUTE | driver direct write | T-05 | AT-14 | Not started |
| CP-04 | C | [CP-04](requirements/Co-Pilot/CP-04.md) | Cloud Functions: copilot, Driver app | COPILOT_PROPOSAL, COPILOT_ROUTE | proposeCopilotChange, approveCopilotChange | T-23, U-17 | AT-15; *AT-27* | Not started |
| CP-05 | C | [CP-05](requirements/Co-Pilot/CP-05.md) | Cloud Functions: copilot | COPILOT_SESSION | leaveCopilot, removeCopilot, endCopilot | T-23 | AT-16; *AT-27* | Not started |
| CP-06 | C | [CP-06](requirements/Co-Pilot/CP-06.md) | Cloud Functions: copilot | JOIN_TOKEN | joinCopilot | T-22 | AT-16 | Not started |
| CP-07 | AD | [CP-07](requirements/Co-Pilot/CP-07.md) | Cloud Functions: copilot | JOIN_TOKEN | joinCopilot, getCopilotJoinToken | T-04, U-21 | AT-36 | Not started |
| CP-08 | AD | [CP-08](requirements/Co-Pilot/CP-08.md) | Cloud Functions: copilot, RTDB | COPILOT_SESSION | no command on disconnect | QS-04 | AT-36 | Not started |
| AI-01 | C, Gate [S2] | [AI-01](requirements/AI%20destination%20assistant/AI-01.md) | Cloud Functions: assistant, ILMU API, Secret Manager | AI_SESSION | sendAssistantMessage | T-16, DR-07 | AT-17 | Not started |
| AI-02 | C, Gate [S2] | [AI-02](requirements/AI%20destination%20assistant/AI-02.md) | Cloud Functions: assistant, ILMU API | AI_SESSION.stage | sendAssistantMessage | T-10 | AT-17 | Not started |
| AI-03 | C, Gate [S2] | [AI-03](requirements/AI%20destination%20assistant/AI-03.md) | Cloud Functions: assistant, ILMU API, Cloud Storage | AI_MESSAGE, PLACE_RECOMMENDATION, SPEECH_OBJECT | sendAssistantMessage, getAssistantSpeech | T-18 | AT-17 | Not started |
| AI-04 | C | [AI-04](requirements/AI%20destination%20assistant/AI-04.md) | Android app, Cloud Functions: assistant, voting | VOTE, AI_MESSAGE | castVote, sendAssistantMessage | U-02 | AT-18 | Not started |
| AI-05 | C | [AI-05](requirements/AI%20destination%20assistant/AI-05.md) | Cloud Functions: assistant, voting | PROPOSAL, ROUND | startVote (source ai) | T-10 | AT-18 | Not started |
| AI-06 | C | [AI-06](requirements/AI%20destination%20assistant/AI-06.md) | Cloud Functions: assistant, voting | AI_SESSION, ROUND | sendAssistantMessage, startVote | U-11 | AT-18 | Not started |
| AI-07 | AD | [AI-07](requirements/AI%20destination%20assistant/AI-07.md) | Cloud Functions: voting | VOTE | startVote (source ai) | T-07 | AT-37 | Not started |
| AI-08 | AD, Gate [S2] | [AI-08](requirements/AI%20destination%20assistant/AI-08.md) | Cloud Functions: assistant, Cloud Storage, Android app | SPEECH_OBJECT | getAssistantSpeech | T-18, U-15 | AT-37 | Not started |
| AI-09 | C | [AI-09](requirements/AI%20destination%20assistant/AI-09.md) | Cloud Functions: assistant, Places API | PLACE_RECOMMENDATION | Places Text Search | T-10 | AT-37; *AT-17* | Not started |
| MUSIC-01 | C, Gate [S3] | [MUSIC-01](requirements/Spotify%20playlist%20and%20music/MUSIC-01.md) | Host app, Spotify | MUSIC_STATE | Spotify Web API, App Remote | T-17 | AT-19 | Not started |
| MUSIC-02 | C, Gate [S3] | [MUSIC-02](requirements/Spotify%20playlist%20and%20music/MUSIC-02.md) | Host app, Security Rules | MUSIC_STATE | host-only write | T-17 | AT-19 | Not started |
| MUSIC-03 | C, Gate [S3] | [MUSIC-03](requirements/Spotify%20playlist%20and%20music/MUSIC-03.md) | Member app, Spotify app | device-local listening choice | — | DR-06 | AT-19 | Not started |
| MUSIC-04 | C | [MUSIC-04](requirements/Spotify%20playlist%20and%20music/MUSIC-04.md) | Walkie-Talkie (optional), Host app | — | — | — | AT-20 | Not started |
| MUSIC-05 | C, Gate [S3] | [MUSIC-05](requirements/Spotify%20playlist%20and%20music/MUSIC-05.md) | Product gate | MUSIC_STATE | — | DR-06 | AT-19 | Not started |
| MUSIC-06 | AD, Gate [S3] | [MUSIC-06](requirements/Spotify%20playlist%20and%20music/MUSIC-06.md) | Host app, Member app, Spotify | MUSIC_STATE | host music write | DR-06 | AT-38 | Not started |
| VOICE-01 | Opt, C-01 | [VOICE-01](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-01.md) | Android app, LiveKit Cloud, Cloud Functions: voice | VOICE_STATE | issueVoiceToken | T-25 | AT-21 | Not started |
| VOICE-02 | Opt | [VOICE-02](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-02.md) | Cloud Functions: voice, LiveKit Cloud | VOICE_STATE | updateSpeakingPermissions | T-25 | AT-21 | Not started |
| VOICE-03 | Opt | [VOICE-03](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-03.md) | Cloud Functions: voice, LiveKit Cloud | VOICE_STATE | updateSpeakingPermissions | T-25, ADR-05 | AT-21 | Not started |
| VOICE-04 | Opt | [VOICE-04](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-04.md) | Cloud Functions: voice, voting, assistant | SPEAKING_EXCEPTION | updateSpeakingPermissions | ADR-05 | AT-22 | Not started |
| VOICE-05 | Opt | [VOICE-05](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-05.md) | Android app | — | — | QS-07 | AT-26 | Not started |
| SOS-01 | C | [SOS-01](requirements/Emergency%20SOS/SOS-01.md) | Cloud Functions: sos, RTDB | SOS_INCIDENT | createSOS | T-21, U-08 | AT-23 | Not started |
| SOS-02 | C | [SOS-02](requirements/Emergency%20SOS/SOS-02.md) | Android app, Cloud Functions: sos | SOS_RESPONSE | respondToSOS | ADR-09 | AT-23 | Not started |
| SOS-03 | C | [SOS-03](requirements/Emergency%20SOS/SOS-03.md) | Android app, Navigation SDK | device-local navigation, SOS_RESPONSE | respondToSOS | T-05 | AT-23; *AT-13* | Not started |
| SOS-04 | C | [SOS-04](requirements/Emergency%20SOS/SOS-04.md) | Android app | device-local dismissal | sos listener | — | AT-24 | Not started |
| SOS-05 | C | [SOS-05](requirements/Emergency%20SOS/SOS-05.md) | Cloud Functions: sos | SOS_INCIDENT | endSOS | T-24, U-05 | AT-24; *AT-27* | Not started |
| SOS-06 | C | [SOS-06](requirements/Emergency%20SOS/SOS-06.md) | Cloud Functions: sos, RTDB | SOS_INCIDENT.status | sos listener | U-09 | AT-24 | Not started |
| SOS-07 | C, Gate [S4] | [SOS-07](requirements/Emergency%20SOS/SOS-07.md) | Cloud Functions: sos, FCM, Android app | PUSH_TOKEN | FCM send, deep link | T-15, QS-06 | AT-25 | Not started |
| SOS-08 | AD | [SOS-08](requirements/Emergency%20SOS/SOS-08.md) | Cloud Functions: sos, FCM | SOS_INCIDENT | createSOS | T-21 | AT-39 | Not started |
| SOS-09 | AD | [SOS-09](requirements/Emergency%20SOS/SOS-09.md) | Android app, RTDB | SOS_INCIDENT, LATEST_LOCATION | listeners | — | AT-39 | Not started |
| SOS-10 | AD | [SOS-10](requirements/Emergency%20SOS/SOS-10.md) | Cloud Functions: rooms, sos | SOS_INCIDENT, PARTICIPATION | leaveRoom, endSOS | U-05 | AT-39 | Not started |
| UX-01 | C | [UX-01](requirements/Non-voice%20interaction/UX-01.md) | Android app | — | all voting, AI, SOS commands | U-02 | AT-11, AT-26 | Not started |
| UX-02 | C | [UX-02](requirements/Non-voice%20interaction/UX-02.md) | Android app | — | — | QS-07 | AT-26 | Not started |
| UX-03 | C | [UX-03](requirements/Non-voice%20interaction/UX-03.md) | Driver app, Cloud Functions: copilot | COPILOT_PROPOSAL | approveCopilotChange | T-23 | AT-15 | Not started |
| UX-04 | C | [UX-04](requirements/Non-voice%20interaction/UX-04.md) | Android app | — | host and driver commands | — | AT-40 | Not started |

## 2. Acceptance test coverage (AT-01 to AT-40)

| AT | Direct requirements | Supporting requirements |
| --- | --- | --- |
| AT-01 | NAV-01 | — |
| AT-02 | ROOM-01, ROOM-02 | ROOM-10 |
| AT-03 | ROOM-03, ROOM-04 | — |
| AT-04 | ROOM-05, ROOM-06 | — |
| AT-05 | LOC-01, LOC-02, LOC-03 | — |
| AT-06 | VOTE-01 | — |
| AT-07 | VOTE-02, VOTE-07, VOTE-09 | — |
| AT-08 | VOTE-02, VOTE-03 | — |
| AT-09 | VOTE-03, VOTE-04 | — |
| AT-10 | VOTE-05, VOTE-06 | — |
| AT-11 | VOTE-06, UX-01 | — |
| AT-12 | VOTE-08, VOTE-09 | — |
| AT-13 | NAV-02, NAV-03, NAV-04, VOTE-09 | SOS-03 |
| AT-14 | CP-01, CP-02, CP-03 | — |
| AT-15 | CP-04, UX-03 | — |
| AT-16 | CP-05, CP-06 | — |
| AT-17 | AI-01, AI-02, AI-03 | AI-09 |
| AT-18 | AI-04, AI-05, AI-06 | — |
| AT-19 | MUSIC-01, MUSIC-02, MUSIC-03, MUSIC-05 | — |
| AT-20 | MUSIC-04 | — |
| AT-21 | VOICE-01, VOICE-02, VOICE-03 | — |
| AT-22 | VOICE-04 | — |
| AT-23 | SOS-01, SOS-02, SOS-03 | — |
| AT-24 | SOS-04, SOS-05, SOS-06 | — |
| AT-25 | SOS-07 | — |
| AT-26 | UX-01, UX-02, VOICE-05 | — |
| AT-27 | PRD §5 permissions, §11 integrity (no single requirement) | ROOM-03, LOC-01, VOTE-01, VOTE-03, VOTE-09, CP-04, CP-05, SOS-05 |
| AT-28 | ROOM-07 | — |
| AT-29 | ROOM-08 | — |
| AT-30 | ROOM-09 | — |
| AT-31 | ROOM-10 | — |
| AT-32 | ROOM-11 | — |
| AT-33 | ROOM-12 | — |
| AT-34 | VOTE-03, VOTE-10, VOTE-11, VOTE-12 | — |
| AT-35 | VOTE-13 | — |
| AT-36 | CP-07, CP-08 | — |
| AT-37 | AI-07, AI-08, AI-09 | — |
| AT-38 | MUSIC-06 | — |
| AT-39 | SOS-08, SOS-09, SOS-10 | — |
| AT-40 | UX-04, NAV-05 | — |

All 40 acceptance tests map to at least one requirement; all 75 requirements map to at least one acceptance test.

## 3. Evidence layers required per requirement

Each requirement file lists the specific evidence. In general (PRD §14 validation layers):

| Layer | Tooling (Stack §2) | Typical requirements |
| --- | --- | --- |
| Business-rule unit tests | `node:test` on `lib/tally`, `lib/geo`, deadline helpers | VOTE-02..13, ROOM-02/10 |
| Security Rules tests | `@firebase/rules-unit-testing` on emulator | ROOM-12, LOC-01, MUSIC-02, AT-27 |
| Emulator integration tests | Functions + RTDB emulator, concurrent clients | ROOM, VOTE, CP, SOS flows |
| Device tests | Multiple authenticated phones on the device matrix | NAV, LOC, SOS-07, CP-02/03, MUSIC, VOICE |
| Spike records | S1-S5 results | Gated rows above |
| Usability sessions | Host, drivers/riders, passengers | UX-01..04 and core journeys |

## 4. Validation of this matrix

Checked by script on 3 December 2026: 75 requirement files exist, each ID appears once in Section 1 and is linked from the README; each requirement file has the ten sections in order, at least one `sequenceDiagram` and one `flowchart`, and no duplicated architecture flowchart; AT-01..AT-40 all appear in Section 2; all relative links and heading anchors in the package resolve; every decision ID referenced is defined in [09](09-decisions-and-open-questions.md). Mermaid blocks passed heuristic syntax checks (balanced blocks, quoted labels, no reserved node IDs) but were **not rendered** with a Mermaid parser.
