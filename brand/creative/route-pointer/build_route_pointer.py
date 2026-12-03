from pathlib import Path

ROOT = Path(__file__).resolve().parent
NAVY = '#101B2C'
WHITE = '#FFFFFF'

PATHS = {
 'v1': 'M128 42 L198 204 Q201 211 194 207 L146 184 C146 168 157 154 157 138 C157 121 137 115 137 100 Q137 90 128 92 C109 94 120 122 133 132 C146 143 131 164 111 184 L62 207 Q55 211 58 204 Z',
 'v2': 'M124 46 Q128 37 132 46 L198 204 Q201 211 194 207 L146 184 C146 168 157 154 157 138 C157 121 137 115 137 100 Q137 90 128 92 C109 94 120 122 133 132 C146 143 131 164 111 184 L62 207 Q55 211 58 204 Z',
}

def svg(body, name):
 return f'<svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 256 256" role="img" aria-label="JalanTerus Route Pointer {name}"><title>JalanTerus Route Pointer {name}</title>{body}</svg>\n'

for version, path in PATHS.items():
 symbol = f'<path fill="{WHITE}" d="{path}"/>'
 (ROOT/f'route-pointer-symbol-{version}.svg').write_text(svg(symbol,version),encoding='utf-8')
 defs = '<defs><linearGradient id="lagoon" x1="20" y1="0" x2="236" y2="256" gradientUnits="userSpaceOnUse"><stop stop-color="#078794"/><stop offset="1" stop-color="#074D68"/></linearGradient></defs>'
 tile = defs + '<rect width="256" height="256" rx="61" fill="url(#lagoon)"/>' + symbol
 (ROOT/f'route-pointer-tile-{version}.svg').write_text(svg(tile,version),encoding='utf-8')
 print(f'Wrote Route Pointer {version}')
