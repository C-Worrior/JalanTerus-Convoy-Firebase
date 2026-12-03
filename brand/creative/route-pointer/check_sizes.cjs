const fs = require('fs');
const path = require('path');
const sharp = require(path.join(process.argv[2], 'sharp'));
(async () => {
 const source = fs.readFileSync(path.join(__dirname,'route-pointer-tile-v2.svg'));
 const images = [];
 for (let i=0;i<4;i++) {
  const size = [256,32,24,16][i];
  const rendered = await sharp(source).resize(size,size).png().toBuffer();
  const blown = await sharp(rendered).resize(192,192,{kernel:'nearest'}).png().toBuffer();
  images.push({input:blown,left:24+i*224,top:76});
 }
 const labels = Buffer.from('<svg width="920" height="320"><style>text{font-family:Segoe UI,Arial,sans-serif;fill:white;font-size:20px}</style><text x="24" y="44">Route Pointer / actual raster size, enlarged for inspection</text><text x="24" y="302">256px</text><text x="248" y="302">32px</text><text x="472" y="302">24px</text><text x="696" y="302">16px</text></svg>');
 await sharp({create:{width:920,height:330,channels:4,background:'#101B2C'}}).composite([...images,{input:labels,left:0,top:0}]).png().toFile(path.join(__dirname,'size-check.png'));
})();
