# SOS-07 — Background notifications that open the incident

## Owner-approved SOS revision — 3 December 2026

**Confirmed for this requested SOS scope.** This section supersedes conflicting historical PRD quotations and diagrams below. Shared PRD and non-SOS documents are unchanged.

Foreground alerts use the shared room incident listener and open a popup over the current screen. A notification tap loads current incident status and never revives a resolved incident. Background FCM delivery remains subject to S4; one notification attempt is not proof of delivery. The current local implementation has no Firebase synchronization or FCM and only simulates room recipients.

Implementation evidence: local simulation only; unit tests recorded 3 December 2026 (63 tests, 0 failures, gradle testDebugUnitTest — see docs/SOS-HANDOFF.txt). Cross-device delivery is not implemented or validated.


Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | SOS-07 |
| Category | Emergency SOS |
| PRD source | §6.9; §10 FCM gate; §11 SOS delivery |
| Requirement text | "Support notifications when the app is backgrounded or not open. Tapping a notification opens the relevant SOS details. Validate delivery under actual connection and phone-setting conditions." |
| Status | **Confirmed.** **Feasibility gate S4.** FCM is an attempt, not proof of receipt. |

## Purpose and scope

- **User need:** members learn about an SOS even when the app is not on screen.
- **Actors:** Cloud Functions, FCM, Android FCM service, member apps.
- **Trigger:** `createSOS`.
- **Preconditions:** recipient registered a push token; notification permission granted (Android 13+ runtime permission requested at the SOS task, PRD §11).
- **Postconditions:** one notification attempt per recipient token; tapping opens the incident's current state.
- **Out of scope:** guaranteed delivery; delivery to force-stopped apps.

## Rules and authorization

- Recipients: other members with Active participation (Proposed); tokens from `users/{uid}/pushTokens`.
- Message: high priority, dedicated high-importance SOS channel, data `{type: sos, roomId, incidentId}`; visible text names room and sender but no coordinates ([05 T-15](../../05-security-privacy-and-threat-model.md#4-stride-threats-and-mitigations)).
- Tap -> Navigation Compose deep link -> app always loads current RTDB state, including resolved (Stack §9.4).
- Invalid tokens reported by FCM are deleted.
- Notification-denied users see active incidents when they open the app (listener).

## Happy-path sequence

Notification attempt and tap-through to current incident state.

```mermaid
sequenceDiagram
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant FCM as FCM
    participant OS as Android OS
    participant MA as Member app
    Fn->>DB: read pushTokens of active members except sender
    Fn->>FCM: send high priority, SOS channel, data roomId and incidentId
    alt token invalid
        FCM-->>Fn: unregistered
        Fn->>DB: delete users/uid/pushTokens/tokenKey
    end
    alt app foreground
        FCM-->>MA: onMessage, plus RTDB listener alert
    else background, locked, or closed normally
        FCM-->>OS: notification on SOS channel
        OS-->>MA: user taps, deep link roomId, incidentId
    else notifications denied or force-stopped
        Note over OS: not shown or not delivered
    end
    MA->>DB: load rooms/r/sos/incidentId (current state)
    DB-->>MA: active or already resolved
```

## Requirement-focused system architecture

Push is an extra channel; RTDB remains the source of truth on open.

```mermaid
flowchart LR
    subgraph GCP["Trusted backend"]
        Create["Cloud Functions: createSOS"]
        Tokens[("RTDB: users/uid/pushTokens")]
        Sos[("RTDB: sos/incidentId")]
        FCM["FCM"]
    end
    subgraph Device["Member device"]
        Svc["FCM service + SOS channel"]
        Link["Deep link: Navigation Compose"]
        Detail["Incident screen"]
    end
    Tokens -->|"recipient tokens"| Create
    Create -->|"send"| FCM
    FCM -->|"notification"| Svc
    Svc -->|"tap"| Link
    Link -->|"open roomId, incidentId"| Detail
    Sos -->|"current state on open"| Detail
```

## State and data

- PUSH_TOKEN ([03 §3.1](../../03-data-model-and-erd.md#31-identity-and-devices)); SOS_INCIDENT. Delivery is not recorded as receipt; telemetry counts attempts only ([06 §11](../../06-reliability-performance-and-observability.md#11-observability-proposed)).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Offline recipient | FCM may deliver later; app shows active SOS on reconnect |
| OEM battery manager delays or drops | Recorded in S4; users guided to exempt the app |
| Duplicate notification | Opens the same incident; one state (PRD §13) |
| Recipient left room | Not targeted; if tapped, read denied -> "no longer in room" |

## Interfaces and contracts

- FCM send in `createSOS`; `registerPushToken` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-25** (direct): SOS exercised in foreground, background, screen-locked, normally closed, offline, and notification-denied states; delivered notification opens the correct current incident; failures recorded accurately.
- S4 record: per state and device (stock Android + Xiaomi/Oppo/Vivo); force-stopped expected to fail.

## Open questions and feasibility gates

- S4; notification text content (Proposed).
