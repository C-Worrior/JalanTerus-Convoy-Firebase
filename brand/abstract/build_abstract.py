"""Minimal abstract jalanTerus concept checkpoint. Original geometric vectors."""
from pathlib import Path
from html import escape
import json
import math
import sys

ROOT=Path(__file__).resolve().parent
BRAND=ROOT.parent
FONT='Segoe UI,Arial,sans-serif'
INK='#172C35'
MUTED='#65757B'

OPTIONS=[
    dict(key='a-open-bearing',name='Open Bearing',colour='#2855D9',light='#EAF0FF',
         line1='A clear heading, with room to join.',line2='One clean opening makes the pointer distinctive.',
         note='Open geometric outline; no internal route detail.'),
    dict(key='b-shared-heading',name='Shared Heading',colour='#087A68',light='#E6F3EC',
         line1='Separate journeys. One shared direction.',line2='Two flat planes meet in a single forward heading.',
         note='Two simple planes; one direction.'),
    dict(key='c-waymark',name='Waymark',colour='#C75632',light='#FFF0E8',
         line1='Direction held within one shared space.',line2='The arrow is revealed through negative space.',
         note='A compact frame; a clear arrow-shaped opening.'),
]

def svg(body,w=256,h=256,title='jalanTerus abstract logo concept'):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="{escape(title)}"><title>{escape(title)}</title>{body}</svg>\n'

def shape(index,version,fill):
    if index==0:
        # A simple open navigation outline with flat, deliberately cut terminals.
        if version=='v1':
            d='M50 210 L128 34 L206 210 L128 166 L106 178 L114 156 L128 148 L168 170 L128 80 L84 180 L70 194 Z'
        else:
            d='M50 211.03 L128 34 L206 211.03 L128 166 L100 182.17 L110 154.39 L128 144 L164 164.78 L128 82 L84 182 L68 193.03 Z'
        return f'<path fill="{fill}" d="{d}"/>'
    if index==1:
        # Two triangular planes form one asymmetric, forward-leaning pointer.
        apex='144 40' if version=='v1' else '148 40'
        notch='126 164' if version=='v1' else '128 162.40'
        left='50 210' if version=='v1' else '52 206.28'
        right='204 210' if version=='v1' else '204 206.28'
        # A relative value change implies a fold while the silhouette remains simple.
        second='#40977F' if fill==OPTIONS[1]['colour'] else '#A9E5D5' if fill=='#FFFFFF' else fill
        return f'<path fill="{fill}" d="M{apex} L{left} L{notch} Z"/><path fill="{second}" d="M{apex} L{notch} L{right} Z"/>'
    # A real transparent arrow opening inside one compact solid frame.
    # The outer silhouette is a gently chamfered octagon, not a second app tile.
    cut='M128 66 L180 184 L128 156 L76 184 Z' if version=='v1' else 'M128 60 L184 188 L128 155.67 L72 188 Z'
    outer='M84 40 H172 L216 84 V172 L172 216 H84 L40 172 V84 Z' if version=='v1' else 'M40 40 H180 L216 76 V216 H76 L40 180 Z'
    return f'<path fill="{fill}" fill-rule="evenodd" d="{outer} {cut}"/>'

def symbol(index,version,x=0,y=0,size=256,fill=None):
    return f'<svg x="{x:g}" y="{y:g}" width="{size:g}" height="{size:g}" viewBox="0 0 256 256">{shape(index,version,fill or OPTIONS[index]["colour"])}</svg>'

def tile(index,version,x=0,y=0,size=256):
    c=OPTIONS[index]['colour']
    # Flat colour keeps attention on form and small-size clarity.
    return f'<svg x="{x:g}" y="{y:g}" width="{size:g}" height="{size:g}" viewBox="0 0 256 256"><rect width="256" height="256" rx="58" fill="{c}"/>{shape(index,version,"#FFFFFF")}</svg>'

def text(x,y,value,size=18,fill=INK,weight=400,extra=''):
    return f'<text x="{x:g}" y="{y:g}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{fill}" {extra}>{escape(value)}</text>'

def wordmark(x,y,width,fill=INK):
    data=json.loads((ROOT/'wordmark-outline.json').read_text(encoding='utf-8'))
    pts,kinds=data['points'],data['types']
    if isinstance(pts[0],(int,float)):pts=list(zip(pts[::2],pts[1::2]))
    xy=lambda p:f'{p[0]:.2f} {p[1]:.2f}'
    chunks=[]
    i=0
    while i<len(pts):
        k=kinds[i]&7
        if k==0:chunks.append('M'+xy(pts[i]))
        elif k==1:chunks.append('L'+xy(pts[i]))
        elif k==3:
            chunks.append('C'+' '.join(xy(p) for p in pts[i:i+3]))
            i+=2
        if kinds[i]&128:chunks.append('Z')
        i+=1
    bx,by,bw,bh=data['bounds']
    return f'<g transform="translate({x:g} {y:g}) scale({width/bw:.6f}) translate({-bx:g} {-by:g})"><path fill="{fill}" d="{" ".join(chunks)}"/></g>'

def overview(version):
    p=['<rect width="1800" height="1170" fill="#F6F5F1"/>',wordmark(64,52,340)]
    p += [text(64,154,'Minimal abstract navigation marks',24,MUTED),text(1736,90,'CONCEPT REVIEW',13,MUTED,600,'text-anchor="end" letter-spacing="2"')]
    for i,s in enumerate(OPTIONS):
        x=64+568*i
        p += [f'<rect x="{x}" y="204" width="536" height="868" rx="20" fill="#FFFFFF"/>',text(x+32,250,chr(65+i),21,s['colour'],700)]
        p += [f'<rect x="{x+52}" y="278" width="432" height="338" rx="12" fill="{s["light"]}"/>',symbol(i,version,x+108,287,320)]
        p += [wordmark(x+116,646,304),text(x+32,758,s['name'],27,INK,700)]
        p += [text(x+32,804,s['line1'],18,MUTED),text(x+32,834,s['line2'],16,MUTED)]
        p += [f'<path d="M{x+32} 866 H{x+504}" stroke="#DFE5E6"/>']
        for j,size in enumerate([64,32,16]):
            xx=x+34+j*111
            p += [symbol(i,version,xx,908+64-size,size),text(xx+size/2,1008,f'{size}px',12,MUTED,extra='text-anchor="middle"')]
        p += [tile(i,version,x+400,901,84),text(x+442,1008,'app preview',12,MUTED,extra='text-anchor="middle"')]
    p += [text(64,1130,'jalanTerus / continuity, coordination and shared movement',18,MUTED)]
    (BRAND/f'jalanTerus-abstract-concepts-{version}.svg').write_text(svg(''.join(p),1800,1170),encoding='utf-8')

def checks(version):
    p=['<rect width="1800" height="920" fill="#F4F3EF"/>',text(48,58,f'jalanTerus / abstract shape review / {version}',28,weight=700)]
    for i,s in enumerate(OPTIONS):
        x=48+580*i
        p += [text(x,110,s['name'],23,weight=700),symbol(i,version,x+120,140,270)]
        p += [f'<rect x="{x}" y="440" width="530" height="180" rx="16" fill="{s["colour"]}"/>',symbol(i,version,x+12,456,150,'#FFFFFF')]
        p += [f'<g transform="translate({x+344} 456) scale(-1 1)">{symbol(i,version,0,0,150,"#FFFFFF")}</g>',f'<g transform="translate({x+520} 606) rotate(180)">{symbol(i,version,0,0,150,"#FFFFFF")}</g>']
        p += [text(x+24,653,'Reverse colour',14),text(x+218,653,'Mirror',14),text(x+397,653,'Rotate',14)]
        for j,size in enumerate([64,32,24,16]):
            xx=x+24+j*128
            p += [tile(i,version,xx,704+64-size,size),text(xx+size/2,808,f'{size}px',14,MUTED,extra='text-anchor="middle"')]
        p += [text(x+12,872,s['note'],16,MUTED)]
    (ROOT/f'visual-checks-{version}.svg').write_text(svg(''.join(p),1800,920),encoding='utf-8')

def build(version):
    for i,s in enumerate(OPTIONS):
        (ROOT/f'{s["key"]}-symbol-{version}.svg').write_text(svg(shape(i,version,s['colour']),title='jalanTerus '+s['name']),encoding='utf-8')
        (ROOT/f'{s["key"]}-tile-{version}.svg').write_text(svg(tile(i,version),title='jalanTerus '+s['name']+' app concept'),encoding='utf-8')
    overview(version)
    checks(version)
    print(f'Built three minimal abstract {version} concepts.')

if __name__=='__main__':build(sys.argv[1] if len(sys.argv)>1 else 'v1')
