// Partagé entre l'extraction (hors ligne) et le site : les unités de texte d'une page et leur clé.
function cfUnits(root){
  const INLINE=new Set(['B','I','EM','STRONG','CODE','SPAN','A','SMALL','BR','KBD','SUP','SUB','U','S','MARK']);
  const out=[];
  const unit=el=>{let d=false;for(const n of el.childNodes)if(n.nodeType===3&&n.nodeValue.trim()){d=true;break}
    if(!d)return false;for(const x of el.querySelectorAll('*'))if(!INLINE.has(x.tagName))return false;return true};
  (function walk(el){if(el.tagName==='SCRIPT'||el.tagName==='STYLE'||el.id==='cf-lang')return;
    if(unit(el)){out.push(el);return}
    for(const n of el.childNodes){if(n.nodeType===1)walk(n);else if(n.nodeType===3&&n.nodeValue.trim())out.push(n)}})(root);
  return out}
function cfKey(s){let h=0x811c9dc5;for(let i=0;i<s.length;i++){h^=s.charCodeAt(i);h=Math.imul(h,0x01000193)}return (h>>>0).toString(36)}
