const fs=require('node:fs');
const path=require('node:path');
const sharp=require('C:/Program Files/WindowsApps/OpenAI.CodexPrimaryRuntime.v26-1130-87-0_26.1130.87.0_x64__3k8sg7r9htsxt/dependencies/node/node_modules/sharp');
// Two broad approach ribbons, separated by a curved open route channel,
// converge within a long tapered compass pointer; rotate 15 degrees east.
const theta=Math.PI/12;
function p(x,y){const dx=x-128,dy=y-128;return `${(150+dx*Math.cos(theta)-dy*Math.sin(theta)).toFixed(2)} ${(128+dx*Math.sin(theta)+dy*Math.cos(theta)).toFixed(2)}`;}
const d=`M${p(128,28)} L${p(208,212)} L${p(152,190)} C${p(148,158)} ${p(142,132)} ${p(128,112)} C${p(114,132)} ${p(108,158)} ${p(104,190)} L${p(48,212)} Z`;
const mark=`<path fill="#FFFFFF" d="${d}"/>`;
const symbol=`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256" role="img" aria-labelledby="title"><title id="title">JalanTerus Shared Bearing v3</title>${mark}</svg>`;
const tile=`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 256 256" width="256" height="256" role="img" aria-labelledby="title"><title id="title">JalanTerus Shared Bearing colour concept v3</title><defs><linearGradient id="tile" x1="24" y1="12" x2="224" y2="244" gradientUnits="userSpaceOnUse"><stop stop-color="#3158ED"/><stop offset="1" stop-color="#6339E4"/></linearGradient></defs><rect width="256" height="256" rx="60" fill="url(#tile)"/><g transform="translate(32 27) scale(.75)">${mark}</g></svg>`;
(async()=>{
 fs.writeFileSync(path.join(__dirname,'shared-bearing-symbol-v3.svg'),symbol);
 fs.writeFileSync(path.join(__dirname,'shared-bearing-tile-v3.svg'),tile);
 await sharp(Buffer.from(symbol)).resize(512).png().toFile(path.join(__dirname,'shared-bearing-symbol-v3.png'));
 await sharp(Buffer.from(tile)).resize(512).png().toFile(path.join(__dirname,'shared-bearing-tile-v3.png'));
 const layers=[{input:await sharp(Buffer.from(tile)).resize(512).toBuffer(),left:32,top:32}];
 for(const [row,size] of [16,24,32,64].entries()){
   const raster=await sharp(Buffer.from(tile)).resize(size).png().toBuffer();
   fs.writeFileSync(path.join(__dirname,`shared-bearing-v3-${size}px-check.png`),raster);
   layers.push({input:await sharp(raster).resize(112,112,{kernel:'nearest'}).toBuffer(),left:580,top:20+row*132});
 }
 await sharp({create:{width:724,height:568,channels:4,background:'#111729'}}).composite(layers).png().toFile(path.join(__dirname,'v3-review.png'));
 console.log('Built v3 long tapered pointer. Review right column: 16,24,32,64px.');
})();
