const fs = require('fs');
const path = require('path');
const sharp = require(path.join(process.argv[2], 'sharp'));
(async () => {
 for (const file of process.argv.slice(3)) {
  await sharp(fs.readFileSync(file)).resize(1024,1024).png().toFile(file.replace(/\.svg$/,'.png'));
  console.log(file.replace(/\.svg$/,'.png'));
 }
})().catch(error => { console.error(error.message); process.exit(1); });
