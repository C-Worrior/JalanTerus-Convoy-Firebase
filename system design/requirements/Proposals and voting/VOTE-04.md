# VOTE-04 — Members outside the frozen list wait for the next round

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-04 |
| Category | Proposals and voting |
| PRD source | §6.4; journey §7.6 step 5 |
| Requirement text | "Exclude members outside the frozen list from that round, even if they join or reconnect while it is open. They may participate in the next round." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** late arrivals cannot swing an open vote.
- **Actors:** newcomer or member who was Left when the round opened; Cloud Functions.
- **Trigger:** `castVote` from a uid not in `eligibleVoters`.
- **Preconditions:** round open.
- **Postconditions:** vote rejected; next round's snapshot includes them if Active and verified.
- **Out of scope:** adding voters mid-round.

## Rules and authorization

- `castVote` rejects uids not in `eligibleVoters` with `NOT_ELIGIBLE`, regardless of host role.
- Examples outside the list: a member verified after open; a member whose participation was Left at open and who rejoins mid-round.
- The app shows the round read-only with "You can vote in the next round" (Proposed UX) for non-eligible viewers.

## Happy-path sequence

A newcomer sees the open round but cannot vote until the next one.

```mermaid
sequenceDiagram
    actor N as Newcomer
    participant NA as Newcomer app
    participant Fn as Cloud Functions
    participant DB as RTDB
    Note over DB: round R1 open, eligibleVoters frozen without N
    NA->>Fn: requestJoin then verified
    DB-->>NA: rounds/R1 meta and eligibleVoters
    NA-->>N: read-only card, you can vote next round
    alt modified client still votes
        NA->>Fn: castVote(R1, accept)
        Fn->>DB: Txn: uid not in eligibleVoters
        Fn-->>NA: permission-denied NOT_ELIGIBLE
    end
    Note over Fn: R1 closes
    Fn->>DB: next startVote snapshot includes N (verified, Active)
    NA->>Fn: castVote(R2, accept)
    Fn-->>NA: ok
```

## Requirement-focused system architecture

Eligibility check is the only gate; UI hint mirrors it.

```mermaid
flowchart LR
    subgraph Device["Newcomer device"]
        Card["Vote card: read-only hint"]
    end
    subgraph GCP["Trusted backend"]
        Cast["Cloud Functions: castVote"]
        Elig[("RTDB: rounds/R1/eligibleVoters")]
        Next["Cloud Functions: startVote (next round)"]
        Mem[("RTDB: verifiedMembers, participants")]
    end
    Elig -->|"is my uid listed?"| Card
    Card -->|"castVote attempt"| Cast
    Elig -->|"uid absent"| Cast
    Cast -->|"NOT_ELIGIBLE"| Card
    Mem -->|"newcomer now active verified"| Next
```

## State and data

- ELIGIBLE_VOTER (frozen per round); no state change on rejection.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Repeated attempts | Always `NOT_ELIGIBLE`; no side effects |
| Newcomer misses a decision | Sees outcome when the round closes |

## Interfaces and contracts

- `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-09** (direct): a newcomer outside the frozen list cannot vote until the next round.
- Emulator: Left-at-open member rejoins mid-round -> `NOT_ELIGIBLE`; included in next snapshot.

## Open questions and feasibility gates

None identified from the source documents.
