// Une partie entiere jouee par sept bots : nouvelle map, equipes, selection, capacites, sac a dos, combat, mort,
// deconnexion, evenements au fil des minutes, fin de partie, retour au lobby, deuxieme partie. Le journal du serveur
// est relu a chaque etape. A lancer avec un calendrier raccourci (voir tools/README.md).
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|WARN|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const B = {}; let all = [];
const watch = b => { let last = 20; b.on('health', () => { if (b.health < last - 0.01) { const near = Object.values(b.entities).filter(e => e !== b.entity && e.position.distanceTo(b.entity.position) < 10).map(e => (e.username || e.name) + '@' + e.position.distanceTo(b.entity.position).toFixed(1)).join(' ');
  const under = b.blockAt(b.entity.position.offset(0, -0.5, 0)), at = b.blockAt(b.entity.position);
  log(`   -PV ${b.username} ${last.toFixed(1)} -> ${b.health.toFixed(1)} | faim ${b.food} | pos ${b.entity.position.floored()} | bloc ${at && at.name} sur ${under && under.name} | effets ${Object.keys(b.entity.effects || {}).join(',')} | autour : ${near || 'rien'}`); } last = b.health; }); };
const state = b => `${b.username} | mode ${b.game.gameMode} | pos ${b.entity.position.floored()} | pv ${Math.round(b.health * 10) / 10} | armure ${b.armor()} | inv ${b.inv()}`;
const since = {}; const news = b => { const n = b.msgs.slice(since[b.username] || 0); since[b.username] = b.msgs.length; return n.join(' | ').slice(0, 1500); };
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };
const minute = () => ((Date.now() - launched) / 60000).toFixed(2); let launched = 0;
(async () => {
  for (const n of ['Tester', 'Trio2', 'Trio3', 'Duo1', 'Duo2', 'Solo1', 'Spec1']) { B[n] = await mk(n); watch(B[n]); await sleep(400); }
  all = Object.values(B); con('op Tester'); await sleep(1500);
  await step('nouvelle map', async () => {
    B.Tester.chat('/cf regenere'); for (let i = 0; i < 120 && !all.some(b => b.has(/Nouvelle map prete|pas pu etre/i)); i++) await sleep(1000);
    await sleep(4000); for (const b of [B.Tester, B.Solo1]) log('  ', state(b), '||', news(b));
  });
  await step('equipes', async () => {
    B.Tester.chat('/cf team create trio'); await sleep(600); B.Duo1.chat('/cf team create duo'); await sleep(600); B.Solo1.chat('/cf team create solo'); await sleep(600);
    B.Trio2.chat('/cf team join 1'); B.Trio3.chat('/cf team join 1'); B.Duo2.chat('/cf team join 2'); await sleep(1000);
    B.Tester.chat('/cf start'); await sleep(1500); log('start avec Spec1 indecis ->', news(B.Tester).slice(-300));
    // Spec1 choisit de regarder par la banniere
    B.Spec1.setQuickBarSlot(B.Spec1.inventory.items()[0].slot - 36); B.Spec1.activateItem(); await sleep(1200);
    const w = B.Spec1.currentWindow; log('menu equipe de Spec1 :', w ? w.slots.map((i, k) => i && k < w.inventoryStart ? k + ':' + i.name + '(' + (i.customName ? JSON.stringify(i.customName).slice(0, 60) : '') + ')' : null).filter(Boolean).join(' ') : 'pas de fenetre');
    if (w) { const k = w.slots.findIndex((i, n) => i && n < w.inventoryStart && /ender_eye/.test(i.name)); if (k >= 0) await B.Spec1.clickWindow(k, 0, 0); await sleep(800); log('Spec1 ->', news(B.Spec1).slice(-300)); }
    B.Tester.chat('/cf start'); await sleep(3000);
  });
  await step('selection', async () => {
    for (const b of all) log('  ', state(b), '||', news(b).slice(0, 500));
    B.Tester.chat('/cf perso'); await sleep(1000);
    const w = B.Tester.currentWindow; if (w) { log('menu perso :', w.slots.filter((i, k) => i && k < w.inventoryStart).map(i => i.name).join(' ')); await B.Tester.clickWindow(w.slots.findIndex(i => i && i.name === 'player_head'), 0, 0); await sleep(800); log('choix Tester ->', news(B.Tester)); }
    // les autres laissent passer le temps : attribution automatique
    for (let i = 0; i < 90 && !B.Tester.has(/La partie commence/); i++) await sleep(1000);
    launched = Date.now(); await sleep(2500);
    for (const b of all) log('  ', state(b), '||', news(b));
  });
  await step('capacites', async () => {
    for (const b of all) { if (b.username === 'Spec1') continue;
      for (let s = 0; s < 9; s++) { const it = b.inventory.slots[36 + s]; if (!it || /chest|apple|block|glass/.test(it.name)) continue; b.setQuickBarSlot(s); await sleep(150); b.activateItem(); await sleep(350); b.deactivateItem(); }
      b._client.write('block_dig', { status: 6, location: { x: 0, y: 0, z: 0 }, face: 0, sequence: 0 }); await sleep(300);
      b.setControlState('sneak', true); await sleep(300); b.setControlState('sneak', false);
      log('  capacites', b.username, '->', news(b));
    }
  });
  await step('sac a dos', async () => {
    const open = async b => { const it = b.inventory.items().find(i => i.name === 'chest'); if (!it) return null; if (it.slot >= 36) { b.setQuickBarSlot(it.slot - 36); await sleep(200); b.activateItem(); } else { b.clickWindow(it.slot, 1, 0).catch(() => {}); } await sleep(1500); return b.currentWindow; };
    let w = await open(B.Tester); log('  sac de Tester :', w ? JSON.stringify(w.title).slice(0, 80) + ' ' + (w.inventoryStart) + ' cases' : 'pas de fenetre | ' + news(B.Tester));
    if (w) { const ga = w.slots.findIndex((i, k) => i && k >= w.inventoryStart && i.name === 'golden_apple'); await B.Tester.clickWindow(ga, 0, 1); await sleep(600); log('  apres depot :', w.slots.slice(0, w.inventoryStart).filter(Boolean).map(i => i.name + 'x' + i.count).join(' ')); B.Tester.closeWindow(w); }
    await sleep(500); w = await open(B.Trio2); log('  sac vu par Trio2 :', w ? w.slots.slice(0, w.inventoryStart).filter(Boolean).map(i => i.name + 'x' + i.count).join(' ') : 'pas de fenetre');
    if (w) { const k = w.slots.findIndex((i, n) => i && n < w.inventoryStart); if (k >= 0) await B.Trio2.clickWindow(k, 0, 1); await sleep(500); B.Trio2.closeWindow(w); log('  Trio2 apres retrait :', B.Trio2.inv()); }
    w = await open(B.Duo1); log('  sac vu par Duo1 (autre equipe) :', w ? '[' + w.slots.slice(0, w.inventoryStart).filter(Boolean).map(i => i.name).join(' ') + ']' : 'pas de fenetre'); if (w) B.Duo1.closeWindow(w);
  });
  await step('combat reel Duo1 -> Solo1', async () => {
    con('tp Duo1 Solo1'); await sleep(1500);
    const sw = B.Duo1.inventory.items().find(i => /sword|axe|trident|bow/.test(i.name)) || B.Duo1.inventory.slots[36]; if (sw) B.Duo1.setQuickBarSlot(sw.slot - 36);
    const hp0 = B.Solo1.health;
    for (let i = 0; i < 12; i++) { const t = B.Duo1.nearestEntity(e => e.username === 'Solo1'); if (!t) { log('  Solo1 invisible pour Duo1'); break; } await B.Duo1.lookAt(t.position.offset(0, 1.5, 0), true); B.Duo1.attack(t); await sleep(700); }
    log('  Solo1 pv', hp0, '->', B.Solo1.health, '| Duo1 :', news(B.Duo1), '| Solo1 :', news(B.Solo1));
  });
  await step('une mort de Solo1', async () => { con('damage Solo1 1000 minecraft:player_attack by Duo1'); await sleep(5000); log('  ', state(B.Solo1)); log('    Solo1 :', news(B.Solo1)); con('data get entity Solo1 equipment'); });
  await step('deconnexion et retour de Trio3', async () => {
    const before = state(B.Trio3); B.Trio3.quit(); await sleep(4000); log('  les autres :', news(B.Tester));
    B.Trio3 = await mk('Trio3'); watch(B.Trio3); await sleep(3000); all = Object.values(B); log('  avant :', before); log('  apres :', state(B.Trio3), '||', news(B.Trio3));
  });
  // Le calendrier raccourci : OFA 1, lootbox 2, Sukuna 3, Ferox 4, Ryuk et Fleche 5, Match Found 6, Judgement 7, Omori 8, bordure 9.
  let ferox = false, omori = false;
  while (launched && Date.now() - launched < 11.3 * 60000) {
    await sleep(10000);
    for (const b of all) { const n = news(b); if (n) log(`  [min ${minute()}] ${b.username} : ${n}`); }
    if (!ferox && B.Tester.has(/Regna Ferox|Ferox.*\?|participer/i) && Date.now() - launched > 4.05 * 60000) { ferox = true; for (const n of ['Tester', 'Trio2', 'Duo1', 'Duo2']) B[n].chat('/cf ferox oui'); B.Trio3.chat('/cf ferox non'); log('  reponses Ferox envoyees'); }
    if (!omori && Date.now() - launched > 8.4 * 60000) { omori = true; for (const b of all) log('   a 8,4 min', state(b)); }
    srvErrors('minute ' + minute());
  }
  await step('etat a 11 minutes', async () => { for (const b of all) log('  ', state(b)); B.Tester.chat('/cf status'); await sleep(800); log('  status :', news(B.Tester)); });
  await step('fin de partie : elimination du duo', async () => {
    for (const n of ['Duo1', 'Duo2']) for (let k = 0; k < 4; k++) { con(`damage ${n} 1000 minecraft:player_attack by Tester`); await sleep(4200); if (B.Tester.has(/Victoire/)) break; }
    await sleep(3000); for (const b of all) log('  ', state(b), '||', news(b));
  });
  await step('retour au lobby', async () => { B.Tester.chat('/cf stop'); await sleep(3000); for (const b of all) log('  ', state(b), '||', news(b)); });
  await step('deuxieme partie', async () => {
    B.Tester.chat('/cf start'); await sleep(1500); log('  start sans refaire les equipes ->', news(B.Tester));
    B.Tester.chat('/cf team create solo'); B.Trio2.chat('/cf team create solo'); await sleep(800);
    for (const n of ['Trio3', 'Duo1', 'Duo2', 'Solo1', 'Spec1']) B[n].chat('/cf team create solo'); await sleep(1200);
    B.Tester.chat('/cf start'); await sleep(2500); log('  start a 7 solitaires ->', news(B.Tester));
    for (let i = 0; i < 90 && !B.Tester.msgs.slice(since.Tester).some(m => /La partie commence/.test(m)); i++) await sleep(1000);
    await sleep(3000); for (const b of all) log('  ', state(b), '||', news(b));
    B.Tester.chat('/cf stop'); await sleep(2000);
  });
  log('FIN'); process.exit(0);
})();
