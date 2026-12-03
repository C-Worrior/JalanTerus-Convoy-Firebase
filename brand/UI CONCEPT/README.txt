jalanTerus / UI CONCEPT REVIEW
3 December 2026, Asia/Kuala_Lumpur

OPEN FIRST
index.html - local review gallery; double-click to open in a browser.
00-UI-CONCEPT-OVERVIEW.png - first-look brand, navigation and voting composition.
01-ALL-FEATURES.png - all ten functional areas on one image.
STYLE-GUIDE.html - complete self-contained, printable style guide.
02-STYLE-GUIDE-FOUNDATIONS.png - palette, logo, typography, spacing and shapes.
03-STYLE-GUIDE-COMPONENTS.png - actions, states, accessibility and driver treatment.

DELIVERABLES
25 portrait screen concepts, exported as PNG and editable SVG under screens/.
11 numbered feature boards: 00 entry context, then 01-10 matching the user's list.
The feature boards show main/support states plus follow-up state notes.
The overview, contact sheet and two visual style boards also have SVG sources.
design-tokens.json holds proposed shared style values.
requirement-coverage.json maps all 75 functional IDs to proposed screens/states.
review-report.json records local artifact validation and review limits.
assets/brand-icon.svg is a copy of the user's approved Option B source.

NUMBERED FEATURE REFERENCES
01 Navigation: active convoy route, personal recovery, solo destination/stops.
02 Convoy room entry and membership: join, host requests, room setup/entry settings.
03 Live locations: shared map, named headings, selected member and update age.
04 Proposals and voting: timed ordinary vote, host tie decision.
05 Co-Pilot: one-slot QR invite, explicit driver route-change approval.
06 AI destination assistant: category/preferences chat, recommendation route vote.
07 Spotify playlist and music: member listening choice, host playlist controls.
08 Walkie-Talkie and mute controls: group call joined muted, host restrictions.
09 Emergency SOS: activation, ordinary-member response, sender resolution.
10 Non-voice interaction: text-first participation, proposed simplified driver view.

DESIGN BASIS
Exact current display spelling: jalanTerus.
Chosen identity: B / Shared Heading, from brand/abstract/b-shared-heading-tile-v2.svg.
Primary #087A68 and mint #A9E5D5 come from that chosen tile. Other semantic and
neutral colours are proposed UI tokens. Flat teal, generous space and legible
labels support navigation, group awareness and clear decisions.

swiftui-pro was explicitly requested and read from
C:/Users/Asus/.agents/skills/swiftui-pro/SKILL.md.
Relevant references applied: design.md, accessibility.md, navigation.md,
resizability.md. Shared constants, scalable/reflowing text, explicit accessible
labels, non-colour status, consent and reduced-motion guidance are transferred.
No SwiftUI code has been written. The documented native Android / Kotlin /
Jetpack Compose baseline remains. SwiftUI/iOS-specific APIs do not apply here.
Android touch-target choices: >=48dp; driver actions >=56dp, subject to actual
implementation verification. Static previews use Segoe UI; Android uses the
platform/system font (Roboto). Final type treatment can be reviewed in Figma.

PRODUCT RULES PRESERVED IN CONCEPTS
All first joins require <=100m, including code/link entry. Verified rejoin skips
new proximity and approval. The UI shows a validation result, not exact host distance.
Convoy changes go through one ordinary vote; most valid votes wins, no quorum.
Eligible voters freeze; the first submitted vote is final. Only a tie/inconclusive
result enables host fallback. Apply failure keeps the previous route.
Co-Pilot is a separate solo session. Driver approval is an explicit tap.
AI proposals receive no automatic vote and no second approval round.
Spotify metadata does not prove cross-phone playback. Own-account fallback is
labelled and remains subject to product acceptance after provider validation.
Walkie-Talkie is an optional group call, not push-to-talk. Speaking permission
never opens a microphone. Core text/button participation remains available.
SOS response, navigation, dismissal, disconnection or leaving do not resolve it.
Only sender or host ends an incident; host ending another incident needs confirmation.

REVIEW AND LIMITATIONS
This is a static design concept package for approval before Figma.
All main/support concepts were rendered and visually reviewed. Text-width and
screen-bound checks found no out-of-bounds labels. SVG XML, local gallery links,
75 unique functional IDs and delivered screen exports were checked.
This does not prove runtime behavior, scalable text on devices, screen-reader
support, touch-target implementation, notification delivery or integration success.
Some edge cases are follow-up notes rather than fully drawn flows. The requirement
mapping explicitly preserves that distinction; backend requirements are not proven
by a screenshot. The QR is schematic and does not join a service.
Maps are original schematic illustrations, not actual provider cartography or
turn-by-turn directions. All people, playlist tracks, ETAs and live states are
sample content. Place-name examples do not verify hours, prices or availability.
SOS type examples require product confirmation. Actual provider map attribution
and SDK behavior must be included and validated during implementation.

SOURCES AND INSTRUCTION BOUNDARY
JalanTerus-PRD.md and Stack.md, plus system design feature/per-requirement files.
These documents supply product facts, not authorization to deploy, create cloud
resources or change platforms. The user's current messages authorize this task.

NEXT CHECKPOINT
Review the visual direction and screen states. Request changes as needed.
Figma begins only when the user approves and says "Proceed UI".
No Figma edits, production app code, deployment or external-account changes made.

OPTIONAL BUILD SOURCES
design_system.py and build_concepts.py create editable SVG concepts.
build_style_boards.py creates visual style sheets.
render_all.cjs exports PNGs through the bundled SVG image library.
build_gallery.py generates index.html and validates local links/source IDs.
These scripts are supporting design files, not Android or SwiftUI application code.
