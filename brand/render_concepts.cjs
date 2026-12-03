// Render original SVG concept artwork through the bundled libvips SVG renderer.
const fs = require('fs');
const path = require('path');
const sharp = require(path.join(process.argv[2], 'sharp'));
async function main() {
  const dir = path.join(__dirname, 'concepts');
  for (const name of process.argv.slice(3)) {
    const file = path.join(dir, name);
    const image = sharp(Buffer.from(fs.readFileSync(file, 'utf8')));
    const out = file.replace(/\.svg$/, '.png');
    if (name.includes('symbol')) image.resize(512, 512);
    await image.png().toFile(out);
    console.log(path.basename(out));
  }
}
main().catch(e => { console.error(e); process.exit(1); });
