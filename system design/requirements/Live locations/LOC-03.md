# LOC-03 — Member positions on the shared map

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | LOC-03 |
| Category | Live locations |
| PRD source | §6.3; §11 location freshness |
| Requirement text | "Display member positions on the shared map so the group can identify separation or delay." |
| Status | **Confirmed.** Map without guidance depends on **Feasibility gate S1**. |

## Purpose and scope

- **User need:** see who is ahead, behind, or disconnected.
- **Actors:** member app (renderer); RTDB.
- **Trigger:** location, presence, or participant updates.
- **Preconditions:** Active participation.
- **Postconditions:** markers with name and heading; last-updated/stale state where updates stopped.
- **Out of scope:** automatic separation alerts (not specified).

## Rules and authorization

- Read-only rendering from `locations`, `presence`, and `participants` (names); active members only.
- Freshness computed from server time: `now_server − ts`, using the RTDB server-time offset (Proposed). Stale threshold **TBD** ([U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns)).
- Markers and the route line are drawn on the Navigation SDK's map; members not navigating see the map without starting guidance (Stack §8, confirm in S1). The standalone Maps SDK is not used.
- State is never conveyed by colour alone (PRD §11 accessibility): stale markers also show text such as "2 min ago".

## Happy-path sequence

Member app renders live and stale markers on the Navigation SDK map.

```mermaid
sequenceDiagram
    participant DB as RTDB
    participant Repo as LocationRepository
    participant VM as Convoy map ViewModel
    participant NM as Navigation SDK map
    DB-->>Repo: participants (names), presence, locations
    Repo->>VM: member list with lat, lng, heading, ts, presence
    VM->>VM: age = server now minus ts
    alt age within threshold and connected
        VM->>NM: draw marker with heading and name
    else stale or disconnected
        VM->>NM: draw last-known marker with "last updated" label
    end
    VM->>NM: draw canonical route polyline (NAV-02)
    loop on each update
        DB-->>Repo: changed location record
        Repo->>VM: update one member
        VM->>NM: move marker
    end
```

## Requirement-focused system architecture

Three RTDB subtrees combine into one map overlay.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Loc[("RTDB: locations")]
        Pres[("RTDB: presence")]
        Part[("RTDB: participants")]
        Off["RTDB server time offset"]
    end
    subgraph Device["Member device"]
        Repo["LocationRepository"]
        VM["Convoy map ViewModel"]
        NM["Navigation SDK map: markers, route line"]
    end
    Loc -->|"lat, lng, heading, ts"| Repo
    Pres -->|"connected state"| Repo
    Part -->|"display names, active"| Repo
    Off -->|"clock offset"| VM
    Repo -->|"merged member states"| VM
    VM -->|"markers, stale labels"| NM
```

## State and data

- Reads LATEST_LOCATION, PRESENCE, PARTICIPATION. Rendering state is device-local and derived.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Member disconnected | Last-known marker with time label |
| Member left | Record deleted (Proposed); marker removed |
| Own device offline | Banner "Reconnecting"; markers frozen with ages growing |
| Navigation SDK cannot draw markers without guidance | S1 records it; alternative presentation **TBD** |

## Interfaces and contracts

- Listeners on `locations`, `presence`, `participants` ([04 §12](../../04-interfaces-and-command-contracts.md#12-client-direct-rtdb-access-and-security-rules-obligations)).

## Acceptance and test traceability

- **AT-05** (direct): moving devices show member positions and headings.
- Unit: age and stale computation with a server-time offset.
- Device: one phone goes offline; others show last-updated state; accessibility check that stale is labelled in text.

## Open questions and feasibility gates

- [U-10](../../09-decisions-and-open-questions.md#newly-identified-unknowns) stale threshold; S1 map-without-guidance.
