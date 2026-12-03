const fs = require('node:fs');
const path = require('node:path');
const sharp = require('C:/Program Files/WindowsApps/OpenAI.CodexPrimaryRuntime.v26-1130-87-0_26.1130.87.0_x64__3k8sg7r9htsxt/dependencies/node/node_modules/sharp');
(async()=> {
 const layers=[];
 for(const [row,v] of ['v1','v2'].entries()){
  const svg=fs.readFileSync(path.join(__dirname,`shared-bearing-tile-${v}.svg`));
  for(const [col,size] of [16,24,32,64].entries()){
    const native=await sharp(svg).resize(size,size).png().toBuffer();
    const enlarged=await sharp(native).resize(192,192,{kernel:'nearest'}).png().toBuffer();
    layers.push({input:enlarged,left:24+col*216,top:24+row*216});
    fs.writeFileSync(path.join(__dirname,`shared-bearing-${v}-${size}px-check.png`),native);
  }
 }
 await sharp({create:{width:888,height:456,channels:4,background:'#111729'}}).composite(layers).png().toFile(path.join(__dirname,'small-size-checks.png'));
 console.log('Small-size review: rows v1/v2; columns 16,24,32,64px enlarged with nearest-neighbour.');
})();
