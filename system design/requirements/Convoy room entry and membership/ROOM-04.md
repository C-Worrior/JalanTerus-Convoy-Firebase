# ROOM-04 — Invitation settings

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-04 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §16 D-03 |
| Requirement text | "Support Approval Required, Anyone with the Link, and Link Access Disabled invitation settings. The first two retain first-join proximity enforcement; disabling links stops new link-based entry." |
| Status | **Confirmed.** Channel semantics need confirmation ([U-01](../../09-decisions-and-open-questions.md#newly-identified-unknowns)). |

## Purpose and scope

- **User need:** the host chooses how open the room is.
- **Actors:** host (sets), entrants (affected), Cloud Functions (enforces).
- **Trigger:** host changes the setting (`updateRoomSettings`) or an entrant calls `requestJoin`.
- **Preconditions:** room Active.
- **Postconditions:** `meta.settings.entryMode` updated; invitation token created or revoked accordingly.
- **Out of scope:** effect on already verified members — none; they always rejoin ([ROOM-05](ROOM-05.md)).

## Rules and authorization

- Only the host changes settings (`requireHost`).
- **Approval Required:** proximity + host approval. **Anyone with the Link:** proximity, no approval. **Link Access Disabled:** link entry rejected (`LINKS_DISABLED`).
- Proximity applies under every setting (PRD rule 1).
- **Proposed interpretation** ([U-01](../../09-decisions-and-open-questions.md#newly-identified-unknowns)): Approval Required applies to all channels; Anyone with the Link applies no approval to any channel; Link Access Disabled leaves code and discovery entry open with approval required.
- Link entry is recognized only by a valid invite token ([ADR-02](../../09-decisions-and-open-questions.md#proposed-architecture-decisions)); disabling deletes the token mapping, so an old link stops working; re-enabling issues a new token and link.

## Happy-path sequence

Host disables links; an old link is rejected; host switches to Anyone with the Link; a nearby link entrant is verified without approval.

```mermaid
sequenceDiagram
    actor H as Host
    participant HA as Host app
    participant Fn as Cloud Functions
    participant DB as RTDB
    participant EA as Entrant app
    H->>HA: Link Access Disabled
    HA->>Fn: updateRoomSettings(roomId, entryMode linkDisabled)
    Fn->>DB: meta/settings, delete roomInvites/oldToken, clear meta/inviteLink
    EA->>Fn: requestJoin(inviteToken old, via link, fix)
    Fn-->>EA: failed-precondition LINKS_DISABLED
    H->>HA: Anyone with the Link
    HA->>Fn: updateRoomSettings(roomId, entryMode anyoneWithLink)
    Fn->>DB: meta/settings, roomInvites/newToken, meta/inviteLink
    EA->>Fn: requestJoin(inviteToken new, via link, fix)
    Fn->>Fn: proximity check (ROOM-02)
    alt within 100 m
        Fn->>DB: verify member, no approval
        Fn-->>EA: verified
    else too far
        Fn-->>EA: TOO_FAR
    end
```

## Requirement-focused system architecture

Setting and invite-token lifecycle gate the link channel before proximity.

```mermaid
flowchart LR
    subgraph Device["Devices"]
        HA["Host app: settings"]
        EA["Entrant app"]
    end
    subgraph GCP["Trusted backend"]
        Settings["Cloud Functions: updateRoomSettings"]
        Join["Cloud Functions: requestJoin"]
        Meta[("RTDB: meta/settings, meta/inviteLink")]
        Inv[("RTDB: roomInvites (backend only)")]
    end
    HA -->|"entryMode"| Settings
    Settings -->|"setting"| Meta
    Settings -->|"create or delete token"| Inv
    EA -->|"requestJoin with token or code"| Join
    Inv -->|"token lookup"| Join
    Meta -->|"entryMode"| Join
    Join -->|"LINKS_DISABLED, pending, or verified"| EA
```

## State and data

- ROOM `settings.entryMode` (`approvalRequired`, `anyoneWithLink`, `linkDisabled`) and `inviteLink`; INVITE_LINK mapping (backend-only).
- Setting changes do not touch VERIFIED_MEMBER or pending JOIN_REQUESTs (Proposed: pending requests remain pending).

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Non-host change | `NOT_HOST` |
| Old link after re-enable | Old token deleted -> `LINKS_DISABLED`/`ROOM_NOT_FOUND`; new link required |
| Retry of settings update | Idempotent for the same target mode |
| Verified member with disabled links | Rejoin succeeds (ROOM-05) |

## Interfaces and contracts

- `updateRoomSettings` ([04 §2](../../04-interfaces-and-command-contracts.md#2-auth-and-room-lifecycle)); `requestJoin` ([04 §3](../../04-interfaces-and-command-contracts.md#3-discovery-and-join)).

## Acceptance and test traceability

- **AT-03** (direct): Anyone with the Link still rejects a distant first-time entrant; disabled links reject new link entry; Approval Required holds pending.
- Emulator: each setting x each channel matrix once U-01 is confirmed; old token after re-enable rejected.

## Open questions and feasibility gates

- [U-01](../../09-decisions-and-open-questions.md#newly-identified-unknowns) channel semantics and link sharing; [ADR-02](../../09-decisions-and-open-questions.md#proposed-architecture-decisions).
