# ROOM-08 — Room lifecycle, expiry, and data deletion

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-08 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §9 retention; §16 D-01, D-10 |
| Requirement text | "A room is Active or Ended. The host can end the room at any time. A room ends automatically after 24 hours without any member presence or location activity. Ending a room deletes its shared data, including locations, routes, rounds, SOS records, AI sessions, music state, and verified memberships." |
| Status | **Adopted default.** |

## Purpose and scope

- **User need:** trips have a clear end, and trip data does not linger.
- **Actors:** host, Cloud Scheduler, Cloud Functions, Cloud Storage.
- **Trigger:** host taps End Room, or the hourly sweep finds 24 hours of inactivity.
- **Preconditions:** room Active.
- **Postconditions:** room data, indexes, restore entries, and AI audio deleted; former members cannot read anything.
- **Out of scope:** Co-Pilot sessions (separate, [U-04](../../09-decisions-and-open-questions.md#newly-identified-unknowns)); analytics retention (DR-08).

## Rules and authorization

- Only the host can call `endRoom` (`requireHost`); members cannot end the room (ROOM-09).
- Inactivity = now − latest of `meta/lastActivityAt`, newest `locations/*/ts`, newest `presence/*/lastChanged` (**Proposed**, [U-03](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Two-phase end ([ADR-08](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)): set `meta/status = ended` so open apps can show it, then delete. Deletion is idempotent.
- Deleted: `rooms/{r}` (all subtrees incl. verified memberships), `roomCodes/{code}`, `roomInvites/{token}`, `discoveryIndex/{r}`, every member's `userRooms/{uid}/{r}`, and Cloud Storage `rooms/{r}/`.

## Happy-path sequence

Room ends by host action or by the hourly sweep; both use one deletion path.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant SC as Cloud Scheduler
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant ST as Cloud Storage
    participant MA as Member app
    alt host ends room
        H->>HA: End Room (confirm)
        HA->>Fn: endRoom(roomId)
        Fn->>Fn: requireHost
    else 24 h inactivity
        SC->>Fn: sweepExpiredRooms (hourly)
        Fn->>DB: enumerate discoveryIndex keys
        Fn->>DB: read lastActivityAt, newest location ts, newest presence change
        Fn->>Fn: inactive at least 24 h
    end
    Fn->>DB: meta/status ended
    DB-->>MA: status ended, show Room ended
    Fn->>DB: multi-path delete room subtree, roomCodes, roomInvites, discoveryIndex, userRooms entries
    Fn->>ST: delete rooms/roomId/ folder
    MA->>DB: later read
    DB-->>MA: no data or permission denied
```

## Requirement-focused system architecture

One end path fed by two triggers; deletion spans RTDB and Storage.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        HA["Host app"]
        MA["Member apps"]
    end
    subgraph GCP["Trusted backend"]
        SC["Cloud Scheduler: hourly"]
        EndCmd["Cloud Functions: endRoom, sweepExpiredRooms"]
        Room[("RTDB: rooms/r")]
        Idx[("RTDB: roomCodes, roomInvites, discoveryIndex, userRooms")]
        ST[("Cloud Storage: rooms/r/ai")]
    end
    HA -->|"endRoom"| EndCmd
    SC -->|"trigger sweep"| EndCmd
    Idx -->|"Active room keys"| EndCmd
    Room -->|"activity timestamps"| EndCmd
    EndCmd -->|"status ended, then delete"| Room
    EndCmd -->|"delete index and restore entries"| Idx
    EndCmd -->|"delete audio folder"| ST
    Room -->|"status ended"| MA
```

## State and data

- Room: **Active -> Ended** (terminal; data then deleted). All room-scoped entities in [03 §7](../../03-data-model-and-erd.md#7-retention-and-deletion) are removed.
- No tombstone is kept ([U-14](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Deletion partially fails | Re-run (sweep or retry) completes it; status already ended |
| Pending Cloud Task for a round in the room | Task finds no round and exits (no-op) |
| Member opens room after end | "Room ended or no longer available" |
| Active SOS at end | Deleted with the room (PRD ROOM-08 lists SOS records) |
| Sweep run fails | Next hourly run retries; worst case end at about 25 h (derived) |

## Interfaces and contracts

- `endRoom` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)); `sweepExpiredRooms` ([04 §11](../../04-interfaces-and-command-contracts.md#11-maintenance)).

## Acceptance and test traceability

- **AT-29** (direct): End Room and 24-hour inactivity both end the room and delete its shared data; former members cannot read it.
- Emulator: sweep with injected timestamps (23 h 59 m keeps, 24 h ends); location-only activity keeps room; Storage folder removed.
- Rules: reads after end fail.

## Open questions and feasibility gates

- [U-03](../../09-decisions-and-open-questions.md#newly-identified-unknowns), [U-14](../../09-decisions-and-open-questions.md#newly-identified-unknowns), backups [U-22](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
