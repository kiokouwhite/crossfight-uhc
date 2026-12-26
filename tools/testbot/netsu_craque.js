// La Nuee de Papillons de Netsu, vue par elle (PACK_CHARGE=1 : le bot dit avoir charge le pack, pour recevoir les ecrans).
// Le voile reste a l'ecran apres un dash des Ailes Ephemeres ; quand le clone meurt, l'ecran se fend (entree, plein) et
// la carte en haut a gauche devient celle de la consigne (variante « v », avec les secondes) ; le clic droit referme tout et la
// fait reapparaitre la ou elle est.
const { sleep, log, con, mk } = require('./partie_lib');
let bad = 0; const ok = (what, cond, seen) => { if (!cond) bad++; log((cond ? 'OK   ' : 'ECHEC') + ' ' + what + (seen === undefined ? '' : ' | ' + seen)); };
(async () => {
  const a = await mk('Netsu'); await sleep(3000);
  con('cf stop'); await sleep(1500); con('op Netsu'); await sleep(500);
  let vus = [];
  a._client.on('packet', d => {
    let j; try { j = JSON.stringify(d, (k, v) => typeof v === 'bigint' ? String(v) : v); } catch (e) { return; }
    if (!j) return;
    for (const m of j.matchAll(/(overlay_ult\/(?:craque|nuee|ailes)\/[a-z]+|actif\/netsu_1_\d+v?)/g)) if (vus[vus.length - 1] !== m[1]) vus.push(m[1]);
  });
  const depuis = () => { const v = [...new Set(vus)]; vus = []; return v; };
  a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  a.chat('/cf change netsu'); await sleep(2500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  a.setQuickBarSlot(1); await sleep(300); a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(1500);
  let v = depuis(); ok('le voile se pose au lancer', v.some(x => x.startsWith('overlay_ult/nuee/')), v.join(','));
  a.setQuickBarSlot(2); await sleep(300); a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(1200); depuis();
  await sleep(1200);
  v = depuis(); ok('le voile est toujours la une seconde apres un dash', v.includes('overlay_ult/nuee/voile'), v.join(','));
  a.setQuickBarSlot(1); await sleep(300);
  for (let i = 0; i < 6; i++) { con('damage Netsu 5'); await sleep(500); }
  await sleep(2000);
  v = depuis(); ok('le clone mort, l\'ecran se fend', v.includes('overlay_ult/craque/entree') && v.includes('overlay_ult/craque/plein'), v.join(','));
  ok('la carte en haut a gauche porte la consigne', v.some(x => /actif\/netsu_1_\d+v/.test(x)));
  const avant = a.entity.position.clone();
  a.activateItem(); await sleep(100); a.deactivateItem(); await sleep(600);
  const ecart = a.entity.position.distanceTo(avant);
  ok('elle reapparait la ou elle est (pas la ou elle vise)', ecart < 1.5, ecart.toFixed(2) + ' bloc(s)');
  await sleep(1900);
  v = depuis(); ok('le clic droit referme l\'ecran', v.includes('overlay_ult/craque/sortie'), v.join(','));
  await sleep(1500);
  v = depuis(); ok('plus d\'ecran craque ensuite', !v.some(x => x.includes('craque')), v.join(',') || 'rien');
  log(bad ? bad + ' ECHEC(S)' : 'TOUT EST BON');
  a.chat('/cf test'); await sleep(1500); process.exit(0);
})();
