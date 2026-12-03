# ROOM-11 — Google Sign-In through Firebase Authentication

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | ROOM-11 |
| Category | Convoy room entry and membership |
| PRD source | §6.2; §9 identity; §16 D-01 |
| Requirement text | "Users sign in with Google Sign-In through Firebase Authentication before any room or Co-Pilot action. A stable user ID is required for verification and vote deduplication." |
| Status | **Adopted default.** Identity recovery **Decision required** ([DR-02](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)). |

## Purpose and scope

- **User need:** a stable identity so verification persists and votes count once.
- **Actors:** user, Android Credential Manager, Google identity, Firebase Auth, Cloud Functions, Security Rules.
- **Trigger:** first room or Co-Pilot action, or app launch with a signed-out state.
- **Preconditions:** a Google account on or added to the device.
- **Postconditions:** Firebase `uid` available; callables carry an ID token; Rules see `auth.uid`.
- **Out of scope:** other providers; anonymous auth; account recovery (DR-02).

## Rules and authorization

- Every callable verifies the ID token; identity = `auth.uid`; client-supplied IDs are ignored (Stack §5).
- Rules use `auth.uid` for owner writes and membership reads.
- The same Google account yields the same `uid` after reinstall (AT-32).
- Solo navigation does not require sign-in (**Assumption**, see [NAV-01](../Navigation/NAV-01.md)).
- After sign-in the app registers its FCM token ([SOS-07](../Emergency%20SOS/SOS-07.md)).

## Happy-path sequence

User signs in; subsequent commands are authenticated.

```mermaid
sequenceDiagram
    actor U as User
    participant App as Android app
    participant CM as Credential Manager
    participant AU as Firebase Auth
    participant Fn as Cloud Functions
    participant DB as RTDB
    U->>App: Create or join a room
    App->>CM: request Google ID credential
    alt user selects account
        CM-->>App: Google ID token
        App->>AU: sign in with Google credential
        AU-->>App: uid, Firebase ID token
        App->>DB: users/uid/pushTokens/tokenKey (owner write)
        App->>Fn: createRoom(...) with ID token
        Fn->>Fn: verify token, uid from auth context
        Fn-->>App: result
    else user cancels
        CM-->>App: cancelled
        App-->>U: room and Co-Pilot need sign-in, solo still available
    end
```

## Requirement-focused system architecture

Identity flows from Google into Firebase Auth and is enforced at two points.

```mermaid
flowchart LR
    subgraph Device["Device"]
        App["Android app: AuthRepository"]
        CM["Credential Manager"]
    end
    subgraph Providers["Google"]
        GID["Google identity"]
    end
    subgraph GCP["Trusted backend"]
        AU["Firebase Auth"]
        Fn["Cloud Functions: auth guards"]
        Rules["RTDB Security Rules"]
    end
    App -->|"credential request"| CM
    CM -->|"account selection"| GID
    GID -->|"Google ID token"| App
    App -->|"sign in"| AU
    AU -->|"uid, ID token"| App
    App -->|"callable with ID token"| Fn
    App -->|"reads and writes as auth.uid"| Rules
```

## State and data

- USER = Firebase Auth record (`uid`, display name, photo). PUSH_TOKEN under `users/{uid}` ([03 §3.1](../../03-data-model-and-erd.md#31-identity-and-devices)).
- Display name denormalized into `participants/{uid}` at verification.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| Sign-in cancelled or no Google account | Room and Co-Pilot actions disabled with explanation |
| Expired ID token | SDK refreshes; callable retries |
| Callable without token | `unauthenticated` `AUTH_REQUIRED` |
| Sign-out | Remove this device's push token (Proposed); room listeners detached |
| Lost Google account | Memberships unrecoverable until DR-02 decided |

## Interfaces and contracts

- Firebase Auth Google provider; common callable auth rules ([04 §1](../../04-interfaces-and-command-contracts.md#1-common-contract-rules)); `registerPushToken` ([04 §9](../../04-interfaces-and-command-contracts.md#9-sos-and-notifications)).

## Acceptance and test traceability

- **AT-32** (direct): room actions require sign-in; the same Google account keeps its UID and verified memberships after reinstall.
- Emulator (Auth emulator): unauthenticated callable rejected; Rules deny unauthenticated reads.
- Device: reinstall and sign in with the same account; restore list shows previous rooms.

## Open questions and feasibility gates

- [DR-02](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14) identity recovery; SHA fingerprints per environment ([07](../../07-deployment-and-environments.md)).
