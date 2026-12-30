// La Vision Trigonometrique de Netsu : l'espace sort d'elle et grandit en cercle jusqu'a 100 blocs, les images parasites vont et viennent,
// tout disparait a la fin ; pas d'erreur cote serveur. Compte les affichages vus par le bot au fil de l'ultime.
const { sleep, log, con, mk } = require('./partie_lib');
const compte = b => { const c = {}; for (const e of Object.values(b.entities)) if (/display/.test(e.name || '')) c[e.name] = (c[e.name] || 0) + 1; return JSON.stringify(c); };
(async () => {
  const a = await mk('Netsu'); await sleep(3000);
  con('cf stop'); await sleep(1500); con('op Netsu'); await sleep(500);
  a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  a.chat('/cf change netsu'); await sleep(2500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  log('barre : ' + a.inventory.slots.slice(36, 45).map(i => i ? i.name : '-').join(','));
  log('avant : ' + compte(a));
  a.chat('/cf ult'); await sleep(600);
  // Le plus long trait annonce par le serveur (l'echelle d'un affichage) : le diametre du cercle, qui doit grandir petit a petit.
  let long = 0; const t0 = Date.now(); const pas = [];
  a._client.on('entity_metadata', d => {
    for (const m of d.metadata || []) { const v = m.value; if (v && typeof v === 'object' && typeof v.x === 'number' && typeof v.z === 'number') long = Math.max(long, v.x, v.z); }
  });
  const releve = setInterval(() => { pas.push(((Date.now() - t0) / 1000).toFixed(1) + ' s : ' + long.toFixed(0)); if (pas.length >= 8) { clearInterval(releve); log('diametre du cercle au fil du temps : ' + pas.join(' | ')); } }, 400);
  a.setQuickBarSlot(8); await sleep(300); a.activateItem(); await sleep(100); a.deactivateItem();
  let maxItems = 0, fois = 0, avant = 0;
  for (let i = 0; i < 120; i++) {
    await sleep(250);
    const n = Object.values(a.entities).filter(e => e.name === 'item_display').length;
    if (n > 0 && avant === 0) fois++; avant = n; maxItems = Math.max(maxItems, n);
    if (i === 1 || i === 8 || i === 60) log('a ' + (i + 1) / 4 + ' s : ' + compte(a));
  }
  log('item_display : au plus ' + maxItems + ' a la fois, ' + fois + ' apparitions en 30 s');
  await sleep(5000);
  log('apres la fin : ' + compte(a));
  log('Vision : ' + (a.msgs.filter(m => /Vision/i.test(m)).pop() || '-').slice(0, 160));
  a.chat('/cf test'); await sleep(1500); process.exit(0);
})();
