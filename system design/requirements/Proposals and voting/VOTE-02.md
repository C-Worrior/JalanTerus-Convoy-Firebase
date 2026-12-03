# VOTE-02 — Frozen voter list; one vote per eligible person

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | VOTE-02 |
| Category | Proposals and voting |
| PRD source | §6.4; rule 5 in §5.1; §2 |
| Requirement text | "Freeze eligible member IDs when the round opens. Drivers and passengers receive equal voting rights, one counted vote per eligible person." |
| Status | **Confirmed.** |

## Purpose and scope

- **User need:** a fair, stable electorate per round.
- **Actors:** Cloud Functions (freezes and enforces), members.
- **Trigger:** `startVote` opens a round; later `castVote` calls.
- **Preconditions:** room Active.
- **Postconditions:** `eligibleVoters` = verified members with Active participation at open; immutable for the round; each listed uid counts at most once.
- **Out of scope:** per-vehicle voting; weighting by role.

## Rules and authorization

- Snapshot computed by the backend at open: `verifiedMembers ∩ participants(status active)`. Presence (connected or not) is irrelevant.
- Written once with the round record; never modified afterwards (no client or backend path updates it).
- One counted vote per uid: votes keyed by uid, written in a transaction on the round node ([ADR-10](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)).
- No role weighting: host, drivers, riders, passengers each count 1.

## Happy-path sequence

Electorate is frozen at open; a later joiner is excluded and a leaver keeps eligibility.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant P as Passenger app
    participant D as Driver app
    participant N as Newcomer app
    Fn->>DB: read verifiedMembers and participants
    Fn->>DB: write rounds/id/eligibleVoters = active verified uids
    P->>Fn: castVote(accept)
    Fn->>DB: Txn: P in list, no prior vote, before expiresAt, write votes/P
    D->>Fn: castVote(reject)
    Fn->>DB: Txn: write votes/D (equal weight)
    N->>Fn: castVote(accept) after joining mid-round
    Fn-->>N: permission-denied NOT_ELIGIBLE
    Note over DB: eligibleVoters unchanged by joins, leaves, or disconnects
```

## Requirement-focused system architecture

Snapshot written once; every vote checked against it.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Start["Cloud Functions: startVote"]
        Cast["Cloud Functions: castVote"]
        Mem[("RTDB: verifiedMembers, participants")]
        Elig[("RTDB: rounds/id/eligibleVoters (write once)")]
        Votes[("RTDB: rounds/id/votes/uid")]
    end
    subgraph Device["Member devices"]
        Apps["Driver, rider, passenger apps"]
    end
    Mem -->|"active verified uids at open"| Start
    Start -->|"frozen snapshot"| Elig
    Apps -->|"castVote(choice)"| Cast
    Elig -->|"membership check"| Cast
    Cast -->|"one vote per uid"| Votes
```

## State and data

- ELIGIBLE_VOTER (immutable), VOTE keyed by uid ([03 §3.3](../../03-data-model-and-erd.md#33-route-and-decisions)). Deleted at room end.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member disconnects after open | Stays eligible ([VOTE-03](VOTE-03.md)) |
| Member joins after open | `NOT_ELIGIBLE` this round ([VOTE-04](VOTE-04.md)) |
| Duplicate vote request | No-op if same choice; `VOTE_FINAL` if different |
| Large room | Snapshot size bounded by sizing (20 members, PRD §11.1) |

## Interfaces and contracts

- `startVote`, `castVote` ([04 §5](../../04-interfaces-and-command-contracts.md#5-voting)).

## Acceptance and test traceability

- **AT-07** (direct): eight eligible members, three Accept, two Reject, three absent -> approve.
- **AT-08** (direct): disconnect after voting, reconnect, resubmit -> one vote; electorate unchanged.
- Unit: snapshot excludes Left participants and unverified users.
- Emulator: join and leave during a round do not change `eligibleVoters`.

## Open questions and feasibility gates

- Vote visibility [U-07](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
