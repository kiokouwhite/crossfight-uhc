// La Nuee de Papillons de Netsu : quand son clone meurt, son ecran se fend (les images « overlay_ult/craque » lui sont
// envoyees : l'entree, puis une image par seconde restante) jusqu'a son clic droit, qui le referme.
const { sleep, log, con, mk } = require('./partie_lib');
(async () => {
  const a = await mk('Netsu'); await sleep(3000);
  con('cf stop'); await sleep(1500); con('op Netsu'); await sleep(500);
  const vus = [], barre = [];
  a._client.on('packet', (d, meta) => {
    let j; try { j = JSON.stringify(d, (k, v) => typeof v === 'bigint' ? String(v) : v); } catch (e) { return; }
    if (!j) return;
    for (const m of j.matchAll(/overlay_ult\/craque\/(\w+)/g)) if (vus[vus.length - 1] !== m[1]) { vus.push(m[1]); log('   image ' + m[1] + ' (' + meta.name + ')'); }
  });
  a.on('messagestr', (m, pos) => { if (pos === 'game_info' && /monde|reappara|lone|apillon/i.test(m) && barre[barre.length - 1] !== m) barre.push(m.slice(0, 80)); });
  a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  a.chat('/cf change netsu'); await sleep(2500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  a.setQuickBarSlot(1); await sleep(300); a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(1500);
  log('avant la mort du clone : ' + (vus.join(',') || 'rien'));
  for (let i = 0; i < 6; i++) { con('damage Netsu 5'); await sleep(600); }
  await sleep(3500);
  log('clone mort, en vol : ' + (vus.join(',') || 'rien') + ' | vie ' + a.health);
  log('barre : ' + barre.join(' | '));
  log('chat : ' + a.msgs.slice(-5).join(' | ').slice(0, 400) + ' | barre de capacites : ' + a.inventory.slots.slice(36, 45).map(i => i ? i.name : '-').join(',') + ' | vol ' + JSON.stringify(a.entity.position.floored()));
  log('clic droit'); a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(2500);
  log('apres le clic droit : ' + vus.slice(-4).join(',') + ' | barre : ' + barre.slice(-1));
  log('sortie du mode test'); a.chat('/cf test'); await sleep(1500); process.exit(0);
})();
