// Render the three editable concept SVGs at an equal review resolution.
const fs = require('fs');
const path = require('path');
const sharp = require(path.join(process.argv[2], 'sharp'));
(async () => {
  const options = JSON.parse(fs.readFileSync(path.join(__dirname, 'overview-spec.json'), 'utf8'));
  for (let i = 0; i < options.length; i++) {
    const output = path.join(__dirname, `JalanTerus-icon-${String.fromCharCode(65 + i)}.png`);
    await sharp(fs.readFileSync(options[i].tile)).resize(1024, 1024).png().toFile(output);
    console.log(path.basename(output));
  }
})().catch(error => { console.error(error.message); process.exit(1); });
