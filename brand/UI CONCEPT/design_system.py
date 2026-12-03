"""Offline, editable SVG concept drawing system for jalanTerus. Not application code."""
from pathlib import Path
from html import escape
from PIL import ImageFont
import math

ROOT=Path(__file__).resolve().parent
BRAND=ROOT.parent
PRIMARY='#087A68'; MINT='#A9E5D5'; INK='#142E2B'; MUTED='#58706A'
BG='#F5F8F6'; CARD='#FFFFFF'; LINE='#DCE7E1'; PALE='#EAF5F0'
RED='#B9363E'; REDLIGHT='#FBECEF'; AMBER='#8B5A14'; AMBERLIGHT='#FFF4DA'
FONT='Segoe UI,Arial,sans-serif'
TEXT_CHECKS=[]
MAP_COUNTER=0

def rect(x,y,w,h,fill=CARD,r=20,stroke=None):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}"'+(f' stroke="{stroke}"' if stroke else '')+'/>'
def line(x1,y1,x2,y2,c=LINE,sw=1):return f'<path d="M{x1} {y1} L{x2} {y2}" fill="none" stroke="{c}" stroke-width="{sw}"/>'
def path(d,c=PRIMARY,sw=2,fill='none',extra=''):return f'<path d="{d}" fill="{fill}" stroke="{c}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round" {extra}/>'
def circle(x,y,r,c):return f'<circle cx="{x}" cy="{y}" r="{r}" fill="{c}"/>'
def measure(s,size,weight=400):
    f=ImageFont.truetype('C:/Windows/Fonts/segoeuib.ttf' if weight>=600 else 'C:/Windows/Fonts/segoeui.ttf',size)
    return f.getlength(s)
def wrap(s,size,width,weight=400):
    out=[];cur=''
    for word in s.split():
        trial=(cur+' '+word).strip()
        if cur and measure(trial,size,weight)>width:out.append(cur);cur=word
        else:cur=trial
    if cur:out.append(cur)
    return out
def tx(x,y,s,size=16,c=INK,weight=400,w=None,lh=None,anchor='start'):
    lines=wrap(s,size,w,weight) if w else str(s).split('\n')
    parts=[]
    for n,t in enumerate(lines):
        yy=y+n*(lh or size*1.38)
        parts.append(f'<text x="{x}" y="{yy}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" fill="{c}" text-anchor="{anchor}">{escape(t)}</text>')
        TEXT_CHECKS.append(dict(text=t,x=x,y=yy,width=round(measure(t,size,weight),2),size=size,anchor=anchor))
    return ''.join(parts)

ICONS={
 'back':'M15 5 L8 12 L15 19 M8 12 H21',
 'next':'M9 5 L16 12 L9 19',
 'search':'M16 16 L21 21 M18 10 A8 8 0 1 1 2 10 A8 8 0 1 1 18 10',
 'map':'M3 5 L9 2 L15 5 L21 2 V19 L15 22 L9 19 L3 22 Z M9 2 V19 M15 5 V22',
 'users':'M9 12 A4 4 0 1 0 9 4 A4 4 0 1 0 9 12 M2 21 V19 Q2 15 9 15 Q16 15 16 19 V21 M17 4 Q22 7 17 11 M19 15 Q23 16 23 21',
 'spark':'M12 2 L15 9 L22 12 L15 15 L12 22 L9 15 L2 12 L9 9 Z',
 'more':'M4 12 H5 M11 12 H12 M18 12 H19',
 'check':'M5 12 L10 17 L20 6',
 'close':'M6 6 L18 18 M18 6 L6 18',
 'pin':'M12 22 Q3 13 3 9 A9 9 0 1 1 21 9 Q21 13 12 22 Z M15 9 A3 3 0 1 1 9 9 A3 3 0 1 1 15 9',
 'location':'M12 2 V5 M12 19 V22 M2 12 H5 M19 12 H22 M19 12 A7 7 0 1 1 5 12 A7 7 0 1 1 19 12',
 'mic':'M9 5 A3 3 0 0 1 15 5 V12 A3 3 0 0 1 9 12 Z M5 11 V12 A7 7 0 0 0 19 12 V11 M12 19 V22 M8 22 H16',
 'mute':'M9 5 A3 3 0 0 1 15 5 V12 M5 11 V12 Q5 19 12 19 Q16 19 18 16 M12 19 V22 M8 22 H16 M3 3 L21 21',
 'music':'M9 18 V5 L20 3 V16 M9 18 Q9 22 5 22 Q1 22 2 19 Q3 16 9 18 M20 16 Q20 20 16 20 Q12 20 13 17 Q14 14 20 16',
 'volume':'M3 9 H7 L12 5 V19 L7 15 H3 Z M16 8 Q21 12 16 16',
 'play':'M7 4 L21 12 L7 20 Z',
 'pause':'M7 5 V19 M17 5 V19',
 'skip':'M5 4 L17 12 L5 20 Z M20 4 V20',
 'clock':'M21 12 A9 9 0 1 1 3 12 A9 9 0 1 1 21 12 M12 6 V12 L16 14',
 'lock':'M6 10 V7 A6 6 0 0 1 18 7 V10 M4 10 H20 V22 H4 Z M12 15 V18',
 'alert':'M12 3 L23 22 H1 Z M12 9 V14 M12 18 V18.1',
 'shield':'M12 2 L21 6 V12 Q21 19 12 23 Q3 19 3 12 V6 Z M8 12 L11 15 L17 9',
 'stop':'M5 5 H19 V19 H5 Z',
 'turn':'M19 20 V13 Q19 8 14 8 H5 M10 3 L5 8 L10 13',
 'car':'M4 11 L6 5 H18 L20 11 M3 11 H21 V19 H3 Z M6 19 V22 M18 19 V22 M6 14 H7 M17 14 H18',
 'bike':'M9 17 A5 5 0 1 1 -1 17 A5 5 0 1 1 9 17 M25 17 A5 5 0 1 1 15 17 A5 5 0 1 1 25 17 M4 17 L10 7 L20 17 H4 M10 7 H17 M17 7 L20 17',
 'swap':'M3 6 H20 L16 2 M20 6 L16 10 M21 18 H4 L8 14 M4 18 L8 22',
 'refresh':'M20 8 A9 9 0 1 0 20 17 M20 2 V8 H14',
 'send':'M3 3 L22 12 L3 21 L7 12 Z M7 12 H22',
 'plus':'M12 4 V20 M4 12 H20',
 'edit':'M4 16 L16 4 L21 9 L9 21 H4 Z',
 'headphones':'M3 15 V12 A9 9 0 0 1 21 12 V15 M3 13 H7 V22 H3 Z M17 13 H21 V22 H17 Z',
 'external':'M14 3 H22 V11 M22 3 L11 14 M10 4 H3 V21 H20 V14',
 'text':'M3 4 H21 M12 4 V21 M8 21 H16',
 'route':'M5 4 V13 Q5 18 11 18 H19 M15 14 L19 18 L15 22',
 'settings':'M4 6 H20 M4 12 H20 M4 18 H20 M8 3 V9 M16 9 V15 M10 15 V21',
 'signal':'M3 20 V17 M9 20 V12 M15 20 V7 M21 20 V2',
 'drag':'M8 5 H8.1 M16 5 H16.1 M8 12 H8.1 M16 12 H16.1 M8 19 H8.1 M16 19 H16.1',
}
def icon(name,x,y,size=24,c=INK,sw=1.8):
    return f'<g transform="translate({x} {y}) scale({size/24})">'+path(ICONS.get(name,ICONS['more']),c,sw)+'</g>'
def logo(x,y,size=48,tile_bg=True):
    b=rect(0,0,256,256,PRIMARY,58) if tile_bg else ''
    b+='<path fill="#FFFFFF" d="M148 40 L52 206.28 L128 162.40 Z"/><path fill="#A9E5D5" d="M148 40 L128 162.40 L204 206.28 Z"/>'
    return f'<svg x="{x}" y="{y}" width="{size}" height="{size}" viewBox="0 0 256 256">{b}</svg>'
def btn(y,label,style='primary',x=20,w=350,icon_name=None,h=54):
    fills={'primary':PRIMARY,'secondary':PALE,'outline':CARD,'danger':RED,'danger-outline':CARD,'dark':MINT}
    fg= CARD if style in ('primary','danger') else RED if style=='danger-outline' else INK if style=='dark' else PRIMARY
    b=rect(x,y,w,h,fills[style],16,LINE if style in ('outline','danger-outline') else None)
    size=16 if measure(label,18,600)>w-36 else 18
    if icon_name:
        b+=icon(icon_name,x+18,y+(h-22)/2,22,fg)
        b+=tx(x+w/2+10,y+h/2+6,label,size,fg,600,anchor='middle')
    else:b+=tx(x+w/2,y+h/2+6,label,size,fg,600,anchor='middle')
    return b
def pill(x,y,label,kind='teal'):
    bg,fg={'teal':(PALE,PRIMARY),'amber':(AMBERLIGHT,AMBER),'red':(REDLIGHT,RED),'neutral':('#EDF1EE',MUTED),'dark':('#214A41',MINT)}[kind]
    w=measure(label,13,600)+24
    return rect(x,y,w,28,bg,14)+tx(x+12,y+19,label,13,fg,600)
def note(y,title,body,kind='teal',x=20,w=350):
    bg,fg={'teal':(PALE,PRIMARY),'amber':(AMBERLIGHT,AMBER),'red':(REDLIGHT,RED)}[kind]
    return rect(x,y,w,86,bg,16)+icon('alert' if kind!='teal' else 'shield',x+14,y+17,22,fg)+tx(x+46,y+28,title,16,fg,600)+tx(x+46,y+51,body,14,fg,w=w-64,lh=20)
def avatar(x,y,name,fill=PALE,size=40):
    return circle(x+size/2,y+size/2,size/2,fill)+tx(x+size/2,y+size*.66,name[:1],size*.4,PRIMARY,700,anchor='middle')
def header(title,subtitle=None,back=True,role=None,dark=False):
    fg='#FFFFFF' if dark else INK
    p=icon('back',20,48,24,fg) if back else logo(20,42,40)
    xx=62 if back else 72
    p+=tx(xx,68,title,23,fg,700)
    if subtitle:p+=tx(xx,92,subtitle,13,MINT if dark else MUTED)
    if role:p+=pill(302,46,role,'dark' if dark else 'teal')
    return p
def status(dark=False):
    fg='#FFFFFF' if dark else INK
    return tx(24,22,'9:41',13,fg,600)+icon('signal',301,8,15,fg)+path('M327 13 Q335 5 343 13 M330 16 Q335 11 340 16',fg,1.5)+rect(352,8,20,11,'none',3,fg)+rect(354,10,14,7,fg,1)
def tabs(selected='Map'):
    p=rect(0,758,390,70,CARD,0)+line(0,758,390,758)
    for i,(name,ic) in enumerate([('Map','map'),('Convoy','users'),('Assistant','spark'),('More','more')]):
        xx=48+98*i;c=PRIMARY if selected==name else MUTED
        if selected==name:p+=rect(xx-27,765,54,28,PALE,14)
        p+=icon(ic,xx-11,768,22,c)+tx(xx,814,name,12,c,600 if selected==name else 400,anchor='middle')
    return p
def screen(body,dark=False):
    bg='#102B2A' if dark else BG
    return rect(0,0,390,844,bg,0)+status(dark)+body+rect(147,834,96,4,'#9BAFA7' if dark else '#B7C7C1',2)
def map_art(y=110,h=470,members=False,dark=False):
    global MAP_COUNTER
    MAP_COUNTER+=1
    clip=f'map-area-{MAP_COUNTER}'
    base='#173A34' if dark else '#E8EFE8'; road='#294D44' if dark else '#FFFFFF'
    p=f'<defs><clipPath id="{clip}"><rect y="{y}" width="390" height="{h}"/></clipPath></defs><g clip-path="url(#{clip})">'+rect(0,y,390,h,base,0)
    for xx,yy,ww,hh in [(20,30,86,70),(134,40,75,98),(236,20,130,58),(260,130,96,88),(18,183,95,75),(180,260,125,80),(22,350,80,98)]:
        if yy+hh<h:p+=rect(xx,y+yy,ww,hh,'#21483E' if dark else '#D5E6D2',18)
    for d in [f'M-20 {y+105} L410 {y+105}',f'M-20 {y+225} L410 {y+225}',f'M-20 {y+350} L410 {y+350}',f'M118 {y-20} L118 {y+h+20}',f'M238 {y-20} L238 {y+h+20}',f'M330 {y-20} L330 {y+h+20}',f'M-40 {y+h-30} Q130 {y+140} 420 {y+180}']:
        p+=path(d,road,11)
    p+=path(f'M-40 {y+165} Q90 {y+115} 158 {y+175} T440 {y+280}','#254E52' if dark else '#CAE5E9',18)
    p+=tx(19,y+57,'KAMPUNG BARU',10,'#6B897D' if not dark else '#91A99D',600)+tx(250,y+174,'KLCC PARK',10,'#6B897D' if not dark else '#91A99D',600)
    me=min(310,h-50)
    bend=min(225,h-90)
    p+=path(f'M194 {y+me} L194 {y+bend} Q194 {y+bend-25} 222 {y+bend-25} H290 V{y+105}', '#74D8BB' if dark else PRIMARY,7)
    p+=circle(290,y+105,10,CARD)+circle(290,y+105,5,PRIMARY)
    p+=circle(194,y+me,25,'#FFFFFF')
    # White arrow on a dark circular field, using the approved folded planes.
    p+=circle(194,y+me,21,PRIMARY)+logo(177,y+me-17,34,False)
    if members:
        for xx,yy,n,c in [(120,200,'F',AMBER),(290,135,'A',PRIMARY),(250,325,'N',PRIMARY)]:
            if yy+20<h:
                p+=path(f'M{xx-6} {y+yy-20} L{xx} {y+yy-30} L{xx+6} {y+yy-20}',c,0,c)
                p+=circle(xx,y+yy,21,CARD)+circle(xx,y+yy,17,c)+tx(xx,y+yy+6,n,15,CARD,700,anchor='middle')
    return p+'</g>'
def member_row(y,name,sub,tag=None,stale=False):
    p=avatar(34,y+14,name)+tx(88,y+33,name,17,weight=600)+tx(88,y+57,sub,13,MUTED)
    if tag:p+=pill(272,y+18,tag,'amber' if stale else 'teal')
    return p
def toggle(x,y,on=True):
    return rect(x,y,46,28,PRIMARY if on else '#B6C6C0',14)+circle(x+(32 if on else 14),y+14,10,CARD)
def qr(x,y,size=168):
    # Schematic only: explicitly documented outside the product mockup.
    n=25;u=size/n;p=rect(x-12,y-12,size+24,size+24,CARD,16)
    def finder(a,b):
        return rect(x+a*u,y+b*u,7*u,7*u,INK,0)+rect(x+(a+1)*u,y+(b+1)*u,5*u,5*u,CARD,0)+rect(x+(a+2)*u,y+(b+2)*u,3*u,3*u,INK,0)
    for yy in range(n):
        for xx in range(n):
            if (xx<8 and yy<8) or (xx>16 and yy<8) or (xx<8 and yy>16):continue
            if ((xx*7+yy*11+xx*yy)%5)<2:p+=rect(x+xx*u,y+yy*u,u,u,INK,0)
    return p+finder(0,0)+finder(18,0)+finder(0,18)

def svg(body,w=390,h=844,title='jalanTerus UI concept'):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" role="img" aria-label="{escape(title)}"><title>{escape(title)}</title>{body}</svg>'
