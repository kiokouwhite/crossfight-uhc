// Rend un logo SVG en PNG a fond transparent, avec sa police (etape manuelle, avant tools/build_logo_lieu.py).
//
// Usage :  node tools/rendu_logo_svg.js <logo.svg> <police.ttf> <sortie.png> <largeur> <hauteur> [fond]
//          (demande Playwright et son Chromium ; la police est declaree sous le nom « Splatfont2 »)
// Exemple : node tools/rendu_logo_svg.js prive/logos/chromapolis/logo.svg prive/logos/chromapolis/Splatfont2.ttf \
//               prive/logos/chromapolis/logo.png 1167 806
// Les sources et le rendu restent dans prive/ (jamais versionnes).
const {chromium}=require('playwright');const fs=require('fs');(async()=>{const b=await chromium.launch();const [src,font,out,w,h,bg]=process.argv.slice(2);
const p=await b.newPage({viewport:{width:+w,height:+h},deviceScaleFactor:1});
const svg=fs.readFileSync(src,'utf8').replace(/<\?xml[^>]*>|<!DOCTYPE[^>]*>/g,'');
await p.setContent(`<style>@font-face{font-family:'Splatfont2';src:url(data:font/ttf;base64,${fs.readFileSync(font).toString('base64')})}body{margin:0;background:${bg||'transparent'}}svg{width:${w}px;height:${h}px;display:block}</style>${svg}`);
await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(400);await p.screenshot({path:out,omitBackground:!bg});await b.close()})()
