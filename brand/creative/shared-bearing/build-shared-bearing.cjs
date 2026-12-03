const fs = require('node:fs');
const path = require('node:path');
const sharp = require('C:/Program Files/WindowsApps/OpenAI.CodexPrimaryRuntime.v26-1130-87-0_26.1130.87.0_x64__3k8sg7r9htsxt/dependencies/node/node_modules/sharp');
const dir = __dirname;
const versions = {
  'v1': 'M128 38 L214 124 H166 V214 H138 V124 H118 V214 H90 V124 H42 Z',
  'v2': 'M128 34 L214 120 H166 V148 C166 180 176 198 194 218 L170 236 C148 214 136 192 136 150 V120 H120 V150 C120 192 108 214 86 236 L62 218 C80 198 90 180 90 148 V120 H42 Z'
};
function symbol(d, v) { return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256" role="img" aria-labelledby="title"><title id="title">JalanTerus Shared Bearing ${v}</title><path fill="#FFFFFF" d="${d}"/></svg>`; }
function tile(d, v) { return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256" role="img" aria-labelledby="title"><title id="title">JalanTerus Shared Bearing colour concept ${v}</title><defs><linearGradient id="tile" x1="24" y1="12" x2="224" y2="244" gradientUnits="userSpaceOnUse"><stop stop-color="#3158ED"/><stop offset="1" stop-color="#6339E4"/></linearGradient></defs><rect x="0" y="0" width="256" height="256" rx="60" fill="url(#tile)"/><g transform="translate(32 22) scale(.75)"><path fill="#FFFFFF" d="${d}"/></g></svg>`; }
(async()=> {
 for (const [v,d] of Object.entries(versions)) {
   const src=symbol(d,v), til=tile(d,v);
   fs.writeFileSync(path.join(dir,`shared-bearing-symbol-${v}.svg`),src);
   fs.writeFileSync(path.join(dir,`shared-bearing-tile-${v}.svg`),til);
   await sharp(Buffer.from(src)).resize(512,512).png().toFile(path.join(dir,`shared-bearing-symbol-${v}.png`));
   await sharp(Buffer.from(til)).resize(512,512).png().toFile(path.join(dir,`shared-bearing-tile-${v}.png`));
 }
 const left=await sharp(path.join(dir,'shared-bearing-tile-v1.png')).toBuffer();
 const right=await sharp(path.join(dir,'shared-bearing-tile-v2.png')).toBuffer();
 await sharp({create:{width:1120,height:600,channels:4,background:'#111729'}}).composite([{input:left,left:32,top:44},{input:right,left:576,top:44}]).png().toFile(path.join(dir,'iteration-review.png'));
 console.log('Built and rendered v1 and v2 in '+dir);
})();
