"""Original JalanTerus concept geometry. All generated artwork stays in brand/."""
from pathlib import Path
from html import escape

ROOT = Path(__file__).resolve().parent
OUT = ROOT / 'concepts'
OUT.mkdir(exist_ok=True)

def path(d, fill='#111111', rule=None):
    return f'<path fill="{fill}"' + (f' fill-rule="{rule}"' if rule else '') + f' d="{d}"/>'

def circle(x, y, r, hole=0):
    d = f'M{x-r} {y}a{r} {r} 0 1 0 {2*r} 0a{r} {r} 0 1 0 {-2*r} 0Z'
    if hole:
        d += f'M{x-hole} {y}a{hole} {hole} 0 1 0 {2*hole} 0a{hole} {hole} 0 1 0 {-2*hole} 0Z'
    return path(d, rule='evenodd')

def svg(body, title, width=256):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} 256">'
            f'<title>{escape(title)}</title>{body}</svg>\n')

# Custom geometric lettering: original filled outlines, no installed-font dependency.
LETTERS = {
 'J': (52, 'M6 0H52V48C52 64 42 74 26 74C10 74 0 64 0 49H13C13 57 18 62 26 62C34 62 39 57 39 48V12H6Z'),
 'a': (48, 'M36 22H48V72H36V67C32 71 27 74 21 74C8 74 0 63 0 47C0 32 8 21 21 21C27 21 32 24 36 28ZM13 47C13 57 17 62 24 62C32 62 36 57 36 47C36 38 32 33 24 33C17 33 13 38 13 47Z'),
 'l': (14, 'M1 0H14V72H1Z'),
 'n': (46, 'M0 22H13V28C17 23 22 21 28 21C40 21 46 29 46 42V72H33V44C33 36 30 33 24 33C17 33 13 38 13 46V72H0Z'),
 'T': (56, 'M0 0H56V12H35V72H21V12H0Z'),
 'e': (48, 'M47 50H13C14 59 19 63 27 63C33 63 38 61 42 57L48 66C42 72 35 74 26 74C9 74 0 63 0 48C0 32 9 21 25 21C40 21 48 32 48 47ZM13 40H35C34 34 31 31 25 31C19 31 15 34 13 40Z'),
 'r': (31, 'M0 22H13V30C17 24 22 21 29 21H31V34H27C18 34 13 40 13 49V72H0Z'),
 'u': (46, 'M0 22H13V50C13 58 16 62 22 62C29 62 33 57 33 49V22H46V72H33V66C29 71 24 74 18 74C6 74 0 66 0 53Z'),
 's': (42, 'M39 26L34 36C30 33 26 32 22 32C16 32 13 34 13 37C13 40 17 41 24 43C36 46 42 50 42 59C42 69 34 74 21 74C12 74 5 71 0 67L6 57C11 61 16 63 22 63C27 63 30 62 30 59C30 56 26 55 19 53C7 50 1 46 1 37C1 27 9 21 22 21C29 21 35 23 39 26Z')
}

def wordmark():
    x, pieces = 0, []
    for letter in 'JalanTerus':
        w, d = LETTERS[letter]
        pieces.append(f'<g transform="translate({x} 0)">{path(d, rule="evenodd")}</g>')
        x += w + (7 if letter != 'l' else 9)
    return ''.join(pieces), x-7

def write_concept(key, name, body, version):
    (OUT/f'{key}-symbol-v{version}.svg').write_text(svg(body, f'JalanTerus — {name} concept, revision {version}'), encoding='utf-8')
    wm, width = wordmark()
    # A generous cap-height relationship leaves the mark readable in a horizontal lockup.
    lockup = f'<g transform="translate(4 0)">{body}</g><g transform="translate(286 81) scale(1.15)">{wm}</g>'
    (OUT/f'{key}-lockup-v{version}.svg').write_text(svg(lockup, f'JalanTerus — {name} concept lockup', 286+width*1.15+12), encoding='utf-8')

def build(version=1):
    # A. Shared road joins two equal-height front views, deliberately no racing cues.
    car_a = path('M54 66H104C114 66 120 72 124 82L136 110C144 114 148 122 148 132V170C148 178 142 184 134 184H124V170H48V184H38C28 184 22 178 22 170V132C22 122 26 114 34 110L44 82C48 72 44 66 54 66Z M58 84L48 110H118L108 84Z', rule='evenodd')
    bike_a = circle(198, 77, 19) + path('M182 105H214L224 122H232V138H214L210 154H186L182 138H164V122H172Z M186 150H210V184C210 191 205 196 198 196C191 196 186 191 186 184Z')
    road_a = path('M28 206H220V222H60C42 222 28 216 28 206Z')
    a = car_a+bike_a+road_a

    # B. Different vehicles form one side profile and deliberately share the central wheel.
    car_b = path('M32 94H88C97 94 104 98 111 105L133 127H144V151H20V126C20 120 24 116 30 116L32 94Z M48 108L44 126H112L94 108Z', rule='evenodd')
    wheels_b = circle(44,158,22,10)+circle(132,158,22,10)+circle(220,158,22,10)
    bike_b = path('M124 120H154V132H141L158 149H184L170 122H158V109H183L198 137L207 146H225V160H201L181 177H155L128 150L117 138H110V126H124Z M164 161H179L186 154H157Z', rule='evenodd')
    fork_b = path('M194 89H217V101H207L224 148L211 153L192 101H184V89Z')
    b = car_b+wheels_b+bike_b+fork_b

    # C. The J is a car-bearing road; T doubles as the front of a motorcycle.
    car_c = path('M50 48H98C107 48 112 53 116 62L130 94V152C130 194 108 218 70 218C35 218 14 197 14 165H42C42 182 52 192 70 192C90 192 102 178 102 154V140H36V153H14V111C14 103 18 97 24 94L38 62C42 53 44 48 50 48Z M54 70L44 96H100L90 70Z', rule='evenodd')
    bike_c = circle(194,70,22)+path('M150 111H238V133H207V196C207 205 201 211 193 211C185 211 179 205 179 196V133H150Z M177 104L183 96H203L209 104Z')
    c = car_c+bike_c
    concepts = [('a-roadmates','Roadmates',a),('b-shared-wheel','Shared Wheel',b),('c-jt-convoy','JT Convoy',c)]
    if version >= 2:
        # Pass two: reduce the person-like front view to unmistakable motorcycle parts.
        # One connected fairing, a cut-out headlamp, front tyre and tapered windscreen.
        car = path('M54 66H104C114 66 120 72 124 82L136 110C144 114 148 122 148 132V170C148 178 142 184 134 184H124V170H48V184H38C28 184 22 178 22 170V132C22 122 26 114 34 110L44 82C48 72 48 66 54 66Z M58 84L48 110H118L108 84Z', rule='evenodd')
        bike = path('M186 62H210L218 94H178Z M160 104H174L180 98H216L222 104H236V120H224L216 152H208V184C208 192 204 198 198 198C192 198 188 192 188 184V152H180L172 120H160Z M186 114H210L204 126H192Z', rule='evenodd')
        a = f'<g transform="translate(0 -12)">{car}{bike}{road_a}</g>'

        # A single portal contains real negative spaces, rather than white overlays.
        portal = ('M128 22C187.646 22 236 70.354 236 130V210C236 223.255 225.255 234 212 234H44C30.745 234 20 223.255 20 210V130C20 70.354 68.354 22 128 22Z '
                  'M66 96H104C112 96 118 102 120 110L130 136C136 140 140 146 140 154V186H126V176H56V186H42V154C42 146 46 140 52 136L60 110C62 102 60 96 66 96Z '
                  'M72 110L64 134H116L108 110Z '
                  'M176 86H200L208 118H168Z '
                  'M154 128H166L172 122H204L210 128H222V142H210L204 164H198V190C198 196 194 200 188 200C182 200 178 196 178 190V164H172L166 142H154Z '
                  'M178 136H198L192 148H184Z')
        b = path(portal, rule='evenodd')

        # Keep the T readable, with a windscreen instead of a human head.
        bike_t = path('M182 50H206L214 82H174Z M150 100H238V122H214L206 150H204V194C204 204 200 210 193 210C186 210 182 204 182 194V150H180L172 122H150Z M182 110H204L198 122H188Z', rule='evenodd')
        c = f'<g transform="translate(0 -6)">{car_c}{bike_t}</g>'
        concepts = [('a-roadmates','Roadmates',a),('b-one-passage','One Passage',b),('c-jt-convoy','JT Convoy',c)]
    if version >= 3:
        # Pass three: connect windscreen to fairing, keeping the exposed handlebars.
        bike = path('M186 54H206C210 54 212 58 214 66L222 96L228 102H238V118H224L216 148H208V184C208 192 204 198 198 198C192 198 188 192 188 184V148H180L172 118H158V102H168L174 96L182 66C184 58 182 54 186 54Z M190 72L186 90H210L206 72Z M186 108H210L204 120H192Z', rule='evenodd')
        a = f'<g transform="translate(0 -9)">{car}{bike}{road_a}</g>'
        # Snap the long screen/fairing slopes to a deliberate 75/105 degrees.
        a = a.replace('214 66L222 96','214 66L222.038 96').replace('174 96L182 66','173.962 96L182 66').replace('224L216 148','224L215.962 148').replace('H180L172 118','H180.038L172 118')

        # Negative-space bridge, built from the same paired-vehicle family.
        # An open base turns the surround into a passage rather than a closed garage badge.
        car_hole = ('M66 96H104C112 96 118 102 120 110L130 136C136 140 140 146 140 154V186H126V176H56V186H42V154C42 146 46 140 52 136L58.967 110C61 102 60 96 66 96Z M72 110L64 134H116L108 110Z')
        bike_hole = ('M176 82H196L204.038 112L210 118H220V132H208L201.033 158H196V190C196 196 192 200 186 200C180 200 176 196 176 190V158H170.967L164 132H152V118H162L167.962 112Z M179 98L176 110H196L193 98Z M175 124H197L191 136H181Z')
        portal = 'M128 22C187.646 22 236 70.354 236 130V214C236 225 227 234 216 234H164V216H92V234H40C29 234 20 225 20 214V130C20 70.354 68.354 22 128 22Z '
        b = path(portal+car_hole+' '+bike_hole, rule='evenodd')

        # A new side-profile direction replaces the forced JT monogram.
        # Two separate vehicles follow the same 45-degree body/fork vocabulary.
        side_car = path('M48 42H114C124 42 130 46 138 54L160 76H190C202 76 208 82 208 94V110H24V88C24 80 30 76 38 76L42 52C43 46 44 42 48 42Z M58 56L53 76H138L118 56Z', rule='evenodd')
        car_wheels = circle(62,112,20,8)+circle(174,112,20,8)
        # Motorcycle sits lower and farther forward; the two vehicles never share a wheel.
        moto_wheels = circle(102,202,24,11)+circle(210,202,24,11)
        moto_body = path('M87 158H123V172H111L131 192H158L144 164H130V150H158L178 190H194V204H172L158 218H129L96 185L84 173H78V164H87Z M141 204H157L163 198H135Z', rule='evenodd')
        moto_fork = path('M184 136H210V150H198L220 194L208 200L182 150H170V136Z')
        c = side_car+car_wheels+moto_wheels+moto_body+moto_fork
        concepts = [('a-roadmates','Roadmates',a),('b-one-passage','One Passage',b),('c-convoy-flow','Convoy Flow',c)]
    if version >= 4:
        a = a.replace('M190 72L186 90H210L206 72Z', 'M190 72L185.177 90H210.823L206 72Z')
        b = b.replace('M179 98L176 110H196L193 98Z', 'M179 98L175.785 110H196.215L193 98Z')
        c = c.replace('M58 56L53 76H138L118 56Z', 'M58 56L52.641 76H138L118 56Z')
        c = c.replace('L208 200L182 150', 'L210.868 200L182 150')
        c = f'<g transform="translate(0 -6)">{c}</g>'
        concepts = [('a-roadmates','Roadmates',a),('b-one-passage','One Passage',b),('c-convoy-flow','Convoy Flow',c)]
    for key, name, body in concepts:
        write_concept(key, name, body, version)
    print(f'Wrote three symbol and lockup concepts, revision {version}, to {OUT}')

if __name__ == '__main__':
    import sys
    build(int(sys.argv[1]) if len(sys.argv)>1 else 1)
