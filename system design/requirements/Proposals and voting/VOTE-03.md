# VOTE-03 — Eligibility and votes survive departure; no duplicates; votes are final

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-03 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 5 in §5.1; §13 |
| Requirement text | "Preserve eligibility and submitted votes after departure or connection loss. An eligible returning member may vote before closure; reconnection must not create a duplicate vote. **Adopted default:** a submitted vote cannot be changed; the first accepted vote is final." |
| Status | **Confirmed** with an **Adopted default** clause (no vote editing). |

## Purpose and scope

- **User need:** flaky connections and departures do not distort the result.
- **Actors:** voter, Cloud Functions.
- **Trigger:** `castVote`, possibly retried; disconnect, leave, reconnect events.
- **Preconditions:** voter on the frozen list.
- **Postconditions:** at most one counted vote per voter; existing votes untouched by presence or participation changes.
- **Out of scope:** changing a vote; voting after the deadline.

## Rules and authorization

- `castVote` transaction on `rooms/{r}/rounds/{roundId}`: status open, server time before `expiresAt`, uid in `eligibleVoters`, `votes/{uid}` absent -> write. Same choice already present -> success no-op. Different choice present -> `VOTE_FINAL`.
- No code path deletes or edits a vote; `leaveRoom`, presence, and `onDisconnect` never touch rounds.
- Authorization uses the frozen list plus verified membership; Active participation is not required by the backend, but a Left member must rejoin to read the round ([U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- The app shows *Sending vote...* until the backend confirms; it never shows an unconfirmed vote as counted.

## Happy-path sequence

A voter's retry after reconnect is a no-op; a changed choice is refused; a returning eligible member votes in time.

```mermaid
sequenceDiagram
    participant V as Voter app
    participant R as Returning member app
    participant Fn as Cloud Functions
    participant DB as RTDB
    V->>Fn: castVote(roundId, accept)
    Fn->>DB: Txn: open, before expiresAt, eligible, absent, write votes/V accept
    Note over V: connection lost before response
    V->>Fn: castVote(roundId, accept) retry after reconnect
    Fn->>DB: Txn: votes/V exists with same choice
    Fn-->>V: ok (no-op)
    alt voter tries to change choice
        V->>Fn: castVote(roundId, reject)
        Fn-->>V: already-exists VOTE_FINAL
    end
    R->>Fn: rejoinRoom then castVote(roundId, reject)
    alt before expiresAt and on frozen list
        Fn->>DB: Txn write votes/R reject
        Fn-->>R: ok
    else after expiresAt
        Fn->>DB: lazy finalize
        Fn-->>R: failed-precondition ROUND_CLOSED with outcome
    end
```

## Requirement-focused system architecture

Votes live under the round and are isolated from membership churn.

```mermaid
flowchart LR
    subgraph Device["Voter devices"]
        VA["Vote card: pending state"]
    end
    subgraph GCP["Trusted backend"]
        Cast["Cloud Functions: castVote"]
        Round[("RTDB: rounds/id: meta, eligibleVoters, votes")]
        Part[("RTDB: participants, presence")]
        Leave["Cloud Functions: leaveRoom"]
    end
    VA -->|"castVote, retries"| Cast
    Cast -->|"single txn on round node"| Round
    Round -->|"vote confirmed"| VA
    Leave -->|"participation only"| Part
    Part -.->|"never modifies votes or eligibility"| Round
```

## State and data

- VOTE: `{choice, acceptedAt}` immutable ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). ELIGIBLE_VOTER unchanged.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Timeout, unknown outcome | Retry same choice; idempotent |
| Changed device clock | Irrelevant; server time decides |
| Vote after deadline | `ROUND_CLOSED`; not queued for later (PRD §13) |
| Left voter | Eligible; rejoin to vote ([U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns)) |
| Concurrent vote and finalize | Same-node transactions serialize; vote counted only if committed before closure |

## Interfaces and contracts

- `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)): `VOTE_FINAL`, `ROUND_CLOSED`, `NOT_ELIGIBLE`.

## Acceptance and test traceability

- **AT-08** (direct): disconnect after voting, reconnect, resubmit -> one vote; electorate unchanged.
- **AT-09** (direct): eligible member returns while open and can vote.
- **AT-34** (direct): a second vote from the same member is rejected.
- *AT-27* (supporting): direct client write to `votes` rejected.
- Emulator: concurrent duplicate `castVote` calls produce one record.

## Open questions and feasibility gates

- [U-06](../../09-decisions-and-open-questions.md#newly-identified-unknowns); [ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
