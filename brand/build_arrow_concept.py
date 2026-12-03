"""JalanTerus reference-led navigation logo: editable vector concept, no UI."""
from pathlib import Path
from html import escape
import math
import json
import sys

ROOT = Path(__file__).resolve().parent
CONCEPTS = ROOT / 'concepts'
CHECKS = ROOT / 'checks'
CONCEPTS.mkdir(exist_ok=True)
CHECKS.mkdir(exist_ok=True)
NAVY = '#101729'
WHITE = '#FFFFFF'

def svg(body, size=256, height=None, title='JalanTerus navigation logo concept'):
    height = height or size
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{height}" viewBox="0 0 {size} {height}" role="img" aria-label="{escape(title)}"><title>{escape(title)}</title>{body}</svg>\n'

def num(value):
    return f'{value:.2f}'.rstrip('0').rstrip('.')

def xy(point):
    return f'{num(point[0])} {num(point[1])}'

def arrow(version, fill=WHITE):
    # Expanded round stroke: four edge rectangles and four round joins, all
    # clockwise in one nonzero filled path. No strokes, raster, masks or filters.
    notch = 162 if version == 'v1' else 184 - 42 * math.tan(math.pi/6)
    points = [(128, 66), (170, 184), (128, notch), (86, 184)]
    radius = 4.5 if version == 'v1' else 5.5
    parts = []
    for a, b in zip(points, points[1:] + points[:1]):
        dx, dy = b[0]-a[0], b[1]-a[1]
        length = math.hypot(dx, dy)
        nx, ny = dy/length*radius, -dx/length*radius
        corners = [(a[0]+nx,a[1]+ny), (b[0]+nx,b[1]+ny), (b[0]-nx,b[1]-ny), (a[0]-nx,a[1]-ny)]
        parts.append('M'+' L'.join(xy(p) for p in corners)+' Z')
    for x, y in points:
        parts.append(f'M{num(x+radius)} {num(y)} A{num(radius)} {num(radius)} 0 1 1 {num(x-radius)} {num(y)} A{num(radius)} {num(radius)} 0 1 1 {num(x+radius)} {num(y)} Z')
    return f'<path fill="{fill}" fill-rule="nonzero" d="{" ".join(parts)}"/>'

def gradient(key='blue'):
    return f'<defs><linearGradient id="{key}" x1="0" y1="0" x2="256" y2="256" gradientUnits="userSpaceOnUse"><stop stop-color="#4A81F1"/><stop offset=".48" stop-color="#3263E9"/><stop offset="1" stop-color="#4743DF"/></linearGradient></defs>'

def tile(version, x=0, y=0, size=256, key='blue'):
    return f'<svg x="{x}" y="{y}" width="{size}" height="{size}" viewBox="0 0 256 256">{gradient(key)}<rect width="256" height="256" rx="64" fill="url(#{key})"/>{arrow(version)}</svg>'

def text(x, y, value, size=18, fill='#AEBBD4', anchor='start', weight=400):
    return f'<text x="{x}" y="{y}" font-family="Segoe UI,Arial,sans-serif" font-size="{size}" text-anchor="{anchor}" font-weight="{weight}" fill="{fill}">{escape(value)}</text>'

def wordmark(x, y, width):
    data = json.loads((ROOT/'wordmark-outline.json').read_text(encoding='utf-8'))
    points, kinds = data['points'], data['types']
    if isinstance(points[0], (int,float)):
        points = list(zip(points[::2], points[1::2]))
    parts, i = [], 0
    while i < len(points):
        kind = kinds[i] & 7
        if kind == 0:
            parts.append('M'+xy(points[i]))
        elif kind == 1:
            parts.append('L'+xy(points[i]))
        elif kind == 3:
            parts.append('C'+' '.join(xy(p) for p in points[i:i+3]))
            i += 2
        if kinds[i] & 128:
            parts.append('Z')
        i += 1
    bx, by, bw, bh = data['bounds']
    return f'<g transform="translate({x} {y}) scale({num(width/bw)}) translate({num(-bx)} {num(-by)})"><path fill="{WHITE}" d="{" ".join(parts)}"/></g>'

def build(version):
    (CONCEPTS/f'jalanterus-arrow-{version}.svg').write_text(svg(arrow(version, '#3263E9')), encoding='utf-8')
    (CONCEPTS/f'jalanterus-tile-{version}.svg').write_text(svg(tile(version)), encoding='utf-8')
    body = [f'<rect width="1400" height="700" fill="{NAVY}"/>', text(48,64,f'JalanTerus / arrow concept / {version}',28,WHITE,weight=600)]
    for i, size in enumerate([256,128,64,32,24,16]):
        x = [52,416,666,860,1020,1160][i]
        body += [tile(version,x,154+256-size,size,f'c{i}'), text(x+size/2,464,f'{size}px',18,anchor='middle')]
    body += [f'<g transform="translate(340 570) rotate(180)">{tile(version,0,0,100,"rotated")}</g>', text(100,612,'Rotated 180°',18)]
    body += [f'<g transform="translate(570 500) scale(-1 1)">{tile(version,0,0,100,"mirrored")}</g>', text(620,562,'Mirrored',18)]
    body += [text(850,562,'Blue → indigo / white pointer',18)]
    (CHECKS/f'arrow-visual-checks-{version}.svg').write_text(svg(''.join(body),1400,700), encoding='utf-8')
    if version == 'v2':
        tile_body = gradient('master') + '<rect width="256" height="256" rx="64" fill="url(#master)"/>' + arrow(version)
        master = svg(tile_body).replace('width="256" height="256"', 'width="1024" height="1024"', 1)
        (ROOT/'JalanTerus-app-icon-concept.svg').write_text(master,encoding='utf-8')
        glow = '<defs><radialGradient id="glow"><stop stop-color="#3556C8" stop-opacity=".38"/><stop offset="1" stop-color="#3556C8" stop-opacity="0"/></radialGradient></defs>'
        hero = f'<rect width="1200" height="1080" fill="{NAVY}"/>{glow}<ellipse cx="600" cy="640" rx="420" ry="240" fill="url(#glow)"/>'
        hero += tile(version,368,160,464,'hero')
        hero += wordmark(338,738,524)
        hero += text(600,902,'Navigation logo concept',23,anchor='middle')
        (ROOT/'JalanTerus-logo-concept.svg').write_text(svg(hero,1200,1080),encoding='utf-8')
        page = '<!doctype html><html lang="en"><meta charset="utf-8"><title>JalanTerus logo concept</title><style>body{margin:0;background:#101729;color:white;font:18px Segoe UI,Arial,sans-serif;text-align:center}img{width:min(100%,1000px);height:auto}</style><body><img src="../JalanTerus-logo-concept.svg" alt="JalanTerus blue-indigo navigation logo concept"><p>Concept for approval. Figma has not started.</p></body></html>'
        (CHECKS/'interactive-preview.html').write_text(page,encoding='utf-8')
    print(f'Built reference-led {version} arrow concept.')

if __name__ == '__main__':
    build(sys.argv[1] if len(sys.argv)>1 else 'v1')
