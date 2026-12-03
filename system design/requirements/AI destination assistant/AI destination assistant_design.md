# AI destination assistant — combined design

| Field | Value |
| --- | --- |
| Domain | AI destination assistant (§6.6 of JalanTerus-PRD.md) |
| Requirements | AI-01 to AI-09 (9) |
| Sources | JalanTerus-PRD.md v1.1, Stack.md v1.1 |
| Status | **Proposed target design.** Not evidence that code, cloud resources, provider accounts, or tests exist. |
| Generated from | `system design/requirements/AI-*.md` (those files remain the source; regenerate this file after editing them) |

This file is self-contained for sharing: decision IDs, error codes, and status labels it uses are copied into the appendix. Links into the wider package (`../...`) work when this folder sits inside `system design/`.

## Contents

- [AI-01 — Integrate the ILMU service](#ai-01--integrate-the-ilmu-service)
- [AI-02 — Ask the category first, then gather preferences](#ai-02--ask-the-category-first-then-gather-preferences)
- [AI-03 — Shared recommendation text, description, and spoken output](#ai-03--shared-recommendation-text-description-and-spoken-output)
- [AI-04 — Voice, buttons, and text; recommendation answers map to Accept and Reject](#ai-04--voice-buttons-and-text-recommendation-answers-map-to-accept-and-reject)
- [AI-05 — Each recommendation enters the ordinary vote exactly once](#ai-05--each-recommendation-enters-the-ordinary-vote-exactly-once)
- [AI-06 — After rejection, gather more and recommend again; after approval, update the route](#ai-06--after-rejection-gather-more-and-recommend-again-after-approval-update-the-route)
- [AI-07 — AI proposals record no automatic vote](#ai-07--ai-proposals-record-no-automatic-vote)
- [AI-08 — Shared AI speech without Walkie-Talkie](#ai-08--shared-ai-speech-without-walkie-talkie)
- [AI-09 — Ground every recommendation in a real place](#ai-09--ground-every-recommendation-in-a-real-place)
- [Appendix A — Status labels](#appendix-a--status-labels)
- [Appendix B — Decisions referenced in this domain](#appendix-b--decisions-referenced-in-this-domain)
- [Appendix C — Error categories](#appendix-c--error-categories)

---

## AI-01 — Integrate the ILMU service


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-01 |
| Category | AI destination assistant |
| PRD source | §6.6; §10 ILMU gate; §16 D-07 |
| Requirement text | "Integrate the intended ILMU service, referred to by the owner as ILMU Code. Confirm runtime API access, model, and speech entitlements during integration." |
| Status | **Confirmed.** **Feasibility gate S2.** Model/speech/languages/formats **Decision required** ([DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

### Purpose and scope

- **User need:** an assistant that helps an undecided group pick a place.
- **Actors:** active members, Cloud Functions (assistant), ILMU API, Secret Manager.
- **Trigger:** a member sends the first assistant message.
- **Preconditions:** ILMU runtime API access confirmed (a coding-tool subscription does not imply runtime access, PRD §10); key stored in Secret Manager.
- **Postconditions:** backend can call ILMU text, speech-to-text, and text-to-speech surfaces; failures are surfaced without breaking other features.
- **Out of scope:** calling ILMU from the device; embedding the key in the APK.

### Rules and authorization

- Only Cloud Functions call ILMU, using a Secret Manager key via Functions secret parameters (Stack §9.1, §11).
- `sendAssistantMessage` requires `requireActiveMember`.
- Base URL, model ID, and request/response shapes come from current ILMU documentation at implementation time; none are assumed here. Targeted languages: English and Malay (PRD D-07).
- Model output cannot grant permissions, skip voting, or write the route (Stack §9.1).
- ILMU data-use terms are checked in S2 before real conversations are sent ([05 §11](../../05-security-privacy-and-threat-model.md#11-provider-data-flows-privacy)).

### Happy-path sequence

First assistant call with backend-held credentials; provider failure is isolated.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant Fn as Cloud Functions
    participant SM as Secret Manager
    participant AI as ILMU API
    participant DB as RTDB
    M->>MA: open assistant, type "help us choose"
    MA->>Fn: sendAssistantMessage(roomId, text)
    Fn->>Fn: requireActiveMember
    Fn->>SM: ILMU key (secret parameter)
    Fn->>AI: chat request (model, stage instructions, conversation)
    alt success
        AI-->>Fn: assistant reply
        Fn->>DB: aiSessions/s messages (member, assistant)
        DB-->>MA: conversation updated for all members
    else auth, entitlement, quota, or outage
        AI-->>Fn: error
        Fn-->>MA: unavailable PROVIDER_UNAVAILABLE
        MA-->>M: assistant unavailable, retry or search manually
    end
```

### Requirement-focused system architecture

ILMU sits behind one backend client; the key never crosses into the device.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        UI["Assistant screen"]
    end
    subgraph GCP["Trusted backend"]
        Asst["Cloud Functions: assistant"]
        Client["lib/ilmu client"]
        SM["Secret Manager: ILMU key"]
        Sess[("RTDB: aiSessions")]
    end
    subgraph Providers["External"]
        ILMU["ILMU API: text, STT, TTS"]
    end
    UI -->|"sendAssistantMessage"| Asst
    Asst -->|"requests"| Client
    SM -->|"key"| Client
    Client -->|"HTTPS with key"| ILMU
    ILMU -->|"reply, transcript, audio"| Client
    Asst -->|"messages"| Sess
    Sess -->|"shared conversation"| UI
```

### State and data

- AI_SESSION and AI_MESSAGE ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)); deleted at room end.
- Secrets: Secret Manager only.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| No runtime entitlement | S2 fails; text-only or disabled assistant needs product acceptance ([08](../../08-integrations-and-feasibility-gates.md), I-10) |
| Rate limit / quota | `PROVIDER_UNAVAILABLE`; retry later; manual search |
| Retry of same message | Client message ID dedupes (Proposed) |
| Unsupported language | Recorded in S2 |

### Interfaces and contracts

- `sendAssistantMessage` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)); ILMU text/STT/TTS (I-10..I-12).

### Acceptance and test traceability

- **AT-17** (direct): verify actual provider integration (category first, real routable place, readable and spoken information).
- S2 record: base URL, auth, model ID, structured output, English and Malay, latency, rate limits, data terms.
- Emulator: assistant module with a labelled stub client for non-provider logic only.

### Open questions and feasibility gates

- S2; [DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## AI-02 — Ask the category first, then gather preferences


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-02 |
| Category | AI destination assistant |
| PRD source | §6.6; journey §7.4 step 2 |
| Requirement text | "Ask what category of place the group wants before recommending a destination. Then collect relevant preferences such as food type, budget, and preferred area." |
| Status | **Confirmed.** Structured-output capability depends on **Feasibility gate S2**. |

### Purpose and scope

- **User need:** recommendations fit what the group actually wants.
- **Actors:** members (any can answer), Cloud Functions (stage control), ILMU.
- **Trigger:** a new AI session or each member reply.
- **Preconditions:** active session.
- **Postconditions:** session stage advances `category` -> `preferences` -> `recommended`; no recommendation before a category is captured.
- **Out of scope:** a fixed preference questionnaire (examples only in PRD).

### Rules and authorization

- The backend owns `stage`; the model is instructed per stage and asked for structured output (fields such as `stage`, `category`, `preferences`, `question`, `placeQuery`, **Proposed** pending S2).
- If the model returns a place suggestion while `category` is unset, the backend discards it and re-asks the category question (enforcement does not rely on prompt compliance).
- Any active member may answer; answers are appended to the shared conversation ([AI-03](#ai-03--shared-recommendation-text-description-and-spoken-output)).
- Driver and host can answer by voice or quick-reply buttons; no typing required ([UX-04](../Non-voice%20interaction/UX-04.md)).

### Happy-path sequence

Backend enforces category-first ordering regardless of model output.

```mermaid
sequenceDiagram
    participant MA as Member app
    participant Fn as Cloud Functions
    participant AI as ILMU API
    participant DB as RTDB
    MA->>Fn: sendAssistantMessage(start)
    Fn->>DB: aiSessions/s stage category
    Fn->>AI: chat(stage category instructions)
    AI-->>Fn: question "What kind of place?"
    Fn->>DB: assistant message
    MA->>Fn: sendAssistantMessage("Food")
    Fn->>AI: chat(conversation, stage category)
    AI-->>Fn: structured {category food, question about budget}
    Fn->>DB: stage preferences, category food, assistant question
    MA->>Fn: sendAssistantMessage("Cheap, near Ipoh")
    Fn->>AI: chat(stage preferences)
    alt model suggests place with category captured
        AI-->>Fn: structured {placeQuery}
        Fn->>Fn: continue to grounding (AI-09)
    else model suggests place before category
        Fn->>Fn: discard suggestion, re-ask category
    end
```

### Requirement-focused system architecture

Stage machine in the backend wraps every model call.

```mermaid
flowchart LR
    subgraph Device["Member devices"]
        Chat["Assistant chat: text, quick replies, mic"]
    end
    subgraph GCP["Trusted backend"]
        Asst["Cloud Functions: assistant"]
        Stage["Stage controller: category, preferences, recommended"]
        Sess[("RTDB: aiSessions/s stage, messages")]
    end
    subgraph Providers["External"]
        ILMU["ILMU API"]
    end
    Chat -->|"member reply"| Asst
    Asst -->|"current stage"| Stage
    Stage -->|"stage instructions, conversation"| ILMU
    ILMU -->|"structured reply"| Stage
    Stage -->|"accept or discard suggestion"| Asst
    Asst -->|"stage, messages"| Sess
    Sess -->|"shared view"| Chat
```

### State and data

- AI_SESSION `stage`, captured `category` and preferences (Proposed fields), AI_MESSAGE ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Model ignores structure | Backend treats reply as plain question; stage unchanged; retry once (Proposed) |
| Conflicting member answers | Passed to the model as conversation; no voting at this stage |
| ILMU failure | `PROVIDER_UNAVAILABLE`; manual search offered |

### Interfaces and contracts

- `sendAssistantMessage` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-17** (direct): AI asks category before detailed preferences.
- Unit: stage controller rejects place suggestions before category, with recorded model outputs as fixtures (labelled).
- S2: category-first conversation in English and Malay.

### Open questions and feasibility gates

- S2 structured output; [DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## AI-03 — Shared recommendation text, description, and spoken output


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-03 |
| Category | AI destination assistant |
| PRD source | §6.6; journey §7.4 step 3 |
| Requirement text | "Display a recommended place's name and description and provide spoken output. Share the recommendation and the AI conversation with participating members." |
| Status | **Confirmed.** Spoken output depends on **Feasibility gate S2**; delivery per [AI-08](#ai-08--shared-ai-speech-without-walkie-talkie). |

### Purpose and scope

- **User need:** everyone sees and hears the same suggestion.
- **Actors:** Cloud Functions, ILMU TTS, Cloud Storage, all active members.
- **Trigger:** a grounded recommendation ([AI-09](#ai-09--ground-every-recommendation-in-a-real-place)) or any assistant message.
- **Preconditions:** active session; place resolved.
- **Postconditions:** recommendation card (name from Places, AI description labelled as such) and conversation visible to all active members; speech available once per message.
- **Out of scope:** invented hours, prices, or availability.

### Rules and authorization

- "Participating members" = active members of the room (Proposed); `aiSessions` is readable by active members only.
- Name and any verified fields come from Places; the description is model text and labelled "AI description" (Proposed) so it is not presented as verified data.
- Speech is generated once per assistant message by the backend ([AI-08](#ai-08--shared-ai-speech-without-walkie-talkie)); text is always shown, so speech is never the only channel ([UX-02](../Non-voice%20interaction/UX-02.md)).

### Happy-path sequence

Recommendation is stored, voiced once, and shown on every member device.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant AI as ILMU API
    participant ST as Cloud Storage
    participant DB as RTDB
    participant A as Member app A
    participant B as Member app B
    Fn->>DB: aiSessions/s recommendation (placeId, name, AI description)
    Fn->>AI: text-to-speech(assistant message text)
    alt speech generated
        AI-->>Fn: audio
        Fn->>ST: save rooms/r/ai/s/m audio
        Fn->>DB: message speechPath
    else TTS unavailable
        Fn->>DB: message without speechPath
    end
    DB-->>A: card and conversation
    DB-->>B: card and conversation
    A->>Fn: getAssistantSpeech(s, m)
    Fn-->>A: signed URL
    A->>ST: download and play
```

### Requirement-focused system architecture

Text through RTDB, audio through Storage, both produced once by the backend.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Asst["Cloud Functions: assistant"]
        Sess[("RTDB: aiSessions: messages, recommendation")]
        ST[("Cloud Storage: speech objects")]
    end
    subgraph Providers["External"]
        ILMU["ILMU TTS"]
    end
    subgraph Device["Each member device"]
        Card["Recommendation card and chat"]
        Player["Audio player"]
    end
    Asst -->|"text, recommendation"| Sess
    Asst -->|"text for speech"| ILMU
    ILMU -->|"audio"| Asst
    Asst -->|"save once"| ST
    Sess -->|"shared text"| Card
    ST -->|"signed URL download"| Player
```

### State and data

- AI_MESSAGE, PLACE_RECOMMENDATION, SPEECH_OBJECT ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)); all deleted at room end.

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| TTS fails | Text shown; speech retry not automatic (Proposed); no fake audio |
| Member joins mid-session | Reads full session history |
| Retry of message | Speech generated once per message ID |

### Interfaces and contracts

- `sendAssistantMessage`, `getAssistantSpeech` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-17** (direct): shares readable and spoken information with real provider integration.
- Emulator: conversation visible to all active members, denied to Left members.
- Device: two phones show the same card; audio plays on both.

### Open questions and feasibility gates

- S2 TTS; audio format and signed URL lifetime [U-15](../../09-decisions-and-open-questions.md#newly-identified-unknowns).

---

## AI-04 — Voice, buttons, and text; recommendation answers map to Accept and Reject


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-04 |
| Category | AI destination assistant |
| PRD source | §6.6; §6.10 |
| Requirement text | "Support voice, buttons, and text. Map Yes, let's go to acceptance and Suggest another place to rejection of that recommendation." |
| Status | **Confirmed.** Voice input depends on **Feasibility gate S2** and [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns). |

### Purpose and scope

- **User need:** answer the assistant and vote in whatever way is safe and comfortable.
- **Actors:** members, Cloud Functions (assistant, voting), ILMU STT.
- **Trigger:** member answers a question or responds to a recommendation round.
- **Preconditions:** active session; for answers to a recommendation, an open round on it ([AI-05](#ai-05--each-recommendation-enters-the-ordinary-vote-exactly-once)).
- **Postconditions:** "Yes, let's go" = `castVote(accept)`; "Suggest another place" = `castVote(reject)`; free text or speech = conversation message.
- **Out of scope:** a separate AI approval step (AI-05).

### Rules and authorization

- Recommendation buttons are the round's vote buttons with AI-specific labels; they call `castVote` and obey frozen eligibility, deadlines, and finality (VOTE-02/03/05).
- Voice for votes: speech -> transcript -> deterministic grammar ("yes let's go", "suggest another place", Malay equivalents TBD) -> the same command ([U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Voice for conversation: recorded audio uploaded via `sendAssistantMessage(audio)` and transcribed by ILMU STT (Stack §9.1); Android on-device recognition is a fallback only if ILMU STT is unavailable.
- Microphone use only after an explicit tap; never automatic (rule 12).

### Happy-path sequence

Member answers by button, voice, or text.

```mermaid
sequenceDiagram
    actor M as Member
    participant MA as Member app
    participant Fn as Cloud Functions
    participant AI as ILMU API
    participant DB as RTDB
    alt button
        M->>MA: tap Yes, let's go
        MA->>Fn: castVote(roundId, accept)
    else voice vote
        M->>MA: tap mic, say "suggest another place"
        MA->>Fn: transcribe via STT path (U-02)
        Fn->>AI: speech-to-text(audio)
        AI-->>Fn: transcript
        Fn->>Fn: grammar maps to reject
        Fn->>DB: castVote core: votes/uid reject
    else typed or spoken preference
        M->>MA: type "somewhere with parking"
        MA->>Fn: sendAssistantMessage(text)
        Fn->>DB: message appended
    end
    Fn-->>MA: vote recorded or message stored
```

### Requirement-focused system architecture

Three input modes map to two existing commands.

```mermaid
flowchart LR
    subgraph Device["Member device"]
        Btn["Buttons: Yes, let's go / Suggest another place"]
        Mic["Mic tap and recorder"]
        Txt["Text field"]
    end
    subgraph GCP["Trusted backend"]
        Vote["Cloud Functions: castVote"]
        Asst["Cloud Functions: assistant (STT, grammar)"]
        Round[("RTDB: rounds/id/votes")]
        Sess[("RTDB: aiSessions messages")]
    end
    subgraph Providers["External"]
        STT["ILMU STT"]
    end
    Btn -->|"accept or reject"| Vote
    Mic -->|"audio"| Asst
    Asst -->|"audio"| STT
    STT -->|"transcript"| Asst
    Asst -->|"vote intent"| Vote
    Txt -->|"message"| Asst
    Vote -->|"vote"| Round
    Asst -->|"message"| Sess
```

### State and data

- VOTE (via castVote), AI_MESSAGE ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions), [03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)). Raw audio is not stored after transcription (Proposed).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Mic permission denied | Buttons and text remain ([UX-02](../Non-voice%20interaction/UX-02.md)) |
| Transcript ambiguous | No vote cast; ask the user to use buttons |
| STT unavailable | On-device recognizer fallback, or buttons only |
| Vote after deadline | `ROUND_CLOSED` |

### Interfaces and contracts

- `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)); `sendAssistantMessage(audio)` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-18** (direct): accepting needs one round and updates the destination; rejecting gathers more preferences.
- Unit: grammar mapping table (English; Malay **TBD**).
- Device: complete an AI decision with buttons only, voice only, text only.

### Open questions and feasibility gates

- [U-02](../../09-decisions-and-open-questions.md#newly-identified-unknowns); S2 STT formats ([DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)).

---

## AI-05 — Each recommendation enters the ordinary vote exactly once


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-05 |
| Category | AI destination assistant |
| PRD source | §6.6; journey §7.4 step 4 |
| Requirement text | "Submit each recommendation through the ordinary route-voting process exactly once. Reuse eligibility, deadlines, results, and host fallback. Do not introduce a second approval vote." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** AI suggestions are decided the same fair way as member proposals, with no double confirmation.
- **Actors:** Cloud Functions (assistant and voting core).
- **Trigger:** a recommendation is grounded ([AI-09](#ai-09--ground-every-recommendation-in-a-real-place)).
- **Preconditions:** recommendation has a place ID; no active round, or the slot frees later.
- **Postconditions:** one proposal (`source = ai`) and one round per recommendation; the result follows [VOTE-07](../Proposals%20and%20voting/VOTE-07.md)..[VOTE-13](../Proposals%20and%20voting/VOTE-13.md).
- **Out of scope:** a separate "confirm AI suggestion" step.

### Rules and authorization

- The assistant calls the same voting core as `startVote`, with `source = ai`, `aiSessionId`, and `recommendationId`; no automatic vote ([AI-07](#ai-07--ai-proposals-record-no-automatic-vote)).
- Exactly-once: a transaction on the recommendation sets `proposalId` only if empty; repeats return the existing round.
- If the room is busy (`ROUND_BUSY`), the recommendation stays stored with no proposal; any active member can later submit it with `startVote(recommendationRef)` (**Proposed**; `startVote` accepts an optional `recommendationRef` and then derives the change from the stored recommendation).
- Mode and duration: defaults unless a member chooses otherwise ([U-27](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

### Happy-path sequence

Recommendation becomes one round; a duplicate submission returns the same round.

```mermaid
sequenceDiagram
    participant Asst as Assistant handlers
    participant Vote as Voting core
    participant DB as RTDB
    participant TQ as Cloud Tasks
    participant MA as Member app
    Asst->>DB: Txn recommendation.proposalId empty
    Asst->>Vote: startVote(source ai, recommendationRef, default mode, 30 s)
    Vote->>DB: proposal (source ai), round, eligibleVoters, no votes
    Vote->>DB: Txn claim activeRoundId
    alt slot free
        Vote->>TQ: enqueue finalizeVote
        Vote->>DB: recommendation.proposalId, roundId
        DB-->>MA: round shown with Yes, let's go / Suggest another place
    else busy
        Vote-->>Asst: ROUND_BUSY
        Asst->>DB: recommendation pending proposal
        MA->>Vote: startVote(recommendationRef) after slot frees
    end
    MA->>Vote: startVote(recommendationRef) again
    Vote-->>MA: existing roundId (no second round)
```

### Requirement-focused system architecture

AI and member proposals share one voting core.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Asst["Cloud Functions: assistant"]
        Core["Voting core: startVote"]
        Rec[("RTDB: aiSessions/s/recommendations/id.proposalId")]
        Rounds[("RTDB: proposals, rounds")]
        Fin["Finalizer, host fallback, apply"]
    end
    subgraph Device["Member devices"]
        Card["Recommendation round card"]
    end
    Asst -->|"exactly-once guard"| Rec
    Asst -->|"source ai proposal"| Core
    Card -->|"startVote(recommendationRef) if pending"| Core
    Core -->|"one round"| Rounds
    Rounds -->|"same deadlines, tally, fallback"| Fin
    Rounds -->|"round state"| Card
```

### State and data

- PLACE_RECOMMENDATION `proposalId`, `roundId`; PROPOSAL `source = ai`; ROUND as usual ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions), [03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Duplicate submission | Existing round returned |
| Busy room | Recommendation pending; submit later |
| Crash between guard and round creation | Guard set but no round: Proposed repair clears `proposalId` if the referenced round does not exist |

### Interfaces and contracts

- `startVote` with `source = ai` or `recommendationRef` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)); `sendAssistantMessage` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-18** (direct): accepting an AI recommendation needs one round.
- Emulator: concurrent submissions -> one round; no extra confirmation step exists in the flow.

### Open questions and feasibility gates

- [U-27](../../09-decisions-and-open-questions.md#newly-identified-unknowns) AI round mode and duration.

---

## AI-06 — After rejection, gather more and recommend again; after approval, update the route


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-06 |
| Category | AI destination assistant |
| PRD source | §6.6; journey §7.4 step 5 |
| Requirement text | "After rejection, gather further preferences or alternatives from members, recommend another place, and start a new round. After approval, update the convoy destination and route." |
| Status | **Confirmed.** |

### Purpose and scope

- **User need:** the assistant keeps helping until the group agrees.
- **Actors:** finalizer, assistant handlers, members, ILMU.
- **Trigger:** an AI-sourced round reaches a terminal outcome.
- **Preconditions:** session active; round `source = ai`.
- **Postconditions:** rejected -> session returns to `preferences`, rejected place excluded, next recommendation opens a new round; approved -> normal route application ([VOTE-09](../Proposals%20and%20voting/VOTE-09.md)) and session closes after Applied (Proposed).
- **Out of scope:** reopening the same recommendation.

### Rules and authorization

- The finalizer notifies the assistant module of AI-round outcomes (internal call; Proposed).
- Kept (host kept the route after a tie) is treated like a rejection for the conversation (**Proposed**, [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Rejected place IDs are passed to the model and filtered in grounding so the same place is not recommended again in the session (Proposed).
- Each new recommendation is a new round via [AI-05](#ai-05--each-recommendation-enters-the-ordinary-vote-exactly-once); never a re-vote on the old one.
- Approval applies through the ordinary path; Apply Failed is handled per [VOTE-13](../Proposals%20and%20voting/VOTE-13.md).

### Happy-path sequence

A rejected recommendation leads to new preferences and a second round, which is approved.

```mermaid
sequenceDiagram
    participant Fin as Finalizer
    participant Asst as Assistant handlers
    participant AI as ILMU API
    participant DB as RTDB
    participant MA as Member app
    Fin->>DB: round R1 (source ai) rejected
    Fin->>Asst: outcome rejected for session s
    Asst->>DB: stage preferences, excludedPlaceIds add R1 place
    Asst->>AI: chat("what should be different?")
    AI-->>Asst: follow-up question
    Asst->>DB: assistant message
    MA->>Asst: sendAssistantMessage("somewhere quieter")
    Asst->>AI: chat(preferences, excluded places)
    AI-->>Asst: new placeQuery
    Asst->>Asst: ground via Places (AI-09), start round R2 (AI-05)
    Fin->>DB: round R2 approved
    Fin->>Fin: route application, applied
    Fin->>Asst: outcome applied
    Asst->>DB: session closed
```

### Requirement-focused system architecture

Round outcomes loop back into the conversation.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Fin["Finalizer and apply core"]
        Asst["Assistant handlers"]
        Sess[("RTDB: aiSessions/s: stage, excluded places")]
        Rounds[("RTDB: rounds")]
        Route[("RTDB: route")]
    end
    subgraph Providers["External"]
        ILMU["ILMU API"]
        Places["Places API"]
    end
    Rounds -->|"AI round outcome"| Fin
    Fin -->|"rejected, kept, or applied"| Asst
    Asst -->|"stage, exclusions"| Sess
    Asst -->|"new conversation turn"| ILMU
    Asst -->|"ground new suggestion"| Places
    Asst -->|"new round"| Rounds
    Fin -->|"approved: new version"| Route
```

### State and data

- AI_SESSION `stage`, excluded place IDs (Proposed field), `status`; ROUND outcomes; SHARED_ROUTE on approval ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| No further suggestion found | Assistant states this and offers manual search ([AI-09](#ai-09--ground-every-recommendation-in-a-real-place)) |
| Apply Failed after approval | Session stays open until Applied or obsolete (Proposed) |
| Members abandon the session | `closeAssistantSession` or room end ([U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |

### Interfaces and contracts

- Internal outcome hook (Proposed); `sendAssistantMessage`, `closeAssistantSession`, `startVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting), [04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-18** (direct): rejecting gathers more preferences and produces a new recommendation and round; accepting updates the destination.
- Emulator: rejected place not re-recommended (stubbed model, labelled); session closes after Applied.

### Open questions and feasibility gates

- [U-11](../../09-decisions-and-open-questions.md#newly-identified-unknowns) session lifecycle and Kept handling.

---

## AI-07 — AI proposals record no automatic vote


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-07 |
| Category | AI destination assistant |
| PRD source | §6.6; §16 (Adopted default) |
| Requirement text | "An AI-sourced proposal records no automatic vote for anyone, including the member who started the AI session. Every eligible member votes normally." |
| Status | **Adopted default.** |

### Purpose and scope

- **User need:** the AI does not tilt the vote; the session starter is not assumed to agree.
- **Actors:** voting core.
- **Trigger:** `startVote` with `source = ai` (from the assistant or `recommendationRef`).
- **Preconditions:** as [AI-05](#ai-05--each-recommendation-enters-the-ordinary-vote-exactly-once).
- **Postconditions:** round opens with zero votes.
- **Out of scope:** member proposals (proposer's Accept recorded, [VOTE-01](../Proposals%20and%20voting/VOTE-01.md)).

### Rules and authorization

- The voting core writes the proposer vote only when `source == member`. For `source == ai`, no `votes/*` is written at open, regardless of who started the session or submitted the pending recommendation.
- The tally may therefore be 0-0 at closure, which is a tie -> Awaiting Host ([VOTE-07](../Proposals%20and%20voting/VOTE-07.md), [VOTE-08](../Proposals%20and%20voting/VOTE-08.md)).

### Happy-path sequence

AI round opens empty; the session starter votes like everyone else.

```mermaid
sequenceDiagram
    participant Core as Voting core
    participant DB as RTDB
    participant S as Session starter app
    participant O as Other member app
    Core->>DB: proposal source ai, round open, eligibleVoters
    Note over Core,DB: no votes written for source ai
    DB-->>S: round with 0 votes
    S->>Core: castVote(accept)
    Core->>DB: votes/S accept
    O->>Core: castVote(reject)
    Core->>DB: votes/O reject
    alt nobody votes
        Core->>DB: at deadline tally 0-0, awaitingHost
    end
```

### Requirement-focused system architecture

One branch in the shared voting core distinguishes the sources.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Asst["Assistant handlers"]
        Core["Voting core: startVote"]
        Branch{"source"}
        Votes[("RTDB: rounds/id/votes")]
    end
    subgraph Device["Member devices"]
        Apps["Member apps"]
    end
    Asst -->|"source ai"| Core
    Apps -->|"source member"| Core
    Core -->|"check source"| Branch
    Branch -->|"member: proposer accept"| Votes
    Branch -->|"ai: no vote"| Votes
    Apps -->|"castVote normally"| Votes
```

### State and data

- PROPOSAL `source`; VOTE absent at open for AI rounds ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Retry of AI proposal | Exactly-once guard; still no votes |
| Member submits pending recommendation | Still `source = ai`; no automatic vote |

### Interfaces and contracts

- `startVote` source rules ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

### Acceptance and test traceability

- **AT-37** (direct): an AI proposal records no automatic vote.
- Unit: round creation with `source = ai` writes zero votes; with `member` writes one.

### Open questions and feasibility gates

None identified from the source documents.

---

## AI-08 — Shared AI speech without Walkie-Talkie


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-08 |
| Category | AI destination assistant |
| PRD source | §6.6; §6.8 VOICE-05; §16 D-07 |
| Requirement text | "Shared AI speech does not depend on Walkie-Talkie. The recommendation text is distributed through room state. The backend generates speech audio once per AI message, and each device plays it unless that member has muted AI audio." |
| Status | **Adopted default.** **Feasibility gate S2** (TTS format and playback). Fallback changes this requirement and needs product acceptance. |

### Purpose and scope

- **User need:** everyone hears the assistant, even without a group call.
- **Actors:** Cloud Functions, ILMU TTS, Cloud Storage, member devices.
- **Trigger:** each assistant message.
- **Preconditions:** member Active; AI audio not muted on that device.
- **Postconditions:** one audio object per message; each unmuted device plays it via a short-lived signed URL.
- **Out of scope:** relaying AI audio through LiveKit; synchronized playback.

### Rules and authorization

- Generation once per message ID (idempotent); path `rooms/{roomId}/ai/{sessionId}/{messageId}.{ext}`; format **TBD** (S2).
- Storage Rules deny all client access; `getAssistantSpeech` checks active membership and returns a signed URL with a short lifetime (**TBD**, [U-15](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- AI audio mute is a device-local preference; text is always displayed.
- The room-end deletion removes the folder ([ROOM-08](../Convoy%20room%20entry%20and%20membership/ROOM-08.md)).

### Happy-path sequence

Speech generated once; one device plays it, a muted device shows text only.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant AI as ILMU API
    participant ST as Cloud Storage
    participant DB as RTDB
    participant A as Member app A
    participant B as Member app B (AI audio muted)
    Fn->>AI: text-to-speech(message text)
    AI-->>Fn: audio bytes
    Fn->>ST: put rooms/r/ai/s/m (once per messageId)
    Fn->>DB: message speechPath
    DB-->>A: new message with speechPath
    DB-->>B: new message with speechPath
    A->>Fn: getAssistantSpeech(roomId, s, m)
    Fn->>Fn: requireActiveMember
    Fn-->>A: signed URL (short lifetime)
    A->>ST: GET signed URL
    ST-->>A: audio, play
    B->>B: muted: show text only
```

### Requirement-focused system architecture

Audio path independent of the optional voice provider.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Asst["Cloud Functions: assistant"]
        Speech["Cloud Functions: getAssistantSpeech"]
        ST[("Cloud Storage: deny-all rules")]
        Sess[("RTDB: aiSessions messages.speechPath")]
    end
    subgraph Providers["External"]
        TTS["ILMU TTS"]
        LK["LiveKit (not used)"]
    end
    subgraph Device["Member device"]
        Player["Player, local AI mute"]
    end
    Asst -->|"text"| TTS
    TTS -->|"audio"| Asst
    Asst -->|"store once"| ST
    Asst -->|"speechPath"| Sess
    Sess -->|"message"| Player
    Player -->|"request URL"| Speech
    Speech -->|"signed URL"| Player
    ST -->|"download"| Player
    LK -.->|"no AI audio relay"| Player
```

### State and data

- SPEECH_OBJECT (derived media), AI_MESSAGE `speechPath`; AI mute is device-local ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant), [03 §3.6](../../03-data-model-and-erd.md#36-device-local-state-never-shared)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| TTS failure | Text only for that message; no fake audio |
| Signed URL expired | Request a new one |
| Left member requests URL | `NOT_ACTIVE_MEMBER` |
| S2 fails | Fallback: device-side TTS of the shared text, which changes AI-08 and needs product acceptance (Stack §13) |

### Interfaces and contracts

- `getAssistantSpeech` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)); Storage deny-all ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

### Acceptance and test traceability

- **AT-37** (direct): with Walkie-Talkie absent, members hear the recommendation through device playback of backend speech.
- Rules: Storage direct read denied.
- Emulator (Storage emulator): one object per message on retries.
- Device: playback on two phones; mute respected.

### Open questions and feasibility gates

- S2; [U-15](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [DR-07](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).

---

## AI-09 — Ground every recommendation in a real place


### Requirement identity and source

| Field | Value |
| --- | --- |
| ID | AI-09 |
| Category | AI destination assistant |
| PRD source | §6.6; §10 AI grounding boundary |
| Requirement text | "Resolve every recommendation to a real place through the places provider before it becomes a proposal. Do not invent addresses, opening hours, prices, or availability. If information cannot be verified, state that uncertainty and offer another suggestion or manual search." |
| Status | **Confirmed** (promoted to a requirement in PRD 1.1). Places behaviour checked in S2. |

### Purpose and scope

- **User need:** the group only votes on places that exist and can be routed to.
- **Actors:** assistant handlers, Places API (New) Text Search.
- **Trigger:** the model returns a place suggestion (`placeQuery`) at the recommendation stage.
- **Preconditions:** category captured ([AI-02](#ai-02--ask-the-category-first-then-gather-preferences)).
- **Postconditions:** resolved -> recommendation with `placeId` and Places-sourced fields -> proposal ([AI-05](#ai-05--each-recommendation-enters-the-ordinary-vote-exactly-once)); unresolved -> uncertainty message, no proposal.
- **Out of scope:** model-invented facts shown as verified.

### Rules and authorization

- Backend calls Places Text Search with the model's query and a location bias near the convoy (host fix or route) (Proposed).
- Only Places-returned fields are presented as place facts; model text is labelled "AI description" ([AI-03](#ai-03--shared-recommendation-text-description-and-spoken-output)). Which Places fields are displayed is **TBD**; opening hours or prices appear only if returned by Places.
- Ambiguity rule (Proposed): if no result, or no result plausibly matching the suggestion, treat as unresolved.
- Excluded places from earlier rejections are filtered ([AI-06](#ai-06--after-rejection-gather-more-and-recommend-again-after-approval-update-the-route)).

### Happy-path sequence

Grounding succeeds or produces an honest uncertainty message.

```mermaid
sequenceDiagram
    participant AI as ILMU API
    participant Asst as Assistant handlers
    participant PL as Places API
    participant DB as RTDB
    participant MA as Member app
    AI-->>Asst: structured placeQuery "Restoran X near Ipoh"
    Asst->>PL: Text Search(query, location bias)
    alt matching place found
        PL-->>Asst: placeId, display name, address
        Asst->>DB: recommendation (placeId, Places fields, AI description labelled)
        Asst->>Asst: create proposal (AI-05)
    else no match or ambiguous
        PL-->>Asst: empty or unrelated results
        Asst->>DB: assistant message: could not verify this place
        DB-->>MA: offer another suggestion or manual search
    else Places unavailable
        PL-->>Asst: error
        Asst-->>MA: PROVIDER_UNAVAILABLE, manual search
    end
```

### Requirement-focused system architecture

Grounding gate between model output and the voting core.

```mermaid
flowchart LR
    subgraph Providers["External"]
        ILMU["ILMU API"]
        Places["Places API Text Search"]
    end
    subgraph GCP["Trusted backend"]
        Asst["Assistant handlers"]
        Gate{"placeId resolved?"}
        Rec[("RTDB: recommendations")]
        Core["Voting core"]
        Sec["Secret Manager: Maps server key"]
    end
    ILMU -->|"placeQuery"| Asst
    Sec -->|"server key"| Asst
    Asst -->|"Text Search"| Places
    Places -->|"candidates"| Gate
    Gate -->|"yes: verified fields"| Rec
    Rec -->|"proposal"| Core
    Gate -->|"no: uncertainty message"| Asst
```

### State and data

- PLACE_RECOMMENDATION `placeId` mandatory before proposal ([03 §3.4](../../03-data-model-and-erd.md#34-ai-assistant)).

### Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Unresolved | Message stating uncertainty; next suggestion or manual search |
| Places outage | Recommendation not proposed; manual search |
| Place closed permanently (if Places reports it) | Treat as unresolved (Proposed) |

### Interfaces and contracts

- Places API (New) Text Search (backend, I-03); `sendAssistantMessage` ([04 §7](../../04-interfaces-and-command-contracts.md#7-ai-assistant)).

### Acceptance and test traceability

- **AT-37** (direct): the recommendation carries a real place ID.
- **AT-17** (supporting): recommends a real routable place.
- Unit: grounding gate with recorded Places responses (labelled fixtures).
- S2: suggestion resolves to a routable place ID in Malaysia.

### Open questions and feasibility gates

- Places fields displayed **TBD**; S2.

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
| DR-07 | ILMU model, speech access, languages, audio formats | PRD §16 D-07; Stack §14 | Decision required (after S2) | AI-01/03/08 incomplete; STT input conversion unknown | Choose model meeting category-first and structured-output needs in English and Malay; record formats | S2 results | Owner + Eng | M4 (spike M0) |

### Newly identified unknowns

| ID | Issue | Source reference | Status | Consequence if undecided | Recommended option | Evidence needed | Owner | Blocks |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| U-02 | Voice command recognition for voting, duration selection, and host End Voting | VOTE-05 ("through voice"), AT-11, UX-01 | Decision required | Voice paths for voting cannot be built; buttons still work | Deterministic command grammar (accept, reject, duration N seconds, end voting) over STT: ILMU STT via backend (S2) or Android on-device recognizer; buttons always present | S2 results; latency on device | Owner + Eng | M2 |
| U-11 | AI session lifecycle and concurrency (when a session ends; one active per room?) | AI-02..06, VOICE-04 | Proposed | Voice exceptions cannot be restored; overlapping sessions | One active AI session per room; `closeAssistantSession` command; session also closes when room ends | Owner confirmation | Owner | M4 |
| U-15 | Signed URL lifetime and audio format for AI speech | AI-08 | TBD | Playback contract incomplete | Short lifetime (value **TBD**); format from S2 | S2 | Eng | M4 |
| U-27 | Mode and duration for AI-sourced rounds | AI-05, VOTE-05 | Proposed | Unclear who chooses Timed/Free Control for AI proposals | Default Timed 30 s unless the member submitting a pending recommendation chooses otherwise | Owner confirmation | Owner | M4 |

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
