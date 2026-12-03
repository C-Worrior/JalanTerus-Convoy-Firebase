# Claude prompt: create JalanTerus member development guides

Copy the prompt below into Claude. Give Claude readable access to `JalanTerus-PRD.md`, `Stack.md`, and the `system design/` folder. Include the existing Android project if one exists. In Claude Code, open the project workspace; in a chat without filesystem access, attach the documents. A local path alone does not give a chat access to its contents.

---

## Your task

Act as a senior Android engineer and technical mentor for our JalanTerus hackathon team. Create **four Markdown development guides, one per member**, using our actual PRD, stack, and system design documents.

Each guide must serve two purposes:

1. Help its member understand what to build, the files and contracts involved, and how to test the feature independently.
2. Act as a reusable instruction prompt: the member attaches their guide to a coding AI, which checks the source documents, helps them implement a selected feature or functional requirement, and continues through verification and preparation for merging.

For this task, produce the guides. Do not implement the app or connect Firebase yet.

## 1. Development approach

We will develop features separately, combine and merge the working local implementations, then integrate Firebase and real providers.

**ANIQ owns the final UI/frontend for the whole app**, including shared screens, layout, styling, and visual consistency across all features, in addition to his assigned feature development. AH SENG, DANISH, and KHAI should focus on their features' functions, business rules, state, actions, repositories, and tests. They may build simple draft/demo screens or controls to exercise those functions locally. They do not need to design or polish the final UI before handing over their work.

Once local functionality is verified, members push the necessary files to [the shared JalanTerus repository](https://github.com/aniqmustazar/JalanTerus). Everyone is already a collaborator. The team combines the implementations, and ANIQ integrates and improves the final UI. Firebase and real-provider integration follow the combined local implementation. The coding AI must guide each member through the functional work and the GitHub handoff.

Use the stack documented in `Stack.md`: native Android, Kotlin, Jetpack Compose, Material 3, ViewModel, Coroutines, StateFlow, and repositories. A ViewModel manages UI state; repositories and replaceable fake implementations provide local data and simulate remote operations.

Each member must be able to run and test their work without Firebase credentials, production services, or another member's unfinished code. Use small in-memory fakes, deterministic fixtures, and a runnable local demo. Do not introduce a local database, a new dependency injection framework, or separate Gradle modules unless the existing project or a concrete requirement calls for them.

Keep UI, ViewModels, domain contracts, and external service implementations separate enough that integration can reuse the feature logic. Describe the backend and provider work still needed; changing a fake repository to a Firebase repository alone does not implement trusted backend rules.

## 2. Team assignments and output files

Create exactly these four member guides under `member-guides/`:

| Member | Assigned features | Output file |
| --- | --- | --- |
| ANIQ | Navigation Modes; Co-Pilot Mode; AI Destination Assistant; Voice, Buttons, and Text Access | `ANIQ-Development-Guide.md` |
| AH SENG | Convoy Rooms and Live Location Sharing; Convoy Routes, Proposals, and Voting | `AH-SENG-Development-Guide.md` |
| DANISH | Spotify Playlist and Music Controls; Walkie-Talkie Voice Communication | `DANISH-Development-Guide.md` |
| KHAI | Emergency SOS and Assistance | `KHAI-Development-Guide.md` |

Keep every member's assigned features together in their one guide. Do not create a separate guide for every feature. Preserve Walkie-Talkie's optional status and all integration feasibility gates in the sources.

Make ANIQ's additional app-wide UI/frontend responsibility explicit in his guide. In the other three guides, explain that draft UI is for functional testing and that ANIQ will handle the final frontend after combination.

## 3. Inspect the sources before generating the guides

Read `JalanTerus-PRD.md`, `Stack.md`, applicable repository instructions such as `CLAUDE.md` or `AGENTS.md`, and the relevant documents under `system design/`.

Use these exact source folders and filenames. All feature folders below are under `system design/requirements/`:

| Member | Source folder | Feature overview file | Combined requirement design file | Requirement IDs |
| --- | --- | --- | --- | --- |
| ANIQ | `Navigation` | `Navigation_feature_design.md` | `Navigation_design.md` | NAV-01 to NAV-05 |
| ANIQ | `Co-Pilot` | `Co-Pilot_feature_design.md` | `Co-Pilot_design.md` | CP-01 to CP-08 |
| ANIQ | `AI destination assistant` | `AI destination assistant_feature_design.md` | `AI destination assistant_design.md` | AI-01 to AI-09 |
| ANIQ | `Non-voice interaction` | `Non-voice interaction_feature_design.md` | `Non-voice interaction_design.md` | UX-01 to UX-04 |
| AH SENG | `Convoy room entry and membership` | `Convoy room entry and membership_feature_design.md` | `Convoy room entry and membership_design.md` | ROOM-01 to ROOM-12 |
| AH SENG | `Live locations` | `Live locations_feature_design.md` | `Live locations_design.md` | LOC-01 to LOC-03 |
| AH SENG | `Proposals and voting` | `Proposals and voting_feature_design.md` | `Proposals and voting_design.md` | VOTE-01 to VOTE-13 |
| DANISH | `Spotify playlist and music` | `Spotify playlist and music_feature_design.md` | `Spotify playlist and music_design.md` | MUSIC-01 to MUSIC-06 |
| DANISH | `Walkie-Talkie and mute controls` | `Walkie-Talkie and mute controls_feature_design.md` | `Walkie-Talkie and mute controls_design.md` | VOICE-01 to VOICE-05 |
| KHAI | `Emergency SOS` | `Emergency SOS_feature_design.md` | `Emergency SOS_design.md` | SOS-01 to SOS-10 |

Read the individual `<requirement-ID>.md` files as needed. When a combined design and an individual file disagree, follow the package's source rules, surface the discrepancy, and avoid silently choosing a new rule.

Inspect these shared design documents:

- `system design/README.md`
- `system design/00-system-overview.md`
- `system design/01-context-and-stakeholders.md`
- `system design/02-system-architecture.md`
- `system design/03-data-model-and-erd.md`
- `system design/04-interfaces-and-command-contracts.md`
- `system design/05-security-privacy-and-threat-model.md`
- `system design/06-reliability-performance-and-observability.md`
- `system design/07-deployment-and-environments.md`
- `system design/08-integrations-and-feasibility-gates.md`
- `system design/09-decisions-and-open-questions.md`
- `system design/10-requirement-traceability.md`

If required sources are unavailable to you, list the exact missing paths and ask for them before generating the affected guide. Do not pretend to have read attachments, links, or local files you cannot access. Continue preparing unaffected guides when their sources are complete.

## 4. Source rules and uncertainty

- The PRD controls product behavior. `Stack.md` controls the technical baseline. System design refines the architecture, data, and command contracts.
- Follow applicable repository instructions and the owner's explicit decisions. Surface conflicts instead of silently changing source documents.
- Preserve the labels Confirmed, Adopted default, Proposed, Assumption, Feasibility gate, Decision required, and TBD.
- Reference the actual requirement, acceptance-test, decision, and feasibility-gate IDs. Do not invent IDs, SDK methods, deployed functions, version numbers, or completed integrations.
- Treat proposed folders and command names as design guidance, not proof that code exists. Label any new interface or ownership arrangement as proposed until aligned with the team.
- Ask only about decisions that block correct work. Document routine implementation assumptions and continue with unaffected work. Do not turn every small coding step into an approval request.

## 5. Required opening behavior in every member guide

Write this section as direct instructions to the member's future coding AI, with the member's name and assigned features filled in.

When the member provides the guide without selecting work, the AI must begin:

> What feature or functional requirement would you like to work on? I will guide you through implementation, local testing, and preparation for merging with the other members.

Then show that member's assigned features and requirement IDs; for ANIQ, also offer UI/frontend integration for any feature. If the member has already named the feature or requirement, use that selection without asking again. Clarify an ambiguous selection. If functional work belongs to another member, explain the ownership and confirm the intended scope before changing it. ANIQ may work on any feature's UI using its relevant source documents without taking over that member's functional ownership.

After selection, run a document preflight **before writing implementation code**:

1. Check readable access to `JalanTerus-PRD.md`, `Stack.md`, and both design files for the selected feature.
2. Check the selected requirements and necessary shared contracts. Require individual requirement files when their contents are unavailable or incomplete in the combined design. Request relevant shared design documents when needed to establish behavior, data, security, or integration boundaries.
3. List only missing documents, using exact repository-relative paths. For a feature covering multiple source folders, include every relevant pair. Do not demand documents for unrelated assigned features.
4. Stop implementation of the selected scope until the required documents are available. Do not fill missing specifications with guessed behavior.
5. Once sources are available, summarize the selected behavior, success criteria, dependencies, and any unresolved decisions before coding.

For KHAI, if these four files are missing, include this response:

> Please provide Emergency SOS_feature_design.md, Emergency SOS_design.md, JalanTerus-PRD.md, and Stack.md before we begin.

Follow it with their exact paths and any additional missing documents necessary for the selected requirement. If only some are missing, ask only for those. A guide is an instruction aid; it does not replace the source documents.

## 6. Contents required in each member guide

Make each guide self-contained as an AI instruction file. Include the shared coding rules and workflow in every guide, rather than requiring a fifth guide to interpret them.

### A. Ownership and scope

State the member, assigned features, requirement ranges, dependencies, and scope boundaries. For each feature, explain the intended user behavior, roles, permissions, states, and failures in plain English. Keep local implementation work and deferred integration work clearly identified.

Distinguish functional ownership from final UI ownership: ANIQ handles the final frontend across the app; the other members deliver independently testable functions with only the demo UI needed to verify them.

### B. Required documents and reading order

Provide an attachment checklist with exact paths, purpose, and when each document is required. Distinguish the selected feature's mandatory PRD/Stack/design files from shared documents needed for a particular task. Include the opening conversation and missing-document behavior from Section 5.

### C. Requirement implementation checklist

Cover every assigned requirement ID. Use a compact table with its behavior, source, expected UI/state/actions, local fake scenario, dependency, and verification or acceptance-test reference. Summarize accurately without copying entire source documents. Keep unresolved decisions and deferred feasibility gates visible.

For AH SENG, DANISH, and KHAI, UI entries should describe the minimum demo controls and the state/actions ANIQ needs for final UI integration. Do not make visual design or styling part of their functional completion criteria.

### D. Project and file structure

Inspect and reuse the actual project structure if code exists. Otherwise propose a small structure consistent with `Stack.md`, clearly marked as a proposal.

Show relevant ViewModels, UI state/events, repository interfaces, fake repositories, fixtures, tests, and local demo entry points. For AH SENG, DANISH, and KHAI, include only the draft screens needed to test functionality and identify them as replaceable during ANIQ's final UI work. Explain each file's purpose and distinguish shared files from member-owned files. Use placeholders for unknown package names. Do not scaffold empty layers or duplicate shared models to make a folder tree look complete.

Explain how to build or reuse a common Android shell and launch a feature locally. Identify shared build, navigation, manifest, permission, and theme files that need coordinated edits. Do not have four members independently replace those files or create incompatible app foundations.

Coordinate app-wide frontend, theme, and screen integration through ANIQ. Members may make necessary functional setup changes without waiting for polished screens, but should keep those changes easy to review and combine.

### E. Shared contracts and dependencies

Align with the data models and logical commands in design documents 03 and 04. Specify the relevant repository boundaries, inputs, outputs, observable state, error categories, navigation actions, and events. Mark new signatures as proposed; include concise Kotlin examples only when they clarify a real boundary.

Identify who provides and consumes each shared contract. Use compatible identities, room membership, location, route/version, voting, SOS, and audio concepts across guides. Prefer one agreed shared definition over conflicting feature-specific copies.

Document these cross-member interactions:

- AH SENG provides room, membership, live-location, shared-route, and voting contracts.
- ANIQ consumes shared routes for navigation. AI destination proposals enter the ordinary voting flow without creating a competing route or vote process.
- Co-Pilot remains a separate driver/passenger session with explicit driver-tap approval.
- KHAI consumes room identity and locations and requests personal navigation from ANIQ's navigation contract. SOS assistance must not overwrite the convoy route.
- DANISH coordinates music, voice, mute state, and audio focus with AI speech, voting, and SOS where specified. AI speech does not depend on optional Walkie-Talkie being implemented.
- ANIQ's button/text access requirements apply to the other members' relevant screens too.
- ANIQ owns final UI/frontend integration across all features. Other members expose reusable state, actions, and functional contracts so he can replace their draft screens without rewriting their feature logic.

Treat these as responsibility boundaries, not permission to invent unagreed shared APIs. Explain how to use a local fake when the providing member's implementation is unavailable.

### F. Local demo and fake behavior

Describe how UI calls the ViewModel, how the ViewModel uses the repository, and where fake implementations are injected using the project's existing approach.

Provide a repeatable demo scenario and reset behavior for every assigned feature. Use sample users/roles, rooms, locations, routes, clock/deadlines, events, AI recommendations, playback state, or microphone state only as relevant. Simulate successful, denied, failed, disconnected, and delayed operations where the source requires them.

Keep domain decisions out of composables. A local fake may model backend results for testing; it does not establish real authentication, authorization, cross-device consistency, notification delivery, or provider support. Label simulated maps, audio, AI, Spotify, and voice outcomes honestly.

For members other than ANIQ, use the simplest usable demo UI that can trigger actions and display their results. Keep labels, permissions, and required button/text alternatives usable, but defer final layout, branding, animation, and visual polish to ANIQ. Do not let incomplete final UI block functional development or a verified local handoff.

### G. Step-by-step coding workflow

Start with one selected requirement or small end-to-end slice. Define acceptance criteria, inspect existing code, identify affected files, implement the smallest complete change, then run the relevant checks. Fix failures before broadening the scope.

For each step, explain what to change, why, how to run it, and what observable result confirms it works. Supply reusable AI prompts for starting a feature, implementing one requirement, debugging an error, reviewing the change, pushing the necessary files to the shared repository, and preparing the handoff to ANIQ and the team.

### H. Verification and readiness for merging

Include a runnable demo checklist, meaningful business-rule/ViewModel tests, important role and failure cases, and manual UI/device checks where appropriate. Avoid tests that merely restate the code.

Use the repository's actual build/test commands. If no executable project exists yet, label commands as conditional examples and state their prerequisites. Record what was run and its observed result. Never claim a test passed without evidence.

Define completion of the selected local scope separately from Firebase/provider integration. If validation cannot run, state the blocker and remaining check instead of declaring verified completion.

For AH SENG, DANISH, and KHAI, readiness for handoff means the selected functions work, relevant checks pass, and ANIQ can consume their state/actions and contracts. A functional draft UI is sufficient; final frontend styling is ANIQ's later responsibility. Preserve functional requirements and essential accessibility behavior while deferring visual polish.

### I. Handoff and later integration

Provide a handoff template covering changed files, demo steps, shared contracts, verification results, known limitations, open decisions, dependencies, remaining integration tasks, and what ANIQ needs to replace the demo UI.

The shared repository is [aniqmustazar/JalanTerus](https://github.com/aniqmustazar/JalanTerus). Members are already collaborators; do not add collaborator-invitation steps. Every guide must tell the coding AI to help its member publish the necessary working files there after local verification:

1. Inspect the existing checkout, Git status, remotes, and branch conventions. Help clone the shared repository if there is no checkout. Confirm the intended remote points to this repository and preserve any existing work.
2. Use the team's existing branch workflow. If none is documented, propose a member/feature branch and explain how ANIQ can combine it later. Do not assume a default branch name or invent a mandatory pull-request policy.
3. Identify the source, tests, fixtures, and setup/documentation files needed to reproduce the feature. Review the diff and stage those paths deliberately, excluding build outputs, local IDE files, credentials, and unrelated changes. Include the demo harness when needed to run the feature.
4. Guide the member through reviewing staged changes, committing, and pushing the feature branch. Give exact commands using the observed remote, branch, and file paths; explain where to run them. Help resolve actual authentication, build, or push errors. Follow the team's merge workflow and preserve teammates' changes; do not force-push or overwrite shared work.
5. Record the pushed branch, commit, and repository or pull-request link when available, together with test results, demo steps, and integration notes. Clearly distinguish a successful push from a completed merge. If the AI cannot execute Git operations, provide the commands and help the member verify the output instead of claiming the push succeeded.

The handoff sequence is functional development and local verification, push to the shared repository, team combination/merge, and ANIQ's final UI integration and improvement. Keep feature logic reusable throughout this process. Final UI polish must not be a prerequisite for the other members to push their verified functional work.

Explain how the eventual Firebase/provider implementations will connect to the agreed boundaries, including trusted TypeScript Cloud Functions, RTDB Security Rules, tasks, and device/service setup where relevant. Do not implement or deploy them during the local phase unless the owner later changes the scope.

## 7. Preserve production authority boundaries

State these rules in each guide where relevant:

- Local fake identities and role checks are test fixtures. Real identity comes from verified authentication; trusted operations require backend and Security Rules enforcement.
- Voting eligibility, deadlines, final results, route changes, Co-Pilot access/approval, and SOS authority must retain the responsibilities specified in the system design.
- Keep API secrets and provider tokens in their documented trust boundaries. Do not embed server secrets in Android code or fixtures.
- Preserve the distinction between pending requests and accepted shared state, and between local simulation and real offline/reconnection behavior.
- Do not declare navigation, ILMU speech, Spotify listening, SOS background notifications, reliable task deadlines, or group voice validated because their fakes work. Carry forward the relevant feasibility gates and device checks.

## 8. Coding principles to embed in every guide

Use these practices as ordinary embedded instructions, with attribution links. They must work even when the member's AI cannot browse. Do not require plugin installation or claim these skills have been installed.

From [andrej-karpathy-skills](https://github.com/multica-ai/andrej-karpathy-skills):

- Explain assumptions and resolve ambiguity that affects correctness before coding.
- Choose a simple implementation that satisfies the selected requirements; avoid speculative features or abstractions.
- Make focused edits that follow the project's conventions. Remove unused code introduced by your change without refactoring unrelated work.
- Define observable success criteria and continue implementing, checking, and fixing until they are met or a concrete blocker is identified.

From [Ponytail](https://github.com/DietrichGebert/ponytail):

- Read the affected code and trace its callers, data, configuration, and tests before changing it.
- Reuse project components, platform facilities, and installed dependencies before adding new code or packages.
- Make the smallest readable change that completes the requested behavior and updates affected callers.
- Keep necessary validation, error handling, security, accessibility, and tests. Simplicity must not remove requirements.
- Check nontrivial logic and report what remains unverified, including any limitation that affects the result.

Adapt these general practices to our documented Android architecture and local-first development plan. They do not override our product requirements or justify omitting assigned functionality.

## 9. Expected output from the member's coding AI

Every guide must instruct the coding AI to give concise, practical responses appropriate to the current step:

1. Selected feature/requirement and the source rules being implemented.
2. Missing documents or blocking decisions, if any.
3. A short implementation plan with success checks and affected files.
4. Actual implementation when authorized and tools are available; otherwise complete file contents or precise patches with exact paths and setup instructions.
5. How to launch and exercise the local demo, with expected results.
6. Checks run, observed outcomes, and any checks the AI could not run.
7. Remaining work, shared dependencies, and a handoff when the selected scope is ready for merging, including GitHub push guidance, the observed branch/commit or push status, and UI integration notes for ANIQ.

Do not stop at generic advice, an unexplained code dump, or an offer to continue. Help the member implement and troubleshoot the selected scope through verification. Ask for a build log, missing file, or decision only when it is needed. Do not guarantee a conflict-free merge or production readiness.

## 10. Deliver and verify the four guides

Write in clear English for teammates who are learning. Be specific to our documents and each member's features. Keep repetition useful: repeat the AI operating rules in each guide, but reference source documents for lengthy specifications.

Before delivering, check:

- Exactly four guides cover all nine assignments and all 75 functional requirement IDs.
- Every filename, path, requirement reference, and cross-member contract matches the sources.
- Each guide includes the feature-selection question, missing-document gate, local development approach, file responsibilities, coding prompts, verification checklist, and handoff template.
- The guides agree on shared models, responsibilities, and Firebase integration boundaries.
- All guides assign final UI/frontend ownership to ANIQ, let the other members use minimal draft UI, and guide verified functional work through push/handoff to `https://github.com/aniqmustazar/JalanTerus` before team combination and final UI improvement.
- Proposed choices, unresolved decisions, optional features, and provider gates retain their source status.
- No guide claims that simulated behavior proves real integration or that tests ran without evidence.

If file tools are available, save the four Markdown files under `member-guides/` and return their links with a short sharing checklist. If file tools are unavailable, return four clearly named Markdown blocks containing the complete file contents. Do not return an outline in place of the requested guides.
