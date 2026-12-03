from pathlib import Path
from html import escape
from urllib.parse import quote
import json
import re
import xml.etree.ElementTree as ET
import struct

ROOT=Path(__file__).resolve().parent
manifest=json.loads((ROOT/'screen-manifest.json').read_text(encoding='utf-8'))
coverage=json.loads((ROOT/'requirement-coverage.json').read_text(encoding='utf-8'))
css='''*{box-sizing:border-box}html{scroll-behavior:auto}body{margin:0;background:#f5f8f6;color:#142e2b;font:16px/1.55 "Segoe UI",Arial,sans-serif}a{color:#087a68;text-underline-offset:3px}header{background:#103f35;color:white;padding:48px max(24px,calc((100% - 1440px)/2))}header p{max-width:900px;color:#d3e8dd}h1{font-size:42px;line-height:1.2;margin:0 0 16px}h2{font-size:29px;margin:0 0 16px}h3{font-size:20px}main{max-width:1500px;margin:auto;padding:32px 24px 80px}nav{display:flex;flex-wrap:wrap;gap:10px;margin:28px 0}nav a,.button{display:inline-flex;align-items:center;min-height:48px;padding:10px 16px;border:1px solid #dce7e1;border-radius:14px;background:white;text-decoration:none;font-weight:600}section{margin:48px 0;scroll-margin-top:24px}.board{width:100%;height:auto;border:1px solid #dce7e1;border-radius:20px;display:block;margin:20px 0}.notice{padding:22px 26px;background:#eaf5f0;border-radius:18px;max-width:1100px}.muted{color:#58706a}.links{display:flex;flex-wrap:wrap;gap:12px}.screens{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:20px}.screens img{width:100%;height:auto;border-radius:20px;border:1px solid #dce7e1;background:white}.screen{max-width:300px}table{border-collapse:collapse;width:100%;background:white;font-size:14px}th,td{padding:14px;border:1px solid #dce7e1;vertical-align:top;text-align:left}th{background:#eaf5f0}td:first-child{font-weight:700;white-space:nowrap}.scroll{overflow-x:auto}.tag{font-size:13px;color:#58706a;display:block;margin-top:8px}code{font-family:Consolas,monospace}details{margin:22px 0;padding:18px 22px;background:white;border:1px solid #dce7e1;border-radius:16px}summary{font-weight:600;cursor:pointer;min-height:36px}footer{border-top:1px solid #dce7e1;padding-top:24px;color:#58706a}@media(max-width:650px){h1{font-size:32px}h2{font-size:24px}header{padding:32px 24px}.screens{grid-template-columns:1fr 1fr}table{min-width:800px}}@media print{header{background:white;color:#142e2b;padding:0}header p{color:#58706a}nav{display:none}main{max-width:none;padding:0}section{break-inside:avoid}.board{max-height:230mm;object-fit:contain}.screens{grid-template-columns:repeat(3,1fr)}}'''
parts=['<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>jalanTerus UI concept review</title><style>'+css+'</style><header><h1>jalanTerus</h1><p>Option B / Shared Heading · UI concept review · 3 December 2026</p><p>'+str(manifest['screenCount'])+' static screen concepts, ten functional areas and a visual style guide. Prepared for your approval before Figma construction.</p></header><main>']
parts+=['<div class="notice"><strong>Start here.</strong> Review the overview, then open the numbered feature boards. Maps, people, times and journey data are illustrative. These files do not prove app behavior or provider integrations. The Android / Jetpack Compose baseline is retained; swiftui-pro supplied transferable design and accessibility guidance.</div>']
parts+=['<nav><a href="#overview">Overview</a><a href="#style">Style guide</a><a href="#coverage">75 requirement references</a>']
for g in manifest['groups']:
    parts.append(f'<a href="#feature-{g["number"]}">{g["number"]} {escape(g["title"])}</a>')
parts+=['</nav><section id="overview"><h2>Concept overview</h2><a href="00-UI-CONCEPT-OVERVIEW.png"><img class="board" src="00-UI-CONCEPT-OVERVIEW.png" alt="jalanTerus brand and primary map and vote screens"></a><h3>All ten functional areas</h3><a href="01-ALL-FEATURES.png"><img class="board" src="01-ALL-FEATURES.png" alt="Ten primary feature screens labelled 01 through 10"></a></section>']
parts+=['<section id="style"><h2>Visual style guide</h2><p><a class="button" href="STYLE-GUIDE.html">Open the full style guide</a> <a class="button" href="design-tokens.json">Design tokens JSON</a></p><p class="muted">Shared tokens, readable type, flat teal surfaces, labelled controls, role-specific states and a proposed dark driver treatment.</p>']
for stem in ['02-STYLE-GUIDE-FOUNDATIONS','03-STYLE-GUIDE-COMPONENTS']:
    parts.append(f'<a href="{stem}.png"><img class="board" src="{stem}.png" alt="{escape(stem.replace("-"," "))}"></a>')
parts+=['</section>']
for g in manifest['groups']:
    num=g['number'];board=next((ROOT/'feature-boards').glob(num+'-*.png'))
    rel=board.relative_to(ROOT).as_posix()
    parts += [f'<section id="feature-{num}"><h2>{num} · {escape(g["title"])}</h2><p class="muted">{escape(g["requirements"])}</p><a href="{rel}"><img class="board" src="{rel}" alt="{escape(g["title"])} primary and supporting UI states"></a><div class="links"><a href="{rel}">Open full-size board</a><a href="{rel[:-4]}.svg">Editable SVG board</a></div><details><summary>Individual screen images</summary><div class="screens">']
    for k in g['screens']:
        title=manifest['screens'][k]['title']
        parts.append(f'<div class="screen"><a href="screens/{k}.png"><img src="screens/{k}.png" alt="{k} {escape(title)}"></a><p><strong>{k}</strong> {escape(title)}<br><a href="screens/{k}.svg">SVG source</a></p></div>')
    parts+=['</div></details></section>']
parts+=['<section id="coverage"><h2>75 functional requirement references</h2><p>The table links each requirement to proposed screen references and follow-up states. A reference is not a claim that the full behavior is drawn. Edge cases and integration gates remain notes for later design and implementation.</p><p><a href="requirement-coverage.json">Full source mapping JSON</a></p><div class="scroll"><table><thead><tr><th>ID</th><th>Required behavior</th><th>Screen references / follow-up state</th><th>Source</th></tr></thead><tbody>']
for r in coverage['requirements']:
    refs=' '.join(f'<a href="screens/{k}.png">{k}</a>' for k in r['suggested_screens'])
    if r['id'] in ('NAV-01','NAV-05'):refs+=' <a href="screens/01C.png">01C planning</a>'
    if r['id'] in ('ROOM-01','ROOM-04','VOTE-10'):refs+=' <a href="screens/02C.png">02C setup</a>'
    if r['id']=='SOS-05':refs+=' <a href="screens/09C.png">09C sender</a>'
    sources='<br>'.join(f'<a href="../../{quote(s["path"],safe="/")}">{escape(Path(s["path"]).name)}</a>' for s in r['sources'])
    treatment={'main_screen':'Main concept reference, partial','edge_state_note':'Follow-up edge-state note','integration_note':'Integration dependency note'}.get(r['suggested_treatment'],r['suggested_treatment'])
    parts.append(f'<tr><td>{r["id"]}</td><td>{escape(r["required_behavior"])}<span class="tag">{escape(r["source_status"])}</span></td><td>{refs}<br>{escape(r["suggested_state"])}<span class="tag">{escape(treatment)}</span></td><td>{sources}</td></tr>')
parts+=['</tbody></table></div></section><footer>Local review artifact. No Figma file, deployed site, working app, notification delivery, Spotify playback or live-map service has been created. Approval of this direction precedes Figma. Source documents supply product facts; the user’s messages authorize this task. Open README.txt for the handoff and limitations.</footer></main></html>']
(ROOT/'index.html').write_text(''.join(parts),encoding='utf-8')

# Static artifact integrity: validate delivered references, SVG XML and ID coverage.
ids=[r['id'] for r in coverage['requirements']]
prd=(ROOT.parent.parent/'JalanTerus-PRD.md').read_text(encoding='utf-8')
source_ids=set(re.findall(r'^- \*\*([A-Z]+-\d+)',prd,re.M))
assert len(ids)==75 and len(set(ids))==75 and set(ids)==source_ids
for s in manifest['screens'].values():assert (ROOT/s['png']).exists() and (ROOT/s['svg']).exists()
for file in ROOT.rglob('*.svg'):ET.parse(file)
missing=[]
for ref in re.findall(r'(?:href|src)="([^"]+)"',(ROOT/'index.html').read_text(encoding='utf-8')):
    if ref.startswith('#'):continue
    from urllib.parse import unquote
    if not (ROOT/unquote(ref)).exists():missing.append(ref)
assert not missing,missing
report=dict(screen_count=len(manifest['screens']),feature_boards=len(manifest['groups']),functional_groups=10,requirement_ids=len(ids),missing_links=missing,svg_xml='valid',review='Static source and layout review only. No app/runtime/accessibility certification.',sources='PRD and local system design files',skill='swiftui-pro design, accessibility, navigation and resizability guidance',figma='not started')
(ROOT/'review-report.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
print(f'Built local gallery; validated 75 requirement IDs, {len(manifest["screens"])} screen exports, SVG XML and local links.')
