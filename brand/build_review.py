"""Create the approval overview and a visual inspection sheet, without launching a browser."""
from pathlib import Path
import sys, re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
SKILL = Path(r'C:\Users\Asus\.codex\skills\logo-design')
sys.path.insert(0, str(SKILL/'scripts'))
import concept_sheet
concept_sheet.render_png.render = lambda *args, **kwargs: False

keys = ['a-roadmates', 'b-one-passage', 'c-convoy-flow']
names = ['Roadmates', 'One Passage', 'Convoy Flow']
symbols = [ROOT/'concepts'/f'{k}-symbol-v4.svg' for k in keys]
lockups = [ROOT/'concepts'/f'{k}-lockup-v4.svg' for k in keys]
sys.argv = ['concept_sheet']+[str(p) for p in symbols]+['--lockups']+[str(p) for p in lockups]+[
    '--names', *names, '--notes', 'Car and motorcycle. One shared road.',
    'Two vehicles in one open passage.', 'Distinct vehicles moving forward together.',
    '--title', 'JalanTerus / Logo concepts',
    '--subtitle', 'Car + motorcycle. Designed for travelling together.',
    '--recommend', '1', '--greyscale', '-o', str(ROOT/'JalanTerus-logo-concepts.png')]
concept_sheet.main()

checkdir = ROOT/'checks'
checkdir.mkdir(exist_ok=True)
f = 'font-family="Segoe UI,Arial,sans-serif"'
pieces = ['<rect width="1600" height="1460" fill="#f3f3f0"/>',
          f'<text x="48" y="64" {f} font-size="32" font-weight="700">JalanTerus / visual checks</text>',
          f'<text x="48" y="100" {f} font-size="18" fill="#555">Concept artwork only. Small sizes below are displayed at actual pixel dimensions.</text>']

def label(x,y,s):
    return f'<text x="{x}" y="{y}" {f} font-size="17" fill="#555">{s}</text>'

for i,p in enumerate(symbols):
    y = 140+i*342
    pieces += [f'<rect x="32" y="{y}" width="1536" height="318" rx="16" fill="white"/>',
               f'<text x="52" y="{y+36}" {f} font-size="22" font-weight="700">{chr(65+i)} / {names[i]}</text>']
    pieces += [concept_sheet.embed(str(p),f'large{i}',52,y+44,240,240)]
    # Exact sizes, without interpolation from the large rendering.
    sx = 336
    for size in [64,32,24,16]:
        pieces += [concept_sheet.embed(str(p),f'small{i}{size}',sx,y+108-size,size,size),label(sx,y+138,f'{size}px')]
        sx += size+36
    pieces += [label(336,y+210,'16px: vehicle detail reduces.'),
               label(336,y+240,'Final small-size cut follows approval.')]
    reverse = concept_sheet.embed(str(p),f'reverse{i}',0,0,144,144).replace('#111111','#ffffff')
    pieces += [f'<rect x="764" y="{y+64}" width="144" height="144" rx="18" fill="#111111"/>',
               f'<g transform="translate(764 {y+64})">{reverse}</g>',label(764,y+236,'Reversed')]
    mirrored = concept_sheet.embed(str(p),f'mirror{i}',0,0,144,144)
    pieces += [f'<g transform="translate(1128 {y+64}) scale(-1 1)">{mirrored}</g>',label(984,y+236,'Mirrored')]
    rotated = concept_sheet.embed(str(p),f'rotate{i}',0,0,144,144)
    pieces += [f'<g transform="translate(1350 {y+208}) rotate(180)">{rotated}</g>',label(1206,y+236,'180-degree view')]

pieces += [f'<text x="52" y="1220" {f} font-size="24" font-weight="700">Reference shelf / study only, trademarks belong to their owners</text>']
refs = ['airbnb.svg','google-maps.svg','framer.svg','pagekit.svg']
for j,file in enumerate(refs):
    x = 60+j*156
    pieces += [concept_sheet.embed(str(SKILL/'assets'/'library'/'svg'/file),f'ref{j}',x,1244,72,72),label(x,1350,file.replace('.svg',''))]
for j,p in enumerate(symbols):
    x = 900+j*172
    pieces += [concept_sheet.embed(str(p),f'peer{j}',x,1244,72,72),label(x,1350,chr(65+j)+' / JalanTerus')]
sheet = '<svg xmlns="http://www.w3.org/2000/svg" width="1600" height="1460" viewBox="0 0 1600 1460">'+''.join(pieces)+'</svg>'
(checkdir/'visual-checks.svg').write_text(sheet, encoding='utf-8')
for p in symbols+lockups+[ROOT/'JalanTerus-logo-concepts.svg', checkdir/'visual-checks.svg']:
    ET.parse(p)
print('All review SVGs parsed. Visual sheet written to checks/visual-checks.svg.')
