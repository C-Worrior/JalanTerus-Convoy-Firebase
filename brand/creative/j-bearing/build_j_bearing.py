from pathlib import Path
import math
import json

ROOT = Path(__file__).resolve().parent

def header(body, w=256, h=256):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}"><title>JalanTerus J Bearing concept</title>{body}</svg>'

def symbol(version, color='#FFFFFF'):
    expanded = ROOT/'j-bearing-expanded-v2.json'
    if version == 'v2' and expanded.exists():
        data = json.loads(expanded.read_text(encoding='utf-8-sig'))
        pts, types = data['points'], data['types']
        if isinstance(pts[0], (float,int)):
            pts=list(zip(pts[::2],pts[1::2]))
        def xy(p):
            return f'{p[0]:g} {p[1]:g}'
        chunks=[]
        i=0
        while i<len(pts):
            kind=types[i]&7
            if kind==0: chunks.append('M'+xy(pts[i]))
            elif kind==1: chunks.append('L'+xy(pts[i]))
            elif kind==3:
                chunks.append('C'+' '.join(xy(p) for p in pts[i:i+3]))
                i+=2
            if types[i]&128: chunks.append('Z')
            i+=1
        return f'<path fill="{color}" d="{" ".join(chunks)}"/>'
    d = 'M78 178 L128 58 L184 194 L140 174 V178 C140 206 98 199 98 178' if version == 'v1' else 'M68 194 L128 50 L188 194 L146 172 V178 A24 24 0 0 1 98 178 V166'
    width = 16 if version == 'v1' else 18
    return f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>'

def tile(version):
    return '<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#7958EE"/><stop offset="1" stop-color="#4334B7"/></linearGradient></defs><rect width="256" height="256" rx="60" fill="url(#bg)"/>'+symbol(version)

for version in ['v1','v2']:
    (ROOT/f'j-bearing-symbol-{version}.svg').write_text(header(symbol(version)),encoding='utf-8')
    (ROOT/f'j-bearing-tile-{version}.svg').write_text(header(tile(version)),encoding='utf-8')

parts = ['<rect width="1100" height="640" fill="#13152B"/>']
for i, v in enumerate(['v1','v2']):
    x=54+i*530
    parts += [f'<svg x="{x}" y="44" width="320" height="320" viewBox="0 0 256 256">{tile(v)}</svg>']
    for j,size in enumerate([64,32,24,16]):
        parts += [f'<svg x="{x+j*115}" y="{450+64-size}" width="{size}" height="{size}" viewBox="0 0 256 256">{tile(v)}</svg>']
    parts += [f'<text x="{x}" y="570" font-family="Arial" font-size="20" fill="white">{v}</text>']
(ROOT/'j-bearing-review.svg').write_text(header(''.join(parts),1100,640),encoding='utf-8')
