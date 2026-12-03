"""Create reviewable UI images, not a runnable or implemented navigation app."""
from design_system import *
import json
import shutil

SCREENS={}
TEXT_CURSOR=0
def save(key,body,title,dark=False):
    global TEXT_CURSOR
    SCREENS[key]=dict(title=title,body=screen(body,dark),dark=dark)
    SCREENS[key]['text_records']=TEXT_CHECKS[TEXT_CURSOR:]
    TEXT_CURSOR=len(TEXT_CHECKS)
def section(y,title,right=None):
    return tx(20,y,title,18,weight=700)+(tx(370,y,right,14,PRIMARY,600,anchor='end') if right else '')
def result_card(y,title,body,kind='teal'):
    return note(y,title,body,kind)

# 00 — Entry context. Google sign-in is required before room/Co-Pilot actions.
p=logo(157,102,76)+tx(195,232,'jalanTerus',34,weight=700,anchor='middle')+tx(195,271,'A shared heading.',21,PRIMARY,600,anchor='middle')
p+=tx(195,309,'Your journey, together.',17,MUTED,anchor='middle')+map_art(357,234)
p+=rect(20,599,350,153,CARD,24)+tx(40,631,'Travel with your people',20,weight=700)+tx(40,660,'Sign in to join a convoy or connect a Co-Pilot.',16,MUTED,w=310)
p+=btn(698,'Continue with Google','primary',x=36,w=318,h=52)+tx(195,789,'Location is requested when you need it.',13,MUTED,anchor='middle')
save('00A',p,'Sign in')
p=header('jalanTerus','A clear way forward.',back=False)+avatar(328,44,'Aina')
p+=tx(20,145,'Where are we',30,weight=700)+tx(20,184,'heading today?',30,weight=700)
p+=rect(20,211,350,58,CARD,18,LINE)+icon('search',38,228,23,MUTED)+tx(75,247,'Search a destination',17,MUTED)
p+=rect(20,293,350,173,PRIMARY,24)+tx(40,329,'GO TOGETHER',12,MINT,700)+tx(40,365,'Start a convoy',26,CARD,700)+tx(40,394,'One destination. Everyone connected.',14,CARD)+logo(287,303,64,False)+btn(414,'Create or join a room','dark',x=36,w=318,h=48)
p+=rect(20,487,168,143,CARD,20,LINE)+icon('route',38,506,27,PRIMARY)+tx(38,567,'Go solo',21,weight=700)+tx(38,599,'Find your own way',13,MUTED)
p+=rect(202,487,168,143,CARD,20,LINE)+icon('users',220,506,27,PRIMARY)+tx(220,567,'Co-Pilot',21,weight=700)+tx(220,599,'Help from a passenger',13,MUTED)
p+=note(656,'Ready when you are','Set up your journey while safely stopped.')+tabs('Map')
save('00B',p,'Journey home')

# 01 — Navigation, shared route and private recovery.
p=map_art(32,580)+rect(20,51,350,92,PRIMARY,22)+icon('turn',38,76,34,CARD)+tx(91,87,'Turn left',24,CARD,700)+tx(91,117,'Jalan Ampang · 300 m',16,CARD)
p+=pill(20,162,'Convoy route · Car')+rect(322,164,48,48,CARD,24)+icon('location',334,176,24,PRIMARY)
p+=rect(0,570,390,270,CARD,28)+rect(171,582,48,4,LINE,2)+tx(20,620,'Taman Tasik Titiwangsa',22,weight=700)+tx(20,650,'12 min',30,PRIMARY,700)+tx(135,648,'2.8 km · 1 planned stop',15,MUTED)
p+=pill(20,670,'Shared destination')+tx(370,690,'8 members',14,MUTED,anchor='end')
for x,label,ic in [(20,'Convoy','users'),(108,'Voice','mic'),(196,'Music','music'),(284,'SOS','alert')]:
    p+=rect(x,718,78,64,REDLIGHT if label=='SOS' else PALE,16)+icon(ic,x+27,727,24,RED if label=='SOS' else PRIMARY)+tx(x+39,771,label,12,RED if label=='SOS' else PRIMARY,600,anchor='middle')
p+=tx(195,811,'Private detour? Open recovery options.',13,MUTED,anchor='middle')
save('01A',p,'Active convoy navigation')
p=header('Recovery options','Your personal navigation')+map_art(111,340)+pill(20,129,'Convoy destination unchanged')
p+=rect(0,427,390,403,CARD,28)+tx(20,472,'Choose how to rejoin',26,weight=700)+tx(20,507,'Your choice affects only your route. The convoy destination stays the same.',16,MUTED,w=350,lh=23)
p+=btn(584,'Return to Convoy Route',icon_name='route')+btn(654,'Use My Own Route','outline',icon_name='swap')
p+=tx(20,753,'The convoy’s shared route stays unchanged.',14,MUTED,w=350)+tx(20,800,'You can review the route before starting.',13,MUTED)
save('01B',p,'Personal recovery choice')

# 02 — Every first join checks proximity, including links and codes.
p=header('Join a convoy','Meet up. Get verified. Go together.')+rect(20,120,350,48,PALE,16)+rect(24,124,169,40,PRIMARY,13)+tx(109,150,'Join room',16,CARD,600,anchor='middle')+tx(279,150,'Create room',16,PRIMARY,600,anchor='middle')
p+=section(210,'Room code')+rect(20,228,350,62,CARD,16,LINE)+tx(39,267,'JT-4821',24,weight=700)+icon('next',330,249,23,MUTED)
p+=section(337,'Nearby rooms','Refresh')+rect(20,356,350,140,CARD,20,LINE)+avatar(36,376,'Amir')+tx(91,396,'Weekend escape',20,weight=700)+tx(91,422,'Hosted by Amir',14,MUTED)+pill(36,450,'Within 100 m')
p+=note(516,'Proximity check passed','First-time members must be within 100 m.')+btn(623,'Request to join',icon_name='users')
p+=tx(20,713,'Verified in this room before?',16,weight=600)+tx(20,744,'Rejoin without another approval',15,PRIMARY,600)+tabs('Convoy')
save('02A',p,'Join room and proximity')
p=header('Weekend escape','Room JT-4821',role='HOST')+rect(20,119,350,78,PRIMARY,20)+tx(38,150,'8 members connected',21,CARD,700)+tx(38,177,'Share your invitation link',15,MINT)+icon('external',332,143,22,CARD)
p+=section(237,'Join requests','2 pending')
for y,n in [(256,'Nadia'),(367,'Daniel')]:
    p+=rect(20,y,350,95,CARD,18,LINE)+avatar(35,y+15,n)+tx(87,y+34,n,18,weight=600)+tx(87,y+60,'Proximity checked',13,MUTED)+btn(y+22,'Approve','primary',x=250,w=104,h=48)
p+=btn(483,'Accept All · 2 requests')+section(583,'Entry settings')+rect(20,604,350,76,CARD,18,LINE)+icon('lock',37,627,24,PRIMARY)+tx(78,633,'Approval required',17,weight=600)+tx(78,657,'For new members',13,MUTED)+icon('next',333,629,21,MUTED)
p+=btn(704,'End room','danger-outline',h=50)+tabs('Convoy')
save('02B',p,'Host membership controls')

# 03 — Live positions, age and stale location text.
p=header('Your convoy','Weekend escape · 8 members')+map_art(110,430,True)+pill(20,126,'Live location sharing')
p+=rect(0,513,390,245,CARD,26)+rect(171,525,48,4,LINE,2)+section(564,'Together on the map','8 members')+member_row(580,'Amir','Host · updated just now','Live')+line(88,654,368,654)+member_row(658,'Faris','Updated 2 min ago','Older',True)+tabs('Convoy')
save('03A',p,'Live convoy map')
p=header('Member location','Weekend escape')+map_art(110,255,True)+rect(20,337,350,123,CARD,22)+avatar(38,358,'Faris',size=48)+tx(103,385,'Faris',23,weight=700)+tx(103,414,'Updated 2 min ago',15,MUTED)
p+=note(481,'Location may be out of date','The marker shows the last shared position.','amber')+btn(588,'Show last position on map','primary',icon_name='location')
p+=rect(20,665,350,108,CARD,18,LINE)+icon('shield',36,684,24,PRIMARY)+tx(77,693,'Shared within this room',17,weight=600)+tx(77,721,'Live locations are available only while you are participating.',14,MUTED,w=271)+tx(20,807,'No location history is shown.',13,MUTED)
save('03B',p,'Last updated member details')

# 04 — Ordinary voting; only tied/inconclusive rounds go to host fallback.
p=header('Route proposal','Weekend escape')+map_art(110,220)+rect(20,302,350,414,CARD,24,LINE)+pill(38,320,'Timed vote · 00:18 left')
p+=tx(38,385,'Add a stop at',24,weight=700)+tx(38,419,'KLCC Park?',26,weight=700)+tx(38,451,'Proposed by Nadia · 8 eligible voters',14,MUTED)
p+=rect(38,477,314,68,PALE,16)+tx(56,505,'2 Accept',18,PRIMARY,700)+tx(205,505,'1 Reject',18,INK,700)+tx(56,529,'5 have not voted yet',13,MUTED)
p+=btn(567,'Accept',x=38,w=149)+btn(567,'Reject','outline',x=203,w=149)+tx(38,655,'Your first vote is final.',14,MUTED)+tx(38,686,'Most valid votes wins.',14,MUTED)+tabs('Convoy')
save('04A',p,'Timed vote')
p=header('Your decision','Weekend escape',role='HOST')+pill(20,119,'Inconclusive vote','amber')+tx(20,190,'The vote is tied.',29,weight=700)
p+=rect(20,218,350,140,CARD,22,LINE)+tx(40,254,'Add KLCC Park',22,weight=700)+tx(40,292,'4 Accept',24,PRIMARY,700)+tx(218,292,'4 Reject',24,INK,700)+tx(40,330,'Current route remains active.',15,MUTED)
p+=note(381,'01:42 to decide','After 2 minutes, the current route is kept.','amber')+btn(489,'Approve change')+btn(559,'Keep current route','outline')
p+=tx(20,660,'Host fallback is available only for a tie or an inconclusive result.',16,MUTED,w=350)+tx(20,754,'An approved update is applied before a new route is shown.',14,MUTED,w=350)
save('04B',p,'Host tie decision')

# 05 — A separate solo session, one passenger and explicit driver approval.
p=header('Invite a Co-Pilot','Solo session · Driver')+pill(20,119,'1 passenger slot available')+tx(20,190,'A little help on the way.',25,weight=700)
p+=tx(20,226,'Ask your passenger to scan this QR code.',16,MUTED,w=350)+rect(20,270,350,324,CARD,24,LINE)+qr(111,302,168)
p+=tx(195,526,'Scan from the passenger phone',15,INK,600,anchor='middle')+tx(195,556,'Single-use invitation',13,MUTED,anchor='middle')+note(619,'You stay in control','Only your approval changes the solo route.')+btn(728,'End Co-Pilot session','outline')
save('05A',p,'Co-Pilot QR invitation')
p=header('Co-Pilot','Solo session · Driver')+map_art(110,282)+pill(20,127,'Faris connected · Passenger')+rect(0,366,390,470,CARD,28)
p+=tx(20,414,'Faris suggests a stop',25,weight=700)+rect(20,438,350,101,PALE,18)+icon('pin',37,465,25,PRIMARY)+tx(80,474,'KLCC Park',21,weight=700)+tx(80,505,'Add to your solo journey',15,MUTED)
p+=tx(20,575,'Your current route stays active until you tap Approve.',17,MUTED,w=350)+btn(637,'Approve stop',h=58)+btn(709,'Decline','outline',h=58)+tx(195,807,'Your tap is required.',14,PRIMARY,600,anchor='middle')
save('05B',p,'Driver approval')

# 06 — Category-first conversation, grounded recommendation and one ordinary vote.
p=header('Destination assistant','Shared with 8 convoy members')+pill(20,118,'AI audio on')+rect(20,164,310,88,CARD,20,LINE)+tx(38,195,'Where would you like to go?',18,weight=600)+tx(38,226,'Choose a category to get started.',14,MUTED)
for x,label in [(20,'Eat'),(101,'Park'),(188,'Coffee'),(288,'Explore')]:
    ww=measure(label,15,600)+30;p+=rect(x,271,ww,44,PRIMARY if label=='Park' else CARD,14,LINE)+tx(x+ww/2,299,label,15,CARD if label=='Park' else PRIMARY,600,anchor='middle')
p+=rect(20,345,310,85,CARD,20,LINE)+tx(38,377,'Any preferred area?',18,weight=600)+tx(38,405,'Tell me what works for your group.',14,MUTED)
p+=rect(67,452,303,85,PRIMARY,20)+tx(85,484,'Somewhere near Kuala Lumpur.',16,CARD,w=265)+tx(85,514,'You · sent to the shared chat',12,MINT)
p+=rect(20,561,310,98,CARD,20,LINE)+tx(38,592,'Got it. A quieter green space?',17,weight=600,w=274)+tx(38,628,'Yes, relaxed',15,PRIMARY,600)
p+=rect(20,685,294,54,CARD,18,LINE)+tx(36,719,'Type a message…',16,MUTED)+icon('send',277,701,22,PRIMARY)+rect(324,685,48,54,PALE,16)+icon('mic',337,700,22,PRIMARY)+tabs('Assistant')
save('06A',p,'Shared AI conversation')
p=header('Suggested destination','Shared with your convoy')+rect(20,120,350,99,PRIMARY,22)+icon('spark',38,139,26,MINT)+tx(80,154,'A park for the group',21,CARD,700)+tx(80,187,'Based on your shared preferences',13,CARD)
p+=rect(20,242,350,211,CARD,22,LINE)+pill(38,260,'Place matched')+tx(38,321,'Taman Tasik',25,weight=700)+tx(38,354,'Titiwangsa',25,weight=700)+tx(38,388,'AI description',12,PRIMARY,600)+tx(38,413,'A green-space option for a relaxed stop.',15,MUTED,w=310)
p+=pill(20,476,'Route vote · 00:21 left')+tx(20,531,'0 Accept · 0 Reject',20,weight=700)+tx(20,559,'8 eligible members · no automatic votes',14,MUTED)+btn(585,"Yes, let's go")+btn(655,'Suggest another place','outline')
p+=tx(20,752,'Place details can change. Check details before setting off.',14,MUTED,w=350)
save('06B',p,'AI recommendation vote')

# 07 — Own-account Spotify fallback, separate host-only controls.
def album(x,y,size):
    return rect(x,y,size,size,PRIMARY,24)+rect(x+size*.15,y+size*.2,size*.21,size*.62,MINT,9)+rect(x+size*.4,y+size*.35,size*.21,size*.47,'#F2C56F',9)+rect(x+size*.65,y+size*.12,size*.21,size*.7,'#4CA58E',9)
p=header('Convoy music','Shared by Amir · Host')+album(91,124,208)+tx(195,372,'Our next chapter',25,weight=700,anchor='middle')+tx(195,401,'Demo track · Sample playlist',14,MUTED,anchor='middle')+pill(70,425,"Playing on host's device")
p+=btn(478,'Open playlist in Spotify',icon_name='external')+section(582,'Your listening choice')+rect(20,604,350,61,CARD,16,LINE)+icon('headphones',36,622,23,PRIMARY)+tx(76,643,'Group playlist',17,weight=600)+icon('check',330,621,23,PRIMARY)
p+=rect(20,679,350,61,CARD,16,LINE)+tx(37,716,'Mute group music',17,weight=600)+toggle(307,695,False)+tx(20,785,'Use my own playlist',16,PRIMARY,600)
save('07A',p,'Member listening choice')
p=header('Sample playlist','Connected to Spotify',role='HOST')+album(20,120,86)+tx(125,153,'Weekend escape',22,weight=700)+tx(125,182,'Only you manage the music.',14,MUTED,w=244)
p+=rect(20,233,350,99,PRIMARY,22)+tx(38,264,'Our next chapter',20,CARD,700)+tx(38,291,'Playing · Demo track',14,MINT)+icon('pause',260,255,36,CARD,3)+icon('skip',320,259,30,CARD,2)
p+=section(381,'Up next','Add track')
for i,(title,sub) in enumerate([('Our next chapter','Playing now'),('Coastline','Demo track'),('Keep going','Demo track')]):
    yy=400+i*95;p+=rect(20,yy,350,80,CARD,18,LINE)+icon('drag',31,yy+27,22,MUTED)+tx(68,yy+32,title,18,weight=600)+tx(68,yy+59,sub,13,MUTED)+icon('close',329,yy+28,23,MUTED)
p+=note(707,'Host controls only','Members choose their own listening option.')
save('07B',p,'Host playlist controls')

# 08 — A continuous group call; microphone never opens automatically.
p=header('Walkie-Talkie','Weekend escape · Group call')+pill(20,119,'4 people in the call')+tx(20,188,'Talk along the way.',26,weight=700)
for yy,n,sub in [(218,'Amir','Speaking'),(306,'Aina','You · microphone muted'),(394,'Faris','Listening'),(482,'Nadia','Listening')]:
    p+=rect(20,yy,350,73,CARD,18,LINE)+avatar(35,yy+15,n)+tx(90,yy+31,n,18,weight=600)+tx(90,yy+56,sub,13,MUTED)
    if sub=='Speaking':
        for j,h in enumerate([12,23,17,28,13]):p+=rect(316+j*6,yy+35-h/2,3,h,PRIMARY,1.5)
    else:p+=icon('mute' if n=='Aina' else 'headphones',326,yy+25,22,MUTED)
p+=btn(590,'Unmute microphone',icon_name='mic')+tx(195,674,'Your microphone is off until you unmute.',14,MUTED,anchor='middle')+btn(713,'Leave call','danger-outline')
save('08A',p,'Group call, joined muted')
p=header('Voice controls','Weekend escape',role='HOST')+rect(20,124,350,81,CARD,20,LINE)+icon('headphones',37,149,24,PRIMARY)+tx(80,157,'Walkie-Talkie',18,weight=600)+tx(80,182,'Enabled for the room',13,MUTED)+toggle(305,148,True)
p+=rect(20,230,350,91,CARD,20,LINE)+icon('mute',37,258,25,AMBER)+tx(80,266,'Mute All',19,weight=700)+tx(80,294,'Member microphones restricted',12,MUTED)+toggle(305,259,True)
p+=note(346,'Mute All is active','Members cannot unmute themselves.','amber')+section(478,'What members see')+rect(20,500,350,99,AMBERLIGHT,18)+icon('lock',36,523,24,AMBER)+tx(78,532,'Muted by host',19,AMBER,700)+tx(78,560,'Speaking access is restricted.',14,AMBER)
p+=tx(20,641,'Voting or AI may temporarily allow speaking. Muted members stay muted until they choose to unmute.',16,MUTED,w=350,lh=24)+btn(750,'Turn off Mute All','outline')
save('08B',p,'Host mute restrictions')

# 09 — Send, respond and sender resolution are intentionally separate states.
p=header('Emergency SOS','Notify your convoy')+rect(20,122,350,113,REDLIGHT,22)+icon('alert',37,145,30,RED)+tx(85,157,'Need help from your group?',21,RED,700,w=262)+tx(85,214,'This does not call emergency services.',14,RED,w=260)
p+=section(282,'What happened?')
for y,label,sel in [(305,'Vehicle issue',True),(374,'Medical help',False),(443,'Other help',False)]:
    p+=rect(20,y,350,55,REDLIGHT if sel else CARD,16,RED if sel else LINE)+tx(38,y+35,label,18,RED if sel else INK,600)+circle(340,y+28,10,RED if sel else LINE)
    if sel:p+=icon('check',332,y+20,16,CARD,2.2)
p+=note(530,'Location ready','Your position will be shared with this room.')+btn(639,'Send SOS to convoy','danger',h=60)+tx(20,742,'You can resolve or cancel your SOS after it is sent.',15,MUTED,w=350)
save('09A',p,'Activate SOS')
p=header('Faris needs help','Weekend escape')+pill(20,117,'ACTIVE SOS','red')+tx(20,184,'Vehicle issue',28,RED,700)+tx(20,214,'Location updated just now',14,MUTED)+map_art(237,215,False)+circle(194,350,20,RED)+icon('alert',181,337,26,CARD)
p+=rect(20,429,350,75,CARD,20,LINE)+tx(38,457,'2 will help · 3 have seen',20,weight=700)+tx(38,484,'This incident stays active.',14,MUTED)+btn(529,'Seen','outline',icon_name='check')+btn(596,'I Will Help',icon_name='users')+btn(663,'Navigate to Member','outline',icon_name='route')
p+=tx(195,767,'Back to map · SOS stays active',14,PRIMARY,600,anchor='middle')
save('09B',p,'Respond to active SOS')
p=header('Your SOS','Weekend escape')+pill(20,119,'ACTIVE SOS','red')+tx(20,192,'Your SOS is active.',25,weight=700,w=350)+tx(20,263,'Vehicle issue · Sent at 9:41',15,MUTED)
p+=rect(20,298,350,179,CARD,22,LINE)+tx(38,334,'People responding',20,weight=700)+member_row(347,'Amir','I Will Help')+member_row(409,'Nadia','Seen')
p+=note(500,'Still active until you end it','Going offline will not close your SOS.','red')+btn(612,'Problem Resolved','primary',h=58)+btn(684,'Cancel SOS','danger-outline',h=54)+tx(20,788,'Your host can end it with confirmation if you cannot.',14,MUTED,w=350)
save('09C',p,'Sender resolution controls')

# 10 — Cross-cutting text-first operation and a proposed simplified driving view.
p=header('Destination assistant','Weekend escape')+note(115,'Microphone is off','Keep going with text and buttons.')+rect(20,227,350,103,CARD,20,LINE)+tx(38,260,'Choose a quieter green space?',19,weight=600,w=313)+tx(38,303,'AI audio muted · transcript shown',14,MUTED)
p+=rect(20,354,350,223,CARD,22,LINE)+tx(38,389,'Route vote',22,weight=700)+tx(38,420,'Taman Tasik Titiwangsa',18,weight=600)+pill(38,441,'00:18 left')+rect(38,487,314,65,PALE,16)+icon('check',53,508,24,PRIMARY)+tx(92,514,'Your vote: Accept',18,PRIMARY,700)+tx(92,539,'Recorded · cannot be changed',12,MUTED)
p+=rect(20,608,350,101,CARD,20,LINE)+tx(38,642,'For the next suggestion',17,weight=600)+pill(38,660,'Another area next time')+rect(20,727,350,58,CARD,18,LINE)+tx(38,764,'Type a message…',16,MUTED)+icon('send',326,745,24,PRIMARY)
save('10A',p,'Text-first participation')
p=header('Driving view','Solo + Co-Pilot',dark=True)+map_art(110,280,False,True)+rect(20,127,350,81,'#173F36',20)+icon('turn',37,149,31,MINT)+tx(87,162,'Turn left in 300 m',23,CARD,700)+tx(87,190,'Jalan Ampang',15,'#C5DED5')
p+=rect(0,366,390,459,'#102B2A',28)+pill(20,387,'Passenger proposal','dark')+tx(20,463,'Add KLCC Park?',30,CARD,700)+tx(20,505,'Faris suggests one stop.',19,'#C5DED5')+tx(20,543,'Your tap decides.',18,MINT,600)+btn(574,'Approve','dark',h=72)+rect(20,662,350,72,'#214A41',16)+tx(195,708,'Decline',22,CARD,600,anchor='middle')
p+=tx(195,791,'Large tap controls · no typing',16,'#C5DED5',anchor='middle')
save('10B',p,'Simplified driver presentation',True)

# Explicit setup concepts complete the solo and room-creation entry points.
p=header('Plan your journey','Solo · Your route')+rect(20,117,350,50,PALE,16)+rect(24,121,170,42,PRIMARY,13)+icon('car',43,131,24,CARD)+tx(120,148,'Car',16,CARD,600,anchor='middle')+icon('bike',213,131,24,PRIMARY)+tx(297,148,'Motorcycle',16,PRIMARY,600,anchor='middle')
p+=rect(20,198,350,223,CARD,22,LINE)
for yy,lab,val,ic in [(234,'FROM','Current location','location'),(301,'STOP 1','KLCC Park','pin'),(368,'DESTINATION','Taman Tasik Titiwangsa','pin')]:
    p+=icon(ic,37,yy-7,23,PRIMARY)+tx(79,yy-5,lab,11,MUTED,600)+tx(79,yy+24,val,17,weight=600)
p+=btn(443,'Add stop','outline',icon_name='plus')+map_art(521,180)+pill(20,536,'Route preview')+btn(729,'Start navigation',h=58)+tx(195,814,'Review your route before setting off.',13,MUTED,anchor='middle')
save('01C',p,'Solo destination and stop planning')
p=header('Create a convoy','Set up while safely stopped')+section(141,'Room name')+rect(20,160,350,58,CARD,16,LINE)+tx(38,197,'Weekend escape',19,weight=600)+icon('edit',330,177,23,MUTED)
p+=section(260,'First destination')+rect(20,278,350,82,CARD,18,LINE)+icon('pin',37,303,23,PRIMARY)+tx(78,312,'Taman Tasik Titiwangsa',18,weight=600)+tx(78,340,'Set by you as host',14,MUTED)
p+=section(401,'Invitation-link access')
for yy,label,selected in [(420,'Approval Required',True),(484,'Anyone with the Link',False),(548,'Link Access Disabled',False)]:
    p+=rect(20,yy,350,52,PALE if selected else CARD,16,PRIMARY if selected else LINE)+tx(38,yy+33,label,17,PRIMARY if selected else INK,600)+circle(339,yy+26,9,PRIMARY if selected else LINE)
    if selected:p+=icon('check',332,yy+19,14,CARD,2)
p+=note(624,'First joins still need proximity','All entry methods require being within 100 m.')+btn(735,'Create room',h=58)
save('02C',p,'Room setup and entry settings')

GROUPS=[
 ('00','Start here','Identity and mode entry',['00A','00B'],['Google sign-in before rooms or Co-Pilot.','Solo, Convoy and Co-Pilot remain distinct.','Setup and search happen while safely stopped.']),
 ('01','Navigation','NAV-01–05',['01A','01B','01C'],['Shared destination, stops and ETA.','Recovery is private; shared route stays intact.','Car and motorcycle support is provider-dependent.']),
 ('02','Convoy room entry and membership','ROOM-01–12',['02A','02B','02C'],['Every first join needs proximity ≤100 m.','Code or link never bypasses this check.','Verified rejoin needs no new approval.','Host offline does not end the room.']),
 ('03','Live locations','LOC-01–03',['03A','03B'],['Names and update age accompany markers.','3–5 s is a connected-condition target.','Stale threshold remains a design decision.']),
 ('04','Proposals and voting','VOTE-01–13',['04A','04B'],['One vote per frozen eligible person.','Default 30 s; setup range 15–120 s.','Only host ends Free Control early.','Retry failed apply without another vote.']),
 ('05','Co-Pilot','CP-01–08',['05A','05B'],['Separate solo session; exactly one passenger.','Fresh single-use QR after leave/removal.','A temporary outage keeps the slot.','Driver approval is an explicit tap.']),
 ('06','AI destination assistant','AI-01–09',['06A','06B'],['Category and preferences precede suggestions.','Place identity must be provider-grounded.','One ordinary vote; no auto-vote.','AI audio is independent of Walkie-Talkie.']),
 ('07','Spotify playlist and music','MUSIC-01–06',['07A','07B'],['Only host edits and controls playback.','Members use their own Spotify account.','Metadata does not prove synchronized audio.','Cross-phone listening remains gated.']),
 ('08','Walkie-Talkie and mute controls','VOICE-01–05',['08A','08B'],['Optional group call, not push-to-talk.','Microphone stays off until explicit unmute.','Mute All restricts member self-unmute.','Vote/AI exceptions never open a mic.']),
 ('09','Emergency SOS','SOS-01–10',['09A','09B','09C'],['Dismiss, respond and navigate do not resolve.','Only sender or host can end an incident.','Host ending another SOS needs confirmation.','Multiple active incidents stay separate.']),
 ('10','Non-voice interaction','UX-01–04',['10A','10B'],['Core tasks work with mic denied or muted.','Text outcomes accompany state and colour.','Driver/host actions use large single taps.','Driving view is a proposed layout, not a new mode.']),
]

def phone(key,x,y,scale=1):
    return f'<g transform="translate({x} {y}) scale({scale})">'+rect(-6,-6,402,856,'#14362F',38)+f'<svg width="390" height="844" viewBox="0 0 390 844"><defs><clipPath id="clip{key}"><rect width="390" height="844" rx="32"/></clipPath></defs><g clip-path="url(#clip{key})">{SCREENS[key]["body"]}</g></svg></g>'

def write_outputs():
    (ROOT/'screens').mkdir(exist_ok=True);(ROOT/'feature-boards').mkdir(exist_ok=True);(ROOT/'assets').mkdir(exist_ok=True)
    for key,s in SCREENS.items():
        (ROOT/'screens'/f'{key}.svg').write_text(svg(s['body'],title=f'jalanTerus {key} — {s["title"]}'),encoding='utf-8')
    for num,title,ids,keys,notes in GROUPS:
        w=1960 if len(keys)==3 else 1560
        b=rect(0,0,w,1180,'#EDF4EF',0)+logo(52,45,48)+tx(119,72,'jalanTerus',26,weight=700)+tx(w-54,70,'UI CONCEPT / FOR REVIEW',13,MUTED,600,anchor='end')
        b+=tx(52,128,f'{num}  {title}',32,weight=700)+tx(52,161,ids+'  ·  Sample content and illustrative maps',15,MUTED)
        for i,key in enumerate(keys):
            xx=60+i*450;b+=phone(key,xx,218)+tx(xx,1100,key+'  '+SCREENS[key]['title'],17,weight=600)
        nx=60+450*len(keys)+16
        b+=rect(nx,213,426,850,CARD,24)+tx(nx+28,258,'Design intent',25,weight=700)
        yy=303
        for note_text in notes:
            b+=circle(nx+32,yy-5,4,PRIMARY)+tx(nx+50,yy,note_text,17,MUTED,w=342,lh=24)
            yy+=24*len(wrap(note_text,17,342))+27
        b+=tx(nx+28,yy+20,'Related states to carry forward',18,weight=700)
        extras={
          '00':'Location denied, sign-in failed and reconnecting retain a clear retry path. Microphone is not requested at startup.',
          '01':'Route loading, no route found and personal/shared ETA distinctions. Provider validation is still required.',
          '02':'Move closer; stale/inaccurate location retry; approval pending; verified Rejoin; host offline; room ended; entry settings and end-room confirmation.',
          '03':'Location denied, offline and reconnecting. Show the actual age rather than inventing a fixed stale cutoff.',
          '04':'Proposal setup; newcomer ineligible; vote recorded; Closing…; clear rejection; Applying; Apply Failed with prior route retained and host Retry.',
          '05':'Occupied slot hides QR; passenger route mirror; driver removes passenger; new scan required; slot retained while reconnecting. QR shown is schematic.',
          '06':'Unverified place cannot become a proposal. Offer manual search when AI is unavailable. Rejection leads to more preferences; approval applies once.',
          '07':'Authorization failure, host offline and unavailable Spotify leave navigation usable. Sample playlist names are fictitious. Fallback needs product acceptance.',
          '08':'Listen-only after mic denial; feature unavailable; temporary speaking permission during voting/AI, followed by restored restrictions. No auto-unmute.',
          '09':'Not sent/retrying while offline; stale activation location; multiple incidents; host confirmation; resolved/cancelled details. Emergency types are illustrative.',
          '10':'Pending, success and error outcomes use text. Large-text layouts reflow. All Co-Pilot approvals stay tap-only; core participation never requires speech.'}
        b+=tx(nx+28,yy+54,extras[num],16,MUTED,w=370,lh=25)
        b+=tx(52,1150,'Concept only · Integration, behavior and accessibility still require implementation testing.',14,MUTED)
        (ROOT/'feature-boards'/f'{num}-{title.replace(" ","-")}.svg').write_text(svg(b,w,1180,title='jalanTerus '+title+' feature concept'),encoding='utf-8')
    # A compact first-look image focused on brand, the map and the decision process.
    b=rect(0,0,1800,1190,'#EAF3ED',0)+rect(0,0,620,1190,'#103F35',0)+logo(66,70,72)+tx(66,205,'jalanTerus',54,CARD,700)
    b+=tx(66,277,'A shared heading.',43,MINT,700)+tx(66,328,'A calmer journey.',43,CARD,700)+tx(66,405,'Option B identity translated into a focused, map-first travel experience.',22,'#C9E2D6',w=454,lh=34)
    b+=pill(66,515,'UI CONCEPT · 01','dark')+tx(66,608,'01  Navigation',21,CARD,600)+tx(66,656,'03  Live convoy awareness',21,CARD,600)+tx(66,704,'04  Clear group decisions',21,CARD,600)
    b+=tx(66,1022,'10 functional areas',27,MINT,700)+tx(66,1063,f'{len(SCREENS)} screen concepts + visual style guide',18,'#C9E2D6')+tx(66,1121,'For review before Figma',16,'#C9E2D6')
    for key,xx,yy,sc in [('01A',692,180,1),('04A',1152,180,1)]:b+=phone(key,xx,yy,sc)
    b+=tx(692,1100,'Shared navigation',20,weight=700)+tx(1152,1100,'One ordinary route vote',20,weight=700)
    (ROOT/'00-UI-CONCEPT-OVERVIEW.svg').write_text(svg(b,1800,1190,'jalanTerus UI concept overview'),encoding='utf-8')
    # All primary screens in one searchable, labelled contact sheet.
    keys=['01A','02A','03A','04A','05B','06A','07A','08A','09B','10B']
    b=rect(0,0,2220,2140,BG,0)+tx(55,75,'jalanTerus / ten functional areas',38,weight=700)+tx(55,115,'Primary screen concepts · See numbered feature boards for supporting states.',19,MUTED)
    for n,key in enumerate(keys):
        xx=58+(n%5)*438;yy=185+(n//5)*965
        b+=phone(key,xx,yy,.92)+tx(xx,yy+825,f'{n+1:02}  '+GROUPS[n+1][1],17,weight=700,w=380)
    (ROOT/'01-ALL-FEATURES.svg').write_text(svg(b,2220,2140,'jalanTerus all ten functional areas'),encoding='utf-8')
    manifest={'status':'Concept for approval; not implemented','displayName':'jalanTerus','approvedLogo':'Option B / Shared Heading','screenCount':len(SCREENS),'groups':[dict(number=n,title=t,requirements=ids,screens=k,notes=no) for n,t,ids,k,no in GROUPS],'screens':{k:dict(title=v['title'],svg=f'screens/{k}.svg',png=f'screens/{k}.png') for k,v in SCREENS.items()}}
    (ROOT/'screen-manifest.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
    shutil.copyfile(BRAND/'abstract'/'b-shared-heading-tile-v2.svg',ROOT/'assets'/'brand-icon.svg')
    tokens=dict(primary=PRIMARY,onPrimary=CARD,mint=MINT,ink=INK,secondary=MUTED,canvas=BG,surface=CARD,outline=LINE,paleTeal=PALE,danger=RED,paleDanger=REDLIGHT,warning=AMBER,paleWarning=AMBERLIGHT,spacing=[4,8,12,16,20,24,32],radius=dict(card=20,small=12,button=16),touchTargetDp=48,driverTouchTargetDp=56,typeScale=[32,28,24,20,18,16,14],platform='Android / Jetpack Compose',previewFont='Segoe UI',implementationFont='Roboto / system sans-serif')
    (ROOT/'design-tokens.json').write_text(json.dumps(tokens,indent=2),encoding='utf-8')
    print(f'Built {len(SCREENS)} screen concepts, {len(GROUPS)} feature boards and overview images.')

if __name__=='__main__':write_outputs()
