"""Compose original JalanTerus icon studies for the user's concept checkpoint."""
from pathlib import Path
from html import escape
import json
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
BRAND = ROOT.parent
FONT = 'Segoe UI,Arial,sans-serif'
INK = '#14233B'
MUTED = '#5D6D82'

def text(x, y, value, size=18, fill=INK, weight=400, extra=''):
    return f'<text x="{x:g}" y="{y:g}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{fill}" {extra}>{escape(value)}</text>'

def document(body, width, height, title):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}" role="img" aria-label="{escape(title)}"><title>{escape(title)}</title>{body}</svg>\n'

def embed(path, key, x, y, width, height=None, mono=None):
    raw = Path(path).read_text(encoding='utf-8')
    raw = re.sub(r'<\?xml[^>]*\?>|<!DOCTYPE[^>]*>', '', raw, flags=re.I)
    raw = re.sub(r'\bid="([^"]+)"', lambda m:f'id="{key}-{m.group(1)}"', raw)
    raw = re.sub(r'url\(#([^)]+)\)', lambda m:f'url(#{key}-{m.group(1)})', raw)
    raw = re.sub(r'(href|xlink:href)="#([^"]+)"', lambda m:f'{m.group(1)}="#{key}-{m.group(2)}"', raw)
    if mono:
        raw = re.sub(r'(fill|stroke)="(?!none|transparent|url)[^"]+"', lambda m:f'{m.group(1)}="{mono}"', raw)
    match = re.search(r'<svg\b[^>]*>', raw)
    tag = match.group(0)
    new = re.sub(r'\s(width|height|x|y|preserveAspectRatio)\s*=\s*"[^"]*"','',tag)
    new = new[:-1].rstrip('/') + f' x="{x:g}" y="{y:g}" width="{width:g}" height="{height or width:g}" preserveAspectRatio="xMidYMid meet">'
    return raw.replace(tag,new,1)

def wordmark(x, y, width, fill=INK):
    data=json.loads((BRAND/'wordmark-outline.json').read_text(encoding='utf-8'))
    points, kinds=data['points'],data['types']
    if isinstance(points[0],(int,float)):
        points=list(zip(points[::2],points[1::2]))
    coord=lambda p:f'{p[0]:.2f} {p[1]:.2f}'
    chunks=[]
    i=0
    while i<len(points):
        kind=kinds[i]&7
        if kind==0: chunks.append('M'+coord(points[i]))
        elif kind==1: chunks.append('L'+coord(points[i]))
        elif kind==3:
            chunks.append('C'+' '.join(coord(p) for p in points[i:i+3]))
            i+=2
        if kinds[i]&128:chunks.append('Z')
        i+=1
    bx,by,bw,bh=data['bounds']
    return f'<g transform="translate({x:g} {y:g}) scale({width/bw:.5f}) translate({-bx:g} {-by:g})"><path fill="{fill}" d="{" ".join(chunks)}"/></g>'

def overview(spec):
    p=['<rect width="1800" height="1160" fill="#0E192D"/>']
    p += [wordmark(64,52,350,'#FFFFFF'),text(64,155,'Three new navigation icon concepts',24,'#BCC9DB')]
    p += [text(1736,94,'JALANTERUS / CONCEPT REVIEW',14,'#95A8C4',600,'text-anchor="end" letter-spacing="1.5"')]
    for i,s in enumerate(spec):
        x=64+i*568
        p += [f'<rect x="{x}" y="202" width="536" height="862" rx="30" fill="#F3F5F9"/>']
        p += [text(x+30,250,chr(65+i),22,INK,700)]
        if s.get('recommended'):
            p += [f'<rect x="{x+342}" y="225" width="162" height="32" rx="16" fill="#D8EDE9"/>',text(x+423,247,'RECOMMENDED',12,'#075F57',700,'text-anchor="middle" letter-spacing="1"')]
        p += [embed(s['tile'],f'hero{i}',x+108,286,320)]
        p += [text(x+32,674,s['name'],30,INK,700),text(x+32,717,s['line1'],19,MUTED),text(x+32,746,s.get('line2',''),19,MUTED)]
        p += [f'<path d="M{x+32} 789 H{x+504}" stroke="#D8DFE8"/>',text(x+32,825,'APP ICON SIZES',12,MUTED,600,'letter-spacing="1.5"')]
        for j,size in enumerate([64,32,24,16]):
            xx=x+40+j*126
            p += [embed(s['tile'],f'small{i}-{j}',xx,864+64-size,size),text(xx+size/2,964,f'{size}px',13,MUTED,extra='text-anchor="middle"')]
        p += [text(x+32,1020,s['palette'],14,MUTED)]
    p += [text(64,1121,'Choose the shape and colours you want to develop.',19,'#D5E0EF')]
    (BRAND/'JalanTerus-creative-icons.svg').write_text(document(''.join(p),1800,1160,'JalanTerus original navigation icon concepts'),encoding='utf-8')

def checks(spec):
    p=['<rect width="1800" height="1050" fill="#EDF1F7"/>',text(48,66,'JalanTerus / shape and scale review',28,weight=700)]
    for i,s in enumerate(spec):
        x=48+i*580
        p += [text(x,118,s['name'],23,weight=700),embed(s['symbol'],f'large{i}',x+100,160,300,mono='#17324D')]
        p += [f'<rect x="{x}" y="492" width="530" height="188" rx="24" fill="#102640"/>']
        p += [embed(s['symbol'],f'reverse{i}',x+12,510,150,mono='#A9DCFF')]
        p += [f'<g transform="translate({x+346} 510) scale(-1 1)">{embed(s["symbol"],f"mirror{i}",0,0,150,mono="#A9DCFF")}</g>']
        p += [f'<g transform="translate({x+515} 660) rotate(180)">{embed(s["symbol"],f"rotate{i}",0,0,150,mono="#A9DCFF")}</g>']
        p += [text(x+20,718,'Reversed colour',15),text(x+206,718,'Mirrored',15),text(x+374,718,'Rotated',15)]
        for j,size in enumerate([64,32,24,16]):
            xx=x+24+j*128
            p += [embed(s['tile'],f'ctile{i}-{j}',xx,778+64-size,size),text(xx+size/2,884,f'{size}px',15,extra='text-anchor="middle"')]
        p += [text(x+10,951,s.get('risk',''),16,MUTED)]
    (ROOT/'creative-visual-checks.svg').write_text(document(''.join(p),1800,1050,'JalanTerus icon geometry checks'),encoding='utf-8')

if __name__=='__main__':
    spec=json.loads(Path(sys.argv[1]).read_text(encoding='utf-8'))
    overview(spec)
    checks(spec)
    preview='<!doctype html><html lang="en"><meta charset="utf-8"><title>JalanTerus creative icon concepts</title><style>body{margin:0;background:#0e192d;color:white;font:18px Segoe UI,Arial,sans-serif;text-align:center}img{width:min(100%,1600px);height:auto}</style><body><img src="../JalanTerus-creative-icons.svg" alt="Three original coloured navigation icon concepts for JalanTerus"><p>Concept checkpoint: choose A, B or C.</p></body></html>'
    (BRAND/'checks'/'interactive-preview.html').write_text(preview,encoding='utf-8')
    print('Built JalanTerus coloured icon overview and visual checks.')
