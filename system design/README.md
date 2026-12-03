# JalanTerus system design package

| Field | Value |
| --- | --- |
| Package version | 1.0 (draft) |
| Prepared | 3 December 2026, Asia/Kuala_Lumpur |
| Sources | [JalanTerus-PRD.md](../JalanTerus-PRD.md) v1.1, [Stack.md](../Stack.md) v1.1 |
| Status | **Proposed target design.** Nothing here is evidence that code, cloud resources, provider accounts, or tests exist. At the time of writing the workspace contained no application code. |

## Source of truth

1. **Product behaviour** comes from the PRD. If this package and the PRD disagree on behaviour, the PRD wins and this package must be corrected.
2. **Technical baseline** comes from the Stack. This package refines it into components, contracts, and data paths; it does not prove any provider capability.
3. **This package** owns the proposed architecture, logical command contracts, and traceability. Every conflict, gap, or new decision is recorded in [09-decisions-and-open-questions.md](09-decisions-and-open-questions.md) rather than silently resolved.

### Status labels used everywhere

| Label | Meaning |
| --- | --- |
| **Confirmed** | Owner-confirmed product rule or requirement from the PRD. |
| **Adopted default** | PRD working default for a formerly open decision; changeable without reopening owner rules. |
| **Proposed** | Design choice made in this package or recommended by the Stack; not owner-approved. |
| **Assumption** | Taken as true to proceed; must be checked. |
| **Feasibility gate** | Depends on an unproven provider or device capability (Stack spikes S1-S5 and related checks). |
| **Decision required** | Cannot be completed correctly until someone decides. Tracked by ID in the decision register. |
| **TBD** | Value not given by the sources; do not invent it in code. |

## Document map

The package follows an arc42-inspired order (goals, context, solution, building blocks, runtime, deployment, cross-cutting, quality, risks, traceability) and C4-inspired viewpoints (context, container, component, dynamic, deployment).

| Document | Viewpoint / purpose |
| --- | --- |
| [00-system-overview.md](00-system-overview.md) | Goals, modes, scope, drivers, constraints, quality goals |
| [01-context-and-stakeholders.md](01-context-and-stakeholders.md) | System context, people, external systems, trust boundaries |
| [02-system-architecture.md](02-system-architecture.md) | Container, component, deployment/runtime views; state ownership; request flows |
| [03-data-model-and-erd.md](03-data-model-and-erd.md) | Conceptual ERD, entities, RTDB/Storage physical mapping, transactions, retention |
| [04-interfaces-and-command-contracts.md](04-interfaces-and-command-contracts.md) | Logical commands, tasks, client writes, provider calls, error categories |
| [05-security-privacy-and-threat-model.md](05-security-privacy-and-threat-model.md) | Assets, STRIDE threats, permissions, Rules boundaries, privacy |
| [06-reliability-performance-and-observability.md](06-reliability-performance-and-observability.md) | Consistency, retries, idempotency, sizing, telemetry |
| [07-deployment-and-environments.md](07-deployment-and-environments.md) | Environments, emulator, configuration, secrets, release gates |
| [08-integrations-and-feasibility-gates.md](08-integrations-and-feasibility-gates.md) | Integration register, spikes S1-S5, fallbacks |
| [09-decisions-and-open-questions.md](09-decisions-and-open-questions.md) | Open decisions, conflicts, new unknowns, proposed architecture decisions |
| [10-requirement-traceability.md](10-requirement-traceability.md) | 75 requirements x components x data x AT-01..AT-40 |

## Requirement design files (75)

Each file under [requirements/](requirements/) has the same ten sections and two Mermaid diagrams (a `sequenceDiagram` and a requirement-specific `flowchart`).

**Navigation (5):** [NAV-01](requirements/Navigation/NAV-01.md) · [NAV-02](requirements/Navigation/NAV-02.md) · [NAV-03](requirements/Navigation/NAV-03.md) · [NAV-04](requirements/Navigation/NAV-04.md) · [NAV-05](requirements/Navigation/NAV-05.md)

**Convoy room entry and membership (12):** [ROOM-01](requirements/Convoy%20room%20entry%20and%20membership/ROOM-01.md) · [ROOM-02](requirements/Convoy%20room%20entry%20and%20membership/ROOM-02.md) · [ROOM-03](requirements/Convoy%20room%20entry%20and%20membership/ROOM-03.md) · [ROOM-04](requirements/Convoy%20room%20entry%20and%20membership/ROOM-04.md) · [ROOM-05](requirements/Convoy%20room%20entry%20and%20membership/ROOM-05.md) · [ROOM-06](requirements/Convoy%20room%20entry%20and%20membership/ROOM-06.md) · [ROOM-07](requirements/Convoy%20room%20entry%20and%20membership/ROOM-07.md) · [ROOM-08](requirements/Convoy%20room%20entry%20and%20membership/ROOM-08.md) · [ROOM-09](requirements/Convoy%20room%20entry%20and%20membership/ROOM-09.md) · [ROOM-10](requirements/Convoy%20room%20entry%20and%20membership/ROOM-10.md) · [ROOM-11](requirements/Convoy%20room%20entry%20and%20membership/ROOM-11.md) · [ROOM-12](requirements/Convoy%20room%20entry%20and%20membership/ROOM-12.md)

**Live locations (3):** [LOC-01](requirements/Live%20locations/LOC-01.md) · [LOC-02](requirements/Live%20locations/LOC-02.md) · [LOC-03](requirements/Live%20locations/LOC-03.md)

**Proposals and voting (13):** [VOTE-01](requirements/Proposals%20and%20voting/VOTE-01.md) · [VOTE-02](requirements/Proposals%20and%20voting/VOTE-02.md) · [VOTE-03](requirements/Proposals%20and%20voting/VOTE-03.md) · [VOTE-04](requirements/Proposals%20and%20voting/VOTE-04.md) · [VOTE-05](requirements/Proposals%20and%20voting/VOTE-05.md) · [VOTE-06](requirements/Proposals%20and%20voting/VOTE-06.md) · [VOTE-07](requirements/Proposals%20and%20voting/VOTE-07.md) · [VOTE-08](requirements/Proposals%20and%20voting/VOTE-08.md) · [VOTE-09](requirements/Proposals%20and%20voting/VOTE-09.md) · [VOTE-10](requirements/Proposals%20and%20voting/VOTE-10.md) · [VOTE-11](requirements/Proposals%20and%20voting/VOTE-11.md) · [VOTE-12](requirements/Proposals%20and%20voting/VOTE-12.md) · [VOTE-13](requirements/Proposals%20and%20voting/VOTE-13.md)

**Co-Pilot (8):** [CP-01](requirements/Co-Pilot/CP-01.md) · [CP-02](requirements/Co-Pilot/CP-02.md) · [CP-03](requirements/Co-Pilot/CP-03.md) · [CP-04](requirements/Co-Pilot/CP-04.md) · [CP-05](requirements/Co-Pilot/CP-05.md) · [CP-06](requirements/Co-Pilot/CP-06.md) · [CP-07](requirements/Co-Pilot/CP-07.md) · [CP-08](requirements/Co-Pilot/CP-08.md)

**AI destination assistant (9):** [AI-01](requirements/AI%20destination%20assistant/AI-01.md) · [AI-02](requirements/AI%20destination%20assistant/AI-02.md) · [AI-03](requirements/AI%20destination%20assistant/AI-03.md) · [AI-04](requirements/AI%20destination%20assistant/AI-04.md) · [AI-05](requirements/AI%20destination%20assistant/AI-05.md) · [AI-06](requirements/AI%20destination%20assistant/AI-06.md) · [AI-07](requirements/AI%20destination%20assistant/AI-07.md) · [AI-08](requirements/AI%20destination%20assistant/AI-08.md) · [AI-09](requirements/AI%20destination%20assistant/AI-09.md)

**Spotify playlist and music (6):** [MUSIC-01](requirements/Spotify%20playlist%20and%20music/MUSIC-01.md) · [MUSIC-02](requirements/Spotify%20playlist%20and%20music/MUSIC-02.md) · [MUSIC-03](requirements/Spotify%20playlist%20and%20music/MUSIC-03.md) · [MUSIC-04](requirements/Spotify%20playlist%20and%20music/MUSIC-04.md) · [MUSIC-05](requirements/Spotify%20playlist%20and%20music/MUSIC-05.md) · [MUSIC-06](requirements/Spotify%20playlist%20and%20music/MUSIC-06.md)

**Walkie-Talkie and mute controls (5, optional feature):** [VOICE-01](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-01.md) · [VOICE-02](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-02.md) · [VOICE-03](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-03.md) · [VOICE-04](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-04.md) · [VOICE-05](requirements/Walkie-Talkie%20and%20mute%20controls/VOICE-05.md)

**Emergency SOS (10):** [SOS-01](requirements/Emergency%20SOS/SOS-01.md) · [SOS-02](requirements/Emergency%20SOS/SOS-02.md) · [SOS-03](requirements/Emergency%20SOS/SOS-03.md) · [SOS-04](requirements/Emergency%20SOS/SOS-04.md) · [SOS-05](requirements/Emergency%20SOS/SOS-05.md) · [SOS-06](requirements/Emergency%20SOS/SOS-06.md) · [SOS-07](requirements/Emergency%20SOS/SOS-07.md) · [SOS-08](requirements/Emergency%20SOS/SOS-08.md) · [SOS-09](requirements/Emergency%20SOS/SOS-09.md) · [SOS-10](requirements/Emergency%20SOS/SOS-10.md)

**Non-voice interaction (4):** [UX-01](requirements/Non-voice%20interaction/UX-01.md) · [UX-02](requirements/Non-voice%20interaction/UX-02.md) · [UX-03](requirements/Non-voice%20interaction/UX-03.md) · [UX-04](requirements/Non-voice%20interaction/UX-04.md)

Coverage: 75 of 75 PRD functional requirements; AT-01 through AT-40 all mapped in [10-requirement-traceability.md](10-requirement-traceability.md).

## Diagram conventions

All diagrams are editable Mermaid using only `flowchart`, `sequenceDiagram`, `erDiagram`, and `stateDiagram-v2`. No HTML, icons, or plugins.

**Canonical names** (use them unchanged in new diagrams):

| Name in diagrams | Meaning |
| --- | --- |
| Android app | JalanTerus client (Compose UI, ViewModels, repositories, device services). Prefixed by role when two phones matter: Host app, Member app, Entrant app, Driver app, Co-pilot app. |
| TripLocationService | Android location foreground service using Fused Location Provider |
| Navigation SDK / Places SDK | Google SDKs running inside the app |
| Firebase Auth | Firebase Authentication with Google Sign-In |
| RTDB | Firebase Realtime Database, asia-southeast1 |
| Cloud Functions | Trusted TypeScript Cloud Functions (2nd gen), asia-southeast1; a domain suffix such as "Cloud Functions: voting" names the handler group |
| Cloud Tasks | Firebase task queue functions backed by Cloud Tasks |
| Cloud Scheduler | Scheduled function trigger (hourly sweep) |
| Cloud Storage | Backend-only bucket for generated AI speech |
| Secret Manager | Cloud Secret Manager via Functions secret parameters |
| FCM | Firebase Cloud Messaging |
| Firebase Hosting | Serves `assetlinks.json` for App Links |
| Routes API / Places API | Google Maps Platform web services called by the backend |
| ILMU API | ILMU runtime text, speech-to-text, text-to-speech |
| Spotify | Spotify Web API, Accounts (PKCE), and App Remote |
| LiveKit Cloud | Optional group voice provider |

**Flowchart boundaries:** `Device` subgraph = untrusted client; `GCP` subgraph = trusted backend and managed services in asia-southeast1 (Hosting and FCM are global Firebase services and are drawn there for simplicity); `Providers` subgraph = external systems not operated by JalanTerus. Cylinders `[( )]` are data stores. Every arrow is labelled with the data or action it carries.

**Sequence conventions:** `alt` = authorization failure, rejection, stale data, or provider failure; `opt` = optional step; `loop` = periodic work. "Txn" in a message means an RTDB transaction.

## Rules for future developers and AI coding agents

1. Read the PRD requirement first, then its file in [requirements/](requirements/), then the linked contract in [04](04-interfaces-and-command-contracts.md) and entity in [03](03-data-model-and-erd.md).
2. Do not implement anything marked **Decision required** or **TBD** with an invented value. Implement unaffected parts and leave a visible TODO referencing the decision ID.
3. Command names (`requestJoin`, `castVote`, ...) are logical operations, not mandatory deployed function names or provider APIs. Group them into a few deployed handlers per domain.
4. Never mark a feasibility-gated capability complete because a mock or a drawn line works; see [08](08-integrations-and-feasibility-gates.md).
5. **When product behaviour changes:** update the PRD first, then the affected requirement files, [10](10-requirement-traceability.md), and [09](09-decisions-and-open-questions.md). **When a technical choice changes:** update the Stack, then [02](02-system-architecture.md)-[08](08-integrations-and-feasibility-gates.md) and the affected requirement diagrams. **When code lands:** record evidence in the traceability matrix; never edit this package to claim a test passed without the test output.
6. Keep canonical diagram names consistent; add new names to the table above.
