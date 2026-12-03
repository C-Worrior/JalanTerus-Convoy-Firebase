from design_system import *

def title(kicker,name,subtitle):
    return rect(0,0,1800,1320,'#EDF4EF',0)+logo(56,44,58)+tx(134,77,'jalanTerus',28,weight=700)+tx(1744,77,kicker,14,MUTED,600,anchor='end')+tx(56,156,name,43,weight=700)+tx(56,202,subtitle,21,MUTED)

b=title('STYLE GUIDE / 01','A shared heading. A consistent system.','Option B · flat teal surfaces · readable type · generous touch targets')
b+=rect(56,248,500,410,PRIMARY,28)+logo(196,276,220,False)+tx(86,552,'Shared Heading',31,CARD,700)+tx(86,595,'Preserve the approved two-plane geometry.',18,CARD,w=420)+tx(86,628,'White + mint on primary teal.',16,MINT)
b+=rect(588,248,1156,410,CARD,28)+tx(620,295,'Colour roles',28,weight=700)
swatches=[('Primary',PRIMARY,'#087A68'),('Mint accent',MINT,'#A9E5D5'),('Ink',INK,'#142E2B'),('Canvas',BG,'#F5F8F6'),('Surface',CARD,'#FFFFFF'),('Outline',LINE,'#DCE7E1'),('Danger',RED,'#B9363E'),('Warning',AMBER,'#8B5A14')]
for i,(name,col,code) in enumerate(swatches):
    xx=620+(i%4)*279;yy=326+(i//4)*151
    b+=rect(xx,yy,239,70,col,14,LINE if col in (CARD,BG) else None)+tx(xx,yy+98,name,18,weight=600)+tx(xx,yy+124,code,15,MUTED)
b+=rect(56,692,794,398,CARD,28)+tx(88,739,'Typography',28,weight=700)+tx(88,784,'Your journey, together.',32,weight=700)+tx(88,825,'Clear actions. Calm information.',24,weight=600)+tx(88,866,'Body text is comfortable at 16–18.',18)+tx(88,900,'Supporting detail stays readable at 14.',14,MUTED)+tx(88,952,'Android: Roboto / system sans-serif.',17,PRIMARY,600)+tx(88,986,'Offline concepts use Segoe UI as a font substitute.',16,MUTED)+tx(88,1031,'Scale text with user settings; reflow instead of clipping.',17,MUTED,w=720)
b+=rect(882,692,862,398,CARD,28)+tx(914,739,'Spacing and shape',28,weight=700)
for i,n in enumerate([4,8,12,16,20,24,32]):
    xx=914+i*112;b+=rect(xx,780,72,n*2,PRIMARY,4)+tx(xx,880,str(n),17,MUTED)
for xx,rr,label in [(914,12,'Small · 12'),(1172,16,'Button · 16'),(1430,20,'Card · 20')]:
    b+=rect(xx,924,226,98,PALE,rr,LINE)+tx(xx+113,982,label,17,PRIMARY,600,anchor='middle')
b+=tx(914,1061,'4-unit spacing rhythm. Keep safe areas separate from spacing.',16,MUTED)
b+=rect(56,1124,1688,138,'#123F35',26)+tx(88,1172,'Readability first',27,CARD,700)+tx(88,1216,'White / primary 5.26:1   ·   Secondary / white 5.33:1   ·   Mint / white 1.41:1: use for decoration, not small text.',19,'#D5E9DF')
(ROOT/'02-STYLE-GUIDE-FOUNDATIONS.svg').write_text(svg(b,1800,1320,'jalanTerus visual foundations'),encoding='utf-8')

b=title('STYLE GUIDE / 02','Make the next action unmistakable.','Text + icon + state · explicit consent · clear host and driver authority')
b+=rect(56,248,804,386,CARD,28)+tx(88,297,'Action hierarchy',28,weight=700)
for j,(label,style) in enumerate([('Approve','primary'),('Keep route','outline'),('Send SOS','danger')]):
    yy=327+j*86;b+=btn(yy,label,style,x=88,w=344,h=56)+tx(463,yy+26,['Primary action','Secondary / retain','Urgent / destructive'][j],18,weight=600)+tx(463,yy+52,['Teal with white label','Outlined, readable label','Red reserved for SOS'][j],15,MUTED)
b+=rect(892,248,852,386,CARD,28)+tx(924,297,'States must say what happened',28,weight=700)
for j,(lab,sub,kind) in enumerate([('Waiting for host','Current route stays active.','amber'),('Vote recorded','Your first vote is final.','teal'),('SOS active','Dismissal does not resolve.','red')]):
    yy=324+j*93;b+=note(yy,lab,sub,kind,x=924,w=788)
b+=rect(56,668,804,526,CARD,28)+tx(88,718,'Large, labelled targets',28,weight=700)
for i,(ic,lab) in enumerate([('mic','Unmute'),('music','Music'),('users','Convoy'),('alert','SOS')]):
    xx=88+i*180;b+=rect(xx,750,144,91,REDLIGHT if lab=='SOS' else PALE,16)+icon(ic,xx+60,766,24,RED if lab=='SOS' else PRIMARY)+tx(xx+72,823,lab,16,RED if lab=='SOS' else PRIMARY,600,anchor='middle')
b+=tx(88,889,'48 dp minimum targets · 56 dp+ for driving actions',20,PRIMARY,700)+tx(88,932,'Every icon needs an accessible action label.',18,MUTED)+tx(88,970,'Colour is always paired with text, shape or an icon.',18,MUTED)+tx(88,1008,'Long text and large fonts wrap or stack.',18,MUTED)+tx(88,1046,'No core action depends on hearing or speaking.',18,MUTED)+tx(88,1106,'Motion: brief, restrained transitions. Respect Reduce Motion.',17,MUTED,w=714)
b+=rect(892,668,852,526,'#102B2A',28)+tx(924,718,'Driver presentation',28,CARD,700)+pill(924,744,'Passenger proposal','dark')+tx(924,823,'Add this stop?',33,CARD,700)+btn(855,'Approve','dark',x=924,w=364,h=72)+rect(1312,855,400,72,'#214A41',16)+tx(1512,901,'Decline',22,CARD,600,anchor='middle')
b+=tx(924,984,'No keyboard. One clear tap.',22,MINT,700)+tx(924,1027,'Approval never comes from a voice command or timer.',18,'#D0E4DB',w=740)+tx(924,1105,'Dark surface is a proposed driving treatment; validate map styling with the navigation provider.',17,'#D0E4DB',w=740,lh=25)
b+=tx(56,1263,'Concept guidance · Static images are not accessibility or device-test certification. See STYLE-GUIDE.html for full rules.',17,MUTED)
(ROOT/'03-STYLE-GUIDE-COMPONENTS.svg').write_text(svg(b,1800,1320,'jalanTerus interaction style guide'),encoding='utf-8')
print('Built two visual style-guide boards.')
