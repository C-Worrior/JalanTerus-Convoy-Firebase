# MUSIC-05 — Cross-phone listening is integration-gated

Back to [README](../../README.md) · [Traceability](../../10-requirement-traceability.md) · [Architecture](../../02-system-architecture.md)

## Requirement identity and source

| Field | Value |
| --- | --- |
| ID | MUSIC-05 |
| Category | Spotify playlist and music |
| PRD source | §6.7; §10 Spotify boundary |
| Requirement text | "Treat cross-phone listening as an integration-gated requirement. Do not declare it implemented merely because track metadata or the host's player controls are displayed. See Section 10." |
| Status | **Confirmed.** **Feasibility gate S3.** This is a **completion-criteria constraint**, enforced through the release process rather than runtime code. |

## Purpose and scope

- **User need:** honest claims about what music experience works.
- **Actors:** QA, product owner, engineering lead.
- **Trigger:** S3 spike and release readiness review.
- **Preconditions:** host controls implemented ([MUSIC-01](MUSIC-01.md)).
- **Postconditions:** listening status recorded as validated for specific account types, accepted fallback (MUSIC-06), or "member listening not validated".
- **Out of scope:** synchronized playback; relaying Spotify audio.

## Rules and authorization

- Evidence required: actual members hearing playlist audio on their phones per the chosen design; metadata display or host controls alone do not count (PRD §15).
- Spotify transfer playback requires Premium and targets one device per request; it does not establish broadcasting to every member (PRD §10).
- Product acceptance of the fallback is recorded in [09](../../09-decisions-and-open-questions.md) ([DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14)) before the release notes claim listening.

## Happy-path sequence

Validation and acceptance flow that gates the claim.

```mermaid
sequenceDiagram
    actor QA as QA tester
    participant HA as Host app
    participant SP as Spotify
    participant MA as Member app (free and Premium)
    actor PO as Product owner
    QA->>HA: host authorizes, plays shared playlist
    HA->>SP: App Remote, Web API
    QA->>MA: open shared playlist in member's own Spotify
    MA->>SP: member playback with own account
    QA->>QA: record per account type: hears audio yes or no
    QA->>SP: record transfer-playback behaviour
    QA->>PO: S3 results
    alt results acceptable
        PO->>PO: accept MUSIC-06 for tested account types (DR-06)
    else not acceptable
        PO->>PO: label "member listening not validated" in release notes
    end
```

## Requirement-focused system architecture

Evidence flows from devices into the decision register and release notes.

```mermaid
flowchart LR
    subgraph Devices["Test devices"]
        HA["Host app + Spotify Premium"]
        MF["Member app + Spotify free"]
        MP["Member app + Spotify Premium"]
    end
    subgraph Records["Project records"]
        S3["S3 spike record"]
        DR["Decision register DR-06"]
        RN["Release notes scope statement"]
    end
    HA -->|"host control results"| S3
    MF -->|"listening result"| S3
    MP -->|"listening result"| S3
    S3 -->|"evidence"| DR
    DR -->|"accepted or not validated"| RN
```

## State and data

- No runtime data. Project records: S3 results, DR-06 decision.

## Failure, retry, and recovery

| Case | Handling |
| --- | --- |
| S3 inconclusive | Repeat with documented accounts/devices; no claim meanwhile |
| Spotify policy change | Recheck docs; update [08](../../08-integrations-and-feasibility-gates.md) |

## Interfaces and contracts

- None at runtime; see I-14..I-16 in [08](../../08-integrations-and-feasibility-gates.md).

## Acceptance and test traceability

- **AT-19** (direct): demonstrate listening using the validated provider design.
- Evidence: S3 record per account type and device; DR-06 entry.

## Open questions and feasibility gates

- S3; [DR-06](../../09-decisions-and-open-questions.md#open-decisions-from-prd-16-and-stack-14).
