# AI destination assistant — feature design (AI-01 to AI-09)

Feature-level view of the whole AI assistant capability: one end-to-end sequence and one architecture diagram covering every AI requirement. Detailed per-requirement designs are in this folder: [AI-01](AI-01.md) · [AI-02](AI-02.md) · [AI-03](AI-03.md) · [AI-04](AI-04.md) · [AI-05](AI-05.md) · [AI-06](AI-06.md) · [AI-07](AI-07.md) · [AI-08](AI-08.md) · [AI-09](AI-09.md). Package index: [README](../../README.md).

**Status of this document: proposed target design.** Nothing here proves that code, cloud resources, provider accounts, or tests exist.

## Requirement identity and source

| Field | Value |
| --- | --- |
| Feature | AI destination assistant (core differentiator) |
| PRD source | [JalanTerus-PRD.md](../../../JalanTerus-PRD.md) §6.6; journey §7.4; §10 ILMU gate and AI grounding boundary; §13; §16 D-07 |
| Stack source | [Stack.md](../../../Stack.md) §9.1 (ILMU pipeline, shared AI audio, speech input), §13 spike S2 |
| Overall status | Confirmed; AI-07 and AI-08 are adopted defaults; ILMU text, STT, and TTS depend on **Feasibility gate S2** |

| ID | Requirement (PRD wording) | Status |
| --- | --- | --- |
| AI-01 | Integrate the intended ILMU service, referred to by the owner as ILMU Code. Confirm runtime API access, model, and speech entitlements during integration. | Confirmed; gate S2; DR-07 |
| AI-02 | Ask what category of place the group wants before recommending a destination. Then collect relevant preferences such as food type, budget, and preferred area. | Confirmed; gate S2 |
| AI-03 | Display a recommended place's name and description and provide spoken output. Share the recommendation and the AI conversation with participating members. | Confirmed; gate S2 |
| AI-04 | Support voice, buttons, and text. Map Yes, let's go to acceptance and Suggest another place to rejection of that recommendation. | Confirmed; voice path U-02 |
| AI-05 | Submit each recommendation through the ordinary route-voting process exactly once. Reuse eligibility, deadlines, results, and host fallback. Do not introduce a second approval vote. | Confirmed |
| AI-06 | After rejection, gather further preferences or alternatives from members, recommend another place, and start a new round. After approval, update the convoy destination and route. | Confirmed |
| AI-07 | An AI-sourced proposal records no automatic vote for anyone, including the member who started the AI session. Every eligible member votes normally. | Adopted default |
| AI-08 | Shared AI speech does not depend on Walkie-Talkie. The recommendation text is distributed through room state. The backend generates speech audio once per AI message, and each device plays it unless that member has muted AI audio. | Adopted default; gate S2 |
| AI-09 | Resolve every recommendation to a real place through the places provider before it becomes a proposal. Do not invent addresses, opening hours, prices, or availability. If information cannot be verified, state that uncertainty and offer another suggestion or manual search. | Confirmed |

## Purpose and scope

- **User need:** an undecided group gets relevant, real suggestions through a shared conversation they can see and hear, and decides with one normal vote.
- **Actors:** active members (any can start, answer, or vote); Cloud Functions (assistant handlers and the shared voting core); ILMU API (chat, speech-to-text, text-to-speech); Places API (New) Text Search; Cloud Storage (speech audio); Secret Manager (keys); host (tie-break via the normal voting rules).
- **Triggers:** a member opens the assistant and sends text or speech; the model proposes a place; an AI round closes; a member closes the session.
- **Preconditions:** room Active; member Active; ILMU runtime access confirmed (a coding-tool subscription does not imply it, PRD §10); keys in Secret Manager.
- **Postconditions:** a shared conversation and recommendation visible to all active members; speech generated once per assistant message; every grounded recommendation proposed through one ordinary round with no automatic vote; approved results applied through the normal route path; rejected results lead to more preferences and a new round.
- **Out of scope:** device-side ILMU calls; a separate AI approval step; invented place facts; AI control of Spotify or permissions; relaying AI audio through Walkie-Talkie.

## Rules and authorization

| # | Rule | Requirement | Enforced by |
| --- | --- | --- | --- |
| R1 | Only Cloud Functions call ILMU, with a key from Secret Manager; base URL, model ID, and payloads come from current ILMU docs (none assumed). English and Malay targeted. `sendAssistantMessage` requires active membership. | AI-01 | Assistant handlers |
| R2 | The backend owns the session `stage` (`category` -> `preferences` -> `recommended`) and asks the model for structured output (fields Proposed, pending S2). A place suggestion before a category is captured is discarded and the category question re-asked. | AI-02 | Stage controller |
| R3 | Conversation and recommendation are stored in `aiSessions` and readable by active members only ("participating members" = active members, Proposed). Name and verified fields come from Places; model text is labelled "AI description". | AI-03, AI-09 | RTDB Rules, assistant |
| R4 | Every suggestion must resolve via Places Text Search (location bias near the convoy, Proposed) to a place ID before it can become a proposal; otherwise the assistant states the uncertainty and offers another suggestion or manual search. Excluded places from earlier rejections are filtered. | AI-09, AI-06 | Grounding gate |
| R5 | Speech: ILMU TTS once per assistant message ID, saved to `rooms/{roomId}/ai/{sessionId}/{messageId}.{ext}` (format TBD); Storage deny-all; `getAssistantSpeech` checks active membership and returns a short-lived signed URL (lifetime TBD, U-15). AI audio mute is device-local; text always shown. Independent of Walkie-Talkie. | AI-03, AI-08 | Assistant handlers, Storage rules |
| R6 | Recommendation answers are the round's vote buttons: "Yes, let's go" = `castVote(accept)`, "Suggest another place" = `castVote(reject)`. Voice votes use a deterministic grammar over speech-to-text (U-02); conversation speech is uploaded and transcribed by ILMU STT, with Android on-device recognition only as a fallback. Microphone only after an explicit tap. | AI-04 | App, assistant, voting core |
| R7 | A grounded recommendation is proposed through the same voting core as member proposals (`source = ai`); exactly once, guarded by a transaction on the recommendation's `proposalId`. Busy room -> recommendation stays pending; any active member can submit it later with `startVote(recommendationRef)` (Proposed). Eligibility, deadlines, tally, host fallback reused. | AI-05 | Voting core |
| R8 | `source = ai` rounds open with zero votes for everyone, including the session starter; a 0-0 result is a tie and goes to host fallback. | AI-07 | Voting core |
| R9 | AI round outcomes are fed back to the assistant: Rejected (and Kept, Proposed) -> stage back to `preferences`, place excluded, new recommendation, new round; Applied -> session closed (Proposed). One active AI session per room and `closeAssistantSession` are Proposed (U-11). | AI-06 | Finalizer hook, assistant |
| R10 | Model output can never grant permissions, skip voting, or write the route. | All | Architecture |

## Happy-path sequence

One assistant session covering all nine requirements: credentials and voice input, category-first conversation, grounding, shared text and speech, one ordinary round with no automatic vote, rejection leading to a new recommendation, and approval.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant Asst as Assistant handlers
    participant AI as ILMU API
    participant PL as Places API
    participant ST as Cloud Storage
    participant DB as RTDB
    participant Vote as Voting core
    Note over M,AI: AI-01 and AI-04 start by text or voice, backend-held key
    M->>MA: open assistant, tap mic, speak
    MA->>Asst: sendAssistantMessage(roomId, audio)
    Asst->>Asst: requireActiveMember, read ILMU key from Secret Manager
    Asst->>AI: speech-to-text(audio)
    alt transcript returned
        AI-->>Asst: transcript
    else STT unavailable
        AI-->>Asst: error, member uses text or on-device recognizer
    end
    Note over Asst,DB: AI-02 category first, then preferences
    Asst->>DB: aiSessions/s stage category, member message
    Asst->>AI: chat(stage category instructions, conversation)
    AI-->>Asst: question: what kind of place?
    MA->>Asst: sendAssistantMessage("food") by text or quick reply
    Asst->>AI: chat(conversation)
    AI-->>Asst: structured category food, question about budget and area
    Asst->>DB: stage preferences, assistant question
    MA->>Asst: sendAssistantMessage("cheap, near Ipoh")
    Asst->>AI: chat(stage preferences)
    AI-->>Asst: structured placeQuery
    Note over Asst,PL: AI-09 ground the suggestion in a real place
    Asst->>PL: Text Search(placeQuery, location bias)
    alt matching place
        PL-->>Asst: placeId, name, address
    else no match or Places unavailable
        Asst->>DB: message: could not verify this place, offer another or manual search
    end
    Note over Asst,DB: AI-03 and AI-08 shared text and speech once per message
    Asst->>DB: recommendation (placeId, Places fields, labelled AI description)
    Asst->>AI: text-to-speech(assistant message)
    AI-->>Asst: audio
    Asst->>ST: save rooms/r/ai/s/m once
    Asst->>DB: message speechPath
    DB-->>MA: recommendation card and conversation (all active members)
    alt AI audio not muted on this device
        MA->>Asst: getAssistantSpeech(s, m)
        Asst-->>MA: short-lived signed URL
        MA->>ST: download and play
    else muted
        MA->>MA: show text only
    end
    Note over Asst,Vote: AI-05 and AI-07 one ordinary round, no automatic vote
    Asst->>Vote: startVote(source ai, recommendationRef)
    Vote->>DB: Txn recommendation.proposalId if empty, round open, zero votes
    alt slot busy
        Vote-->>Asst: ROUND_BUSY, recommendation stays pending
    end
    Note over M,Vote: AI-04 answers are the vote buttons
    M->>MA: tap Suggest another place
    MA->>Vote: castVote(roundId, reject)
    Vote->>DB: round closes rejected (normal tally)
    Note over Asst,Vote: AI-06 rejection leads to more preferences and a new round
    Vote->>Asst: outcome rejected for session s
    Asst->>DB: stage preferences, exclude rejected place
    Asst->>AI: chat(what should be different?, excluded places)
    AI-->>Asst: new placeQuery after member replies
    Asst->>PL: Text Search(new query)
    PL-->>Asst: new placeId
    Asst->>Vote: startVote(source ai, new recommendation)
    M->>MA: tap Yes, let's go
    MA->>Vote: castVote(roundId, accept)
    Vote->>DB: approved, route applied (VOTE-09, VOTE-13)
    Vote->>Asst: outcome applied
    Asst->>DB: session closed
```

## Requirement-focused system architecture

Whole AI slice: the assistant handlers wrap every model call in a stage controller and a grounding gate, store shared text in RTDB and speech in Storage, and hand recommendations to the same voting core members use.

```mermaid
flowchart LR
    subgraph Device["Member devices (untrusted)"]
        Chat["Assistant chat: text field, quick replies, mic tap"]
        Card["Recommendation round card: Yes, let's go / Suggest another place"]
        Player["Audio player with local AI mute"]
    end
    subgraph GCP["Trusted backend, asia-southeast1"]
        Asst["Cloud Functions: sendAssistantMessage, getAssistantSpeech, closeAssistantSession"]
        Stage["Stage controller: category, preferences, recommended"]
        Gate{"Grounding gate: placeId resolved?"}
        Client["lib/ilmu client"]
        Sec["Secret Manager: ILMU key, Maps server key"]
        Vote["Voting core: startVote, castVote, finalizer, apply"]
        Sess[("RTDB: aiSessions: stage, messages, recommendations")]
        Rounds[("RTDB: proposals, rounds")]
        Route[("RTDB: rooms/r/route")]
        ST[("Cloud Storage: speech objects, deny-all rules")]
    end
    subgraph Providers["External providers"]
        ILMU["ILMU API: chat, STT, TTS"]
        Places["Places API Text Search"]
    end
    Chat -->|"text or audio messages"| Asst
    Asst -->|"current stage"| Stage
    Stage -->|"prompts, audio"| Client
    Sec -->|"keys"| Client
    Client -->|"HTTPS with key"| ILMU
    ILMU -->|"structured reply, transcript, audio"| Client
    Stage -->|"placeQuery"| Gate
    Gate -->|"Text Search"| Places
    Places -->|"placeId, name, address"| Gate
    Gate -->|"unresolved: uncertainty message"| Sess
    Gate -->|"resolved recommendation"| Sess
    Asst -->|"speech once per message"| ST
    Asst -->|"messages, speechPath"| Sess
    Sess -->|"shared conversation and card"| Chat
    Player -->|"getAssistantSpeech"| Asst
    ST -->|"signed URL download"| Player
    Gate -->|"source ai proposal, exactly once"| Vote
    Card -->|"castVote accept or reject"| Vote
    Vote -->|"round, zero automatic votes"| Rounds
    Vote -->|"approved: new version"| Route
    Vote -->|"outcome rejected, kept, applied"| Asst
```

## State and data

| Entity | Path | Key fields | Writer | Lifecycle | Requirement |
| --- | --- | --- | --- | --- | --- |
| AI_SESSION | `rooms/{r}/aiSessions/{sessionId}` | `status` (active/closed), `startedBy`, `stage`, captured category and preferences (Proposed), excluded place IDs (Proposed) | Assistant handlers | Active until closed or room end; one active per room (Proposed) | AI-02, AI-06 |
| AI_MESSAGE | `aiSessions/{s}/messages/{messageId}` | `author` (member/assistant), `authorUid?`, `text`, `createdAt`, `speechPath?` | Assistant handlers | Deleted at room end | AI-03 |
| PLACE_RECOMMENDATION | `aiSessions/{s}/recommendations/{id}` | `placeId` (required), Places fields, labelled AI description, `proposalId?`, `roundId?` | Assistant handlers | Deleted at room end | AI-05, AI-09 |
| SPEECH_OBJECT | Storage `rooms/{roomId}/ai/{sessionId}/{messageId}.{ext}` | audio (format TBD) | Assistant handlers | Once per message; folder deleted at room end | AI-08 |
| PROPOSAL / ROUND / VOTE | `rooms/{r}/proposals`, `rounds` | `source = ai`; no votes at open | Voting core | As voting feature | AI-05, AI-07 |
| AI audio mute, recorded audio before upload | Device | preference / temporary | App | Device-local; raw audio not stored after transcription (Proposed) | AI-04, AI-08 |

Session stage lifecycle: `category` -> `preferences` -> `recommended` -> (rejected or kept) back to `preferences`, or (applied) closed. Entity detail: [03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant).

## Failure, retry, and recovery

| Case | Requirement | Handling | Authoritative state afterwards |
| --- | --- | --- | --- |
| No ILMU runtime entitlement | AI-01 | S2 fails; disabled or text-only assistant needs product acceptance | No AI |
| ILMU outage, quota, rate limit | AI-01, AI-02 | `PROVIDER_UNAVAILABLE`; text/buttons remain; manual destination search offered | Session unchanged |
| Same message retried | AI-01, AI-08 | Client message ID dedupes message and speech (Proposed) | One message, one audio object |
| Model ignores structure | AI-02 | Treated as a plain question; stage unchanged; one retry (Proposed) | Current stage |
| Model suggests a place before category | AI-02 | Suggestion discarded; category re-asked | Stage `category` |
| Place cannot be resolved / Places outage | AI-09 | Uncertainty message; no proposal; another suggestion or manual search | No proposal |
| TTS fails | AI-03, AI-08 | Text only for that message; no fake audio | Message without speech |
| Signed URL expired / Left member requests it | AI-08 | Request a new URL / `NOT_ACTIVE_MEMBER` | — |
| Mic permission denied / STT unavailable / ambiguous transcript | AI-04 | Buttons and text; on-device recognizer fallback; no vote cast from ambiguous speech | Unchanged |
| Room busy when recommending | AI-05 | Recommendation pending; member submits later with `recommendationRef` | Existing round |
| Duplicate submission | AI-05 | Existing round returned | One round |
| Crash between guard and round creation | AI-05 | Repair clears `proposalId` if its round does not exist (Proposed) | Pending recommendation |
| 0-0 result on an AI round | AI-07 | Tie -> host fallback / Kept after 2 minutes | Current route |
| Approved but route apply fails | AI-06 | Apply Failed and retry per VOTE-13; session stays open | Previous route |
| No further suggestion found | AI-06 | Assistant says so and offers manual search | Session open |
| S2 speech fails overall | AI-08 | Fallback device-side TTS of shared text, which changes AI-08 and needs product acceptance | — |

## Interfaces and contracts

| Command / interface | Caller | Purpose | Main errors | Requirement |
| --- | --- | --- | --- | --- |
| `sendAssistantMessage(roomId, sessionId?, text? or audio?)` | Active member | Start or continue the conversation | `NOT_ACTIVE_MEMBER`, `AI_SESSION_BUSY`, `PROVIDER_UNAVAILABLE`, `PLACE_UNRESOLVED`, `ROUND_BUSY` | AI-01, 02, 04, 06 |
| `getAssistantSpeech(roomId, sessionId, messageId)` | Active member | Signed URL for speech | `NOT_ACTIVE_MEMBER`, `not-found` | AI-03, 08 |
| `closeAssistantSession(roomId, sessionId)` *(Proposed, not in Stack)* | Active member | End session (also clears voice exception) | `NOT_ACTIVE_MEMBER` | AI-06 |
| `startVote(source ai or recommendationRef)` | Assistant core / active member | Propose exactly once, no automatic vote | `ROUND_BUSY`, `PLACE_UNRESOLVED` | AI-05, 07 |
| `castVote(roundId, accept or reject)` | Frozen-list voter | "Yes, let's go" / "Suggest another place" | `NOT_ELIGIBLE`, `VOTE_FINAL`, `ROUND_CLOSED` | AI-04 |
| ILMU chat, speech-to-text, text-to-speech | Backend | Conversation and speech | provider errors | AI-01 to 04, 08 |
| Places API (New) Text Search | Backend | Grounding | provider errors | AI-09 |

Full contracts: [04 §7 AI assistant](../../04-interfaces-and-command-contracts.md#7-ai-assistant), [04 §5 Voting](../../04-interfaces-and-command-contracts.md#5-voting), [04 §13 provider calls](../../04-interfaces-and-command-contracts.md#13-provider-calls-backend-unless-noted).

## Acceptance and test traceability

| Requirement | Acceptance tests | Evidence needed (none run yet) |
| --- | --- | --- |
| AI-01 | AT-17 | S2 record: base URL, auth, model ID, structured output, English and Malay, latency, rate limits, data terms |
| AI-02 | AT-17 | Unit: stage controller rejects early suggestions (labelled fixtures); S2: category-first conversation |
| AI-03 | AT-17 | Emulator: conversation visible to active, denied to Left; device: same card and audio on two phones |
| AI-04 | AT-18 | Unit: grammar mapping (English; Malay TBD); device: complete a decision with buttons only, voice only, text only |
| AI-05 | AT-18 | Emulator: concurrent submissions -> one round; no extra confirmation step |
| AI-06 | AT-18 | Emulator (stubbed model, labelled): rejected place not re-recommended; session closes after Applied |
| AI-07 | AT-37 | Unit: `source = ai` writes zero votes, `member` writes one |
| AI-08 | AT-37 | Storage emulator: one object per message on retries; Rules: direct read denied; device: playback without Walkie-Talkie, mute respected |
| AI-09 | AT-37; supporting AT-17 | Unit: grounding gate with recorded Places responses (labelled); S2: suggestion resolves to a routable place ID |

## Open questions and feasibility gates

- **S2 ILMU text and speech** — runtime access, model, structured output, English and Malay, STT input formats from Android recordings, TTS format and playback, latency, data terms; fallback is text-only AI with on-device speech, which needs product acceptance ([08](../../08-integrations-and-feasibility-gates.md)).
- [DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) model, speech access, languages, audio formats.
- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns) voice command recognition path; [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns) session lifecycle, one active session per room, Kept handling; [U-15](../../09-decisions-and-open-questions.md#newly-identified-unknowns) signed URL lifetime and audio format; [U-27](../../09-decisions-and-open-questions.md#newly-identified-unknowns) mode and duration for AI rounds.
- Which Places fields are displayed: TBD.
