// Reproducible local raster export. SVG sources remain editable.
const fs=require('fs'),path=require('path');
const sharp=require(path.join(process.argv[2],'sharp'));
const root=__dirname;
async function main(){
  const files=[];
  for(const dir of [root,path.join(root,'screens'),path.join(root,'feature-boards'),path.join(root,'assets')]){
    for(const name of fs.readdirSync(dir))if(name.endsWith('.svg'))files.push(path.join(dir,name));
  }
  for(let start=0;start<files.length;start+=5){
    await Promise.all(files.slice(start,start+5).map(async file=>{
      let img=sharp(fs.readFileSync(file));
      if(path.dirname(file)===path.join(root,'screens'))img=img.resize(780,1688);
      await img.png().toFile(file.replace(/\.svg$/,'.png'));
    }));
  }
  console.log(`Rendered ${files.length} concept PNGs.`);
}
main().catch(e=>{console.error(e);process.exit(1)});
