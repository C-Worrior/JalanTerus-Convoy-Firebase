// Render original vector concept artwork with the bundled SVG rasterizer.
const fs = require('fs');
const path = require('path');
const sharp = require(path.join(process.argv[2], 'sharp'));
(async () => {
  for (const input of process.argv.slice(3)) {
    const output = input.replace(/\.svg$/i, '.png');
    await sharp(fs.readFileSync(input)).png().toFile(output);
    console.log(output);
  }
})().catch(error => { console.error(error.message); process.exit(1); });
