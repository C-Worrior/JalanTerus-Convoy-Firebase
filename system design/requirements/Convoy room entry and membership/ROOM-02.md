# ROOM-02 — 100-metre first-join proximity rule

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-02 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; rule 1 in §5.1 |
| Requirement text | "Enforce distance of at most 100 metres from the host for every first-time entrant. Show a clear move-closer message when the requirement is not met." |
| Status | **Confirmed.** Thresholds from [ROOM-10](ROOM-10.md) (Adopted default). Spoofing limit: [DR-10](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14). |

## Purpose and scope

- **User need:** only people physically at the meeting point can join a convoy for the first time.
- **Actors:** entrant, host (whose app supplies the host fix), Cloud Functions.
- **Trigger:** `requestJoin` from any channel (discovery, code, link).
- **Preconditions:** entrant not yet verified in this room; host's TripLocationService has written `locations/{hostUid}`.
- **Postconditions:** within 100 m -> continue to entry-setting handling ([ROOM-04](ROOM-04.md)); otherwise no membership change and a move-closer message.
- **Out of scope:** returning verified members ([ROOM-05](ROOM-05.md)); proving location truth.

## Rules and authorization

- Distance between the entrant's and host's **reported** coordinates must be ≤ `MAX_JOIN_DISTANCE_M` (100). Boundary is inclusive: 100 m eligible, 101 m denied (AT-02).
- Both fixes must pass [ROOM-10](ROOM-10.md) freshness, accuracy, and mock checks before distance is evaluated.
- The backend reads the host fix itself from RTDB; it never accepts a host fix from the entrant.
- Authoritative component: Cloud Functions `requestJoin` using `lib/geo`. The client may pre-check for UX only.
- The response does not reveal the exact distance to the host (**Proposed**, limits trilateration of the host's position).

## Happy-path sequence

Entrant requests to join; the backend validates both fixes and the distance.

```mermaid
sequenceDiagram
    actor E as Entrant
    participant EA as Entrant app
    participant Fn as Cloud Functions
    participant DB as RTDB
    E->>EA: Join
    EA->>EA: get fresh fix (lat, lng, accuracy, ageMs, isMock)
    EA->>Fn: requestJoin(roomRef, via, fix)
    Fn->>DB: resolve room, read verifiedMembers/uid
    Fn->>DB: read locations/hostUid
    Fn->>Fn: validate both fixes (ROOM-10), haversine distance
    alt distance at most 100 m
        Note over Fn: continue with entry setting (ROOM-04)
        Fn->>DB: joinRequests/uid pending or verify member
        Fn-->>EA: pending or verified
    else distance over 100 m
        Fn-->>EA: failed-precondition TOO_FAR
        EA-->>E: Move closer to the host and try again
    else host fix missing or invalid
        Fn-->>EA: HOST_LOCATION_UNAVAILABLE
        EA-->>E: Ask the host to keep the app open, then retry
    end
```

## Requirement-focused system architecture

Both fixes converge in one trusted check.

```mermaid
flowchart LR
    subgraph Host["Host device"]
        HLoc["TripLocationService"]
    end
    subgraph Entrant["Entrant device"]
        EA["Join screen + ViewModel"]
        FLP["Fused Location Provider"]
    end
    subgraph GCP["Trusted backend"]
        Fn["Cloud Functions: requestJoin"]
        Geo["lib/geo: freshness, accuracy, distance"]
        HostFix[("RTDB: locations/hostUid")]
        Mem[("RTDB: joinRequests, verifiedMembers")]
    end
    HLoc -->|"own location write"| HostFix
    FLP -->|"entrant fix"| EA
    EA -->|"requestJoin with fix"| Fn
    HostFix -->|"host fix read"| Fn
    Fn -->|"both fixes"| Geo
    Geo -->|"pass or reason"| Fn
    Fn -->|"pending or verified only if within 100 m"| Mem
```

## State and data

- Reads LATEST_LOCATION (host). On success writes JOIN_REQUEST (with entrant fix and `distanceM`, host-visible) or VERIFIED_MEMBER/PARTICIPATION/USER_ROOM.
- Membership: Unverified -> Pending Approval or Verified. On failure nothing is written.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Over 100 m | `TOO_FAR`, move-closer message; user retries |
| Entrant fix stale, inaccurate, or mock | `LOCATION_*` retry state ([ROOM-10](ROOM-10.md)) |
| Host fix missing/stale | `HOST_LOCATION_UNAVAILABLE`; never authorizes entry |
| Retried request | Idempotent: existing pending/verified result returned |
| Spoofed coordinates | Not detectable in general; documented limit ([05 §7](../../05-security-privacy-and-threat-model.md#7-proximity-validation-limits)) |

## Interfaces and contracts

- `requestJoin` ([04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)): errors `TOO_FAR`, `LOCATION_STALE`, `LOCATION_INACCURATE`, `LOCATION_MOCK`, `HOST_LOCATION_UNAVAILABLE`.
- Constants: `MAX_JOIN_DISTANCE_M = 100` (Stack §8).

## Acceptance and test traceability

- **AT-02** (direct): 99 m succeeds subject to approval, 100 m eligible, 101 m denied, for discovery, code, and link. Exact boundaries via backend tests with fixed coordinates; real GPS for approximate behaviour.
- Unit (`node:test`): haversine distance at boundary pairs; inclusive comparison.
- Emulator: host fix absent -> `HOST_LOCATION_UNAVAILABLE`; link entrant at 101 m denied.
- Device: two phones at the meeting point and one ~200 m away.

## Open questions and feasibility gates

- Spoofing acceptance [DR-10](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14); entry-channel semantics [U-01](../../09-decisions-and-open-questions.md#newly-identified-unknowns).
