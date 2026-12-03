"""Original, editable JalanTerus navigation logo studies. Concept stage only."""
from pathlib import Path
from html import escape
import json
import sys

ROOT = Path(__file__).resolve().parent
OUT = ROOT / 'concepts'
CHECKS = ROOT / 'checks'
OUT.mkdir(exist_ok=True)
CHECKS.mkdir(exist_ok=True)
INK = '#075D52'
LIME = '#C5F277'
PAPER = '#EDF4EE'
DEEP = '#073E37'

STUDIES = [
    {
        'key': 'a-forward-j', 'name': 'Forward J', 'type': 'Letterform + arrow',
        'idea': 'A J-shaped route keeps moving forward.',
        'v1': 'M50 132 H86 V158 A24 24 0 0 0 134 158 V94 H98 L152 40 L206 94 H170 V158 A60 60 0 0 1 50 158 Z',
        'v2': 'M48 126 H86 V158 A24 24 0 0 0 134 158 V94 H96 L152 38 L208 94 H172 V158 A62 62 0 0 1 48 158 Z',
        'build': 'A 62-unit outer semicircle and 24-unit inner semicircle form the J; a 38-unit shaft rises into a 45-degree arrowhead. The open tail is 32 units tall.',
    },
    {
        'key': 'b-shared-heading', 'name': 'Shared Heading', 'type': 'Abstract route symbol',
        'idea': 'Two travel lanes join one clear direction.',
        'v1': 'M40 180 L140 80 H100 V40 H216 V156 H176 V116 L76 216 L64 204 L158 110 L146 98 L52 192 Z',
        'v2': 'M36 180 L136 80 H96 V36 H220 V160 H176 V120 L76 220 L62 206 L156 112 L144 100 L50 194 Z',
        'build': 'A 45-degree northeast arrow is split by a 17-unit open route channel; the lanes reconnect inside the head. The square head uses 44-unit arms.',
    },
    {
        'key': 'c-next-turn', 'name': 'Next Turn', 'type': 'Abstract route symbol',
        'idea': 'A continuous road becomes the next turn.',
        'v1': 'M42 218 V138 A94 94 0 0 1 136 44 H154 V14 L220 80 L154 146 V112 H136 A26 26 0 0 0 110 138 V218 Z',
        'v2': 'M42 218 V138 A88 88 0 0 1 130 50 H156 V18 L220 82 L156 146 V98 H130 A40 40 0 0 0 90 138 V202 L74 218 Z',
        'build': 'Concentric quarter-circle bends of radius 88 and 40 form a 48-unit road. A right-pointing 45-degree head and clipped tail give it a directional finish.',
    },
]

def svg(content, w=256, h=256, title='JalanTerus logo concept'):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="{escape(title)}"><title>{escape(title)}</title>{content}</svg>\n'

def path_data():
    data = json.loads((ROOT / 'wordmark-outline.json').read_text(encoding='utf-8'))
    pts, kinds = data['points'], data['types']
    if pts and isinstance(pts[0], (int, float)):
        pts = list(zip(pts[::2], pts[1::2]))
    chunks = []
    i = 0
    xy = lambda p: f'{p[0]:g} {p[1]:g}'
    while i < len(pts):
        kind = kinds[i] & 7
        if kind == 0:
            chunks.append('M' + xy(pts[i]))
        elif kind == 1:
            chunks.append('L' + xy(pts[i]))
        elif kind == 3:
            chunks.append('C' + ' '.join(xy(p) for p in pts[i:i+3]))
            i += 2
        else:
            raise ValueError(f'Unexpected GDI path type {kind}')
        if kinds[i] & 128:
            chunks.append('Z')
        i += 1
    return ' '.join(chunks), data['bounds']

WORD, BOUNDS = path_data()

def wordmark(x, y, width, fill=DEEP):
    bx, by, bw, bh = BOUNDS
    scale = width / bw
    return f'<g transform="translate({x:g} {y:g}) scale({scale:g}) translate({-bx:g} {-by:g})"><path fill="{fill}" d="{WORD}"/></g>'

def mark(s, version, x=0, y=0, size=256, fill=INK):
    return f'<svg x="{x:g}" y="{y:g}" width="{size:g}" height="{size:g}" viewBox="0 0 256 256"><path fill="{fill}" d="{s[version]}"/></svg>'

def text(x, y, value, size=20, fill=DEEP, weight=400, extra=''):
    return f'<text x="{x:g}" y="{y:g}" font-family="Segoe UI,Arial,sans-serif" font-size="{size}" font-weight="{weight}" fill="{fill}" {extra}>{escape(value)}</text>'

def build(version):
    for s in STUDIES:
        title = f'JalanTerus — {s["name"]} concept {version}'
        (OUT / f'{s["key"]}-symbol-{version}.svg').write_text(svg(f'<path fill="{INK}" d="{s[version]}"/>', title=title), encoding='utf-8')
        lockup = mark(s, version, 0, 0, 256) + wordmark(286, 84, 612)
        (OUT / f'{s["key"]}-lockup-{version}.svg').write_text(svg(lockup, 930, 256, title), encoding='utf-8')
    checks(version)

def checks(version):
    p = [f'<rect width="1800" height="1080" fill="{PAPER}"/>', text(50, 60, f'JalanTerus / visual checks / {version}', 30, weight=700)]
    for i, s in enumerate(STUDIES):
        x = 50 + i*580
        p += [text(x, 112, s['name'], 24, weight=700), mark(s, version, x+105, 145, 300)]
        p += [f'<rect x="{x}" y="470" width="520" height="170" rx="24" fill="{DEEP}"/>', mark(s, version, x+10, 475, 160, LIME)]
        p += [f'<g transform="translate({2*(x+260)+160} 0) scale(-1 1)">{mark(s, version, x+260, 475, 160, LIME)}</g>']
        p += [text(x+30, 670, 'Reversed colour', 16), text(x+280, 670, 'Mirrored', 16)]
        for j, sz in enumerate([64, 32, 24, 16]):
            sx = x + 22 + j*114
            p += [mark(s, version, sx, 714+64-sz, sz), text(sx, 810, f'{sz}px', 16)]
        p += [f'<g transform="translate({x+130} 905) rotate(180)">{mark(s, version, 0, 0, 110)}</g>', text(x+160, 890, 'Rotated 180°', 16)]
    (CHECKS / f'navigation-checks-{version}.svg').write_text(svg(''.join(p), 1800, 1080, 'JalanTerus visual checks'), encoding='utf-8')

def overview(version='v2'):
    p = [f'<rect width="1800" height="1180" fill="{DEEP}"/>']
    p += [text(66, 72, 'JalanTerus', 48, LIME, 700), text(66, 115, 'Navigation logo concepts', 24, '#D9E9DF')]
    p += [text(1734, 78, 'COLOUR STUDY  /  01', 17, LIME, 600, 'text-anchor="end" letter-spacing="2"')]
    for i, s in enumerate(STUDIES):
        x = 66+i*566
        p += [f'<rect x="{x}" y="164" width="536" height="898" rx="28" fill="{PAPER}"/>']
        p += [text(x+32, 214, chr(65+i), 22, INK, 700)]
        if i == 0:
            p += [f'<rect x="{x+350}" y="187" width="158" height="32" rx="16" fill="{INK}"/>', text(x+429, 209, 'RECOMMENDED', 12, LIME, 700, 'text-anchor="middle" letter-spacing="1"')]
        p += [f'<rect x="{x+118}" y="256" width="300" height="300" rx="70" fill="{LIME}"/>', mark(s, version, x+151, 289, 234)]
        p += [wordmark(x+78, 610, 380)]
        p += [text(x+32, 731, s['name'], 29, DEEP, 700), text(x+32, 765, s['type'], 17, INK)]
        p += [text(x+32, 812, s['idea'], 18, DEEP)]
        p += [f'<path d="M{x+32} 848 H{x+504}" stroke="#C5D6CA"/>', text(x+32, 883, 'SMALL-SIZE PREVIEW', 12, INK, 600, 'letter-spacing="1.5"')]
        for j, sz in enumerate([64, 32, 16]):
            sx = x+40+j*123
            p += [mark(s, version, sx, 913+64-sz, sz), text(sx+sz/2, 1015, f'{sz}px', 13, INK, extra='text-anchor="middle"')]
        p += [f'<rect x="{x+411}" y="913" width="64" height="64" rx="15" fill="{INK}"/>', mark(s, version, x+419, 921, 48, LIME), text(x+443, 1015, 'app tile', 13, INK, extra='text-anchor="middle"')]
    p += [text(66, 1124, 'Three directions. One app name: JalanTerus.', 20, LIME, 600), text(1734, 1124, 'Concepts for approval', 18, '#D9E9DF', extra='text-anchor="end"')]
    (ROOT / 'JalanTerus-logo-concepts.svg').write_text(svg(''.join(p), 1800, 1180, 'JalanTerus coloured navigation logo concepts'), encoding='utf-8')

NOTES = '''JALANTERUS — NAVIGATION LOGO CONCEPTS
Concept checkpoint; no approved master, full kit, or UI has been created.

Sources: JalanTerus-PRD.md, Stack.md, system design/00-system-overview.md,
system design/01-context-and-stakeholders.md, Navigation domain, requirement summaries.
Documents supply product context. The user's current instructions define this task.
Exact app name: JalanTerus. Navigation is the lead identity cue.
Audience: solo drivers/riders and groups travelling in cars and motorcycles, initially Malaysia.
Promise: a clear way forward, solo or together, with shared convoy decisions.
Attributes: clear, assured, connected, steady, practical.
Assumptions: no fixed existing palette or typeface. User explicitly requested colour.
Exploratory palette: deep teal #075D52, lime #C5F277, dark pine #073E37, pale green #EDF4EE.
The same palette is used across concepts so the comparison focuses on form.
Exploratory wordmark: locally installed Segoe UI Bold, converted to vector paths.
Typography and final colour values will be refined after a direction is approved.

CATEGORY RESEARCH
Bundled library examined: travel-transport category, arrow and negative-space marks.
Construction references: Doctrine, Unity, Markdown. None traced or reused.
Cliches avoided: plain stock pointer, map pin, compass rose, speed lines,
literal car/motorcycle drawings, and a collage of feature symbols.
Word map: JalanTerus -> road, continuity, onward; navigation -> heading, turn,
route; convoy -> together, shared lane, rejoin; confidence -> clear, steady.

LONGLIST / clarity, distinction, simplicity, relevance, small-size (1–5)
1 Forward J: an initial J route ends in a forward arrow. 5,4,5,5,5 = 24 SELECTED
2 Shared Heading: two lane ribbons connect inside one arrow. 5,4,4,5,4 = 22 SELECTED
3 Next Turn: a continuous curved road becomes a right arrow. 5,3,5,5,5 = 23 SELECTED
4 Rejoin: a branch enters a larger forward path. 4,4,3,5,3 = 19
5 Open Pointer: a negative-space trail cuts through a pointer. 4,3,4,5,4 = 20
6 JT Junction: an initial J meets an arrow-shaped T. 3,4,3,4,3 = 17
7 Shared Horizon: two arcs lead to one direction notch. 3,4,3,4,3 = 17
8 Route Ribbon: a loop opens into a forward chevron. 4,3,3,4,3 = 17
9 Convoy Dots: two location dots trail a single pointer. 4,2,4,4,3 = 17
10 Onward Wordmark: a custom T crossbar extends as an arrow. 3,4,3,4,2 = 16

RECOMMENDATION
A is the strongest bridge between the name and navigation. Its upright arrow
and hooked J are robust without vehicle details. Risk: the J reading is subtle
without the name. B most directly communicates moving together; its route gap
softens at 16px. C gives the fastest turn cue; it is closest to a familiar road sign.

NEXT WORK, ONLY AFTER APPROVAL
Refine the chosen logo and prepare a full colour/reversed/one-colour kit,
horizontal/stacked lockups, small-size drawing, app/favicon set, and usage guide.
Figma starts only after the user says “Proceed UI”. Preserve these ten references:
1 Navigation
2 Convoy room entry and membership
3 Live locations
4 Proposals and voting
5 Co-Pilot
6 AI destination assistant
7 Spotify playlist and music
8 Walkie-Talkie and mute controls
9 Emergency SOS
10 Non-voice interaction
Before Figma construction, show UI concept images for approval, as requested.

Original concepts; no trademark clearance is claimed. A professional trademark
and reverse-image review is recommended before public launch.
'''

if __name__ == '__main__':
    version = sys.argv[1] if len(sys.argv) > 1 else 'v1'
    build(version)
    if version == 'v2':
        overview(version)
    (ROOT / 'navigation-design-notes.txt').write_text(NOTES + '\nCONSTRUCTION\n' + '\n'.join(s['name']+': '+s['build'] for s in STUDIES), encoding='utf-8')
    print(f'Built three coloured {version} navigation logo concepts.')
