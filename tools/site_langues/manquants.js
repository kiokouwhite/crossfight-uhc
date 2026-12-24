// Les textes du site qui n'ont pas encore de traduction.  Usage : node tools/site_langues/manquants.js
const {chromium}=require('playwright');const fs=require('fs');const path=require('path');
const racine=path.join(__dirname,'..','..');const lib=fs.readFileSync(path.join(__dirname,'unites.js'),'utf8');
(async()=>{const b=await chromium.launch();
for(const [page,source] of [['site/index.html','tools/site_langues/traductions.json'],['prive/site/index.html','prive/site_langues.json']]){
 if(!fs.existsSync(path.join(racine,page)))continue;
 const connus=new Set(Object.keys(JSON.parse(fs.readFileSync(path.join(racine,'tools/site_langues/traductions.json'),'utf8'))));
 if(fs.existsSync(path.join(racine,source)))for(const k of Object.keys(JSON.parse(fs.readFileSync(path.join(racine,source),'utf8'))))connus.add(k);
 const p=await b.newPage();await p.goto('file://'+path.join(racine,page));await p.waitForTimeout(1200);
 await p.addScriptTag({content:lib});
 const tous=await p.evaluate(()=>{const s=new Set();const pas=e=>e.closest&&e.closest('#cf-lang');
  for(const u of cfUnits(document.body)){const t=(u.nodeType===3?u.nodeValue:u.innerHTML).trim();if(/[A-Za-zÀ-ÿ]{2}/.test(t.replace(/<[^>]*>/g,'')))s.add(t)}
  for(const e of document.querySelectorAll('[placeholder],[data-title],[title],[aria-label]'))if(!pas(e))for(const k of ['placeholder','data-title','title','aria-label']){const v=e.getAttribute(k);if(v&&v.trim())s.add(v)}
  return [...s]});
 const manquants=tous.filter(t=>!connus.has(t));console.log(page+' : '+manquants.length+' texte(s) sans traduction');
 for(const t of manquants.slice(0,40))console.log('  '+t.slice(0,140));await p.close()}
await b.close()})()
