# NAV-01 — Solo navigation to a destination with optional stops

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | NAV-01 |
| Category | Navigation |
| PRD source | §6.1 Navigation |
| Requirement text | "Provide map-based navigation to a selected destination with optional stops in Solo Mode." |
| Status | **Confirmed.** **Feasibility gate S1** (Navigation SDK behaviour on target devices, regions, transport modes). |

## Purpose and scope

- **User need:** a single traveller navigates independently; this is also the foundation for Co-Pilot (CP-01) and convoy guidance (NAV-02).
- **Actors:** solo user.
- **Trigger:** user chooses Solo, selects a destination, optionally adds ordered stops, starts guidance.
- **Preconditions:** location permission granted; Navigation SDK terms accepted on the device (S1); network available for route calculation.
- **Postconditions:** turn-by-turn guidance runs on the device. No shared or backend state is written.
- **Out of scope:** offline navigation (PRD §4.2); sharing location; any convoy route. **Assumption:** solo navigation does not require sign-in, because ROOM-11 requires sign-in only for room and Co-Pilot actions.

## Rules and authorization

- Device-only feature: the Android app and the Navigation SDK own the whole flow; no Cloud Functions call.
- Stops are ordered and editable by the solo user only.
- Transport modes: car and motorcycle where the provider supports them in Malaysia (**Assumption** extending NAV-05's mode list to Solo).
- The app must include the Navigation SDK without the standalone Maps SDK (Stack §4, S1).

## Happy-path sequence

Solo user selects a destination and a stop, then starts guidance; no backend involvement.

```mermaid
sequenceDiagram
    actor U as Solo user
    participant App as Android app
    participant PS as Places SDK
    participant NS as Navigation SDK
    participant LP as Fused Location Provider
    U->>App: search "destination"
    App->>PS: autocomplete(query)
    PS-->>App: predictions with placeId
    U->>App: choose destination, add stop
    App->>NS: set destinations(stop, destination, travel mode)
    alt route found
        NS-->>App: route ready, ETA
        U->>App: Start
        App->>NS: start guidance
        loop while guiding
            LP-->>NS: position, heading
            NS-->>App: maneuver, remaining ETA
        end
    else no route or no network
        NS-->>App: route error
        App-->>U: explain, offer retry or edit stops
    end
```

## Requirement-focused system architecture

Everything runs inside the device; Google services are reached only through the SDKs.

```mermaid
flowchart LR
    subgraph Device["Device"]
        Solo["SoloScreen + ViewModel"]
        NavWrap["Navigation SDK wrapper"]
        PSDK["Places SDK"]
        NSDK["Navigation SDK"]
        FLP["Fused Location Provider"]
    end
    subgraph Providers["Google Maps Platform"]
        GMP["Places and navigation services"]
    end
    Solo -->|"query text"| PSDK
    PSDK -->|"placeId, name"| Solo
    Solo -->|"ordered waypoints, mode"| NavWrap
    NavWrap -->|"destinations, start guidance"| NSDK
    FLP -->|"position"| NSDK
    NSDK -->|"route request via SDK"| GMP
    NSDK -->|"maneuvers, ETA"| Solo
```

## State and data

- Destination, stops, travel mode, and guidance state are **device-local** and held in the ViewModel/Navigation SDK session; not persisted (Proposed).
- No RTDB entity. Solo state becomes shared only when a Co-Pilot session mirrors it ([CP-03](../Co-Pilot/CP-03.md)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Location permission denied | Explain why location is needed; guidance cannot start; search still works (PRD §11 permissions) |
| Terms not accepted | Show the SDK terms flow; no guidance until accepted |
| No network / route not found | Error with retry; destination and stops kept |
| App backgrounded | Guidance continues if the Navigation SDK supports it with the foreground service (verify in S1) |
| Provider quota or key error | Feature-level error; app remains usable |

## Interfaces and contracts

- Places SDK autocomplete and place details (device).
- Navigation SDK destination, guidance, and listener APIs; exact methods from current official docs ([08](../../08-integrations-and-feasibility-gates.md), I-01, I-03).
- No callable command. See [04 §13](../../04-interfaces-and-command-contracts.md#13-provider-calls-backend-unless-noted).

## Acceptance and test traceability

- **AT-01** (direct): solo user selects destination and stop and navigates without room or co-pilot.
- Unit: ViewModel keeps waypoint order on add/remove.
- Device: device matrix (stock Android + Xiaomi/Oppo/Vivo), car and two-wheeler modes where available.
- No emulator test applies (no backend).

## Open questions and feasibility gates

- S1 navigation behaviour ([08](../../08-integrations-and-feasibility-gates.md), I-01).
- Minimum Android version [DR-03](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
- Two-wheeler support in Malaysia (I-02).
