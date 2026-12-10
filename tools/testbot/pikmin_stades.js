// Les stades des Pikmin (feuille, bourgeon, fleur), en mode test, avec deux bots : Tester lance, Vic encaisse. La
// morsure double a chaque stade ; cinq rouges a feuille qui ont inflige 10 coeurs font un bourgeon ; des bourgeons qui
// en ont inflige 20 font une fleur. Usage : node pikmin_stades.js [numeros d'etapes, ex. 4]   (serveur de test lance,
// voir tools/README.md)
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|WARN|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const flat = c => { if (c == null) return ''; if (typeof c === 'string') return c; if (c.type && c.value !== undefined) return flat(c.value); if (Array.isArray(c)) return c.map(flat).join(''); return flat(c.text ?? '') + flat(c[''] ?? '') + flat(c.extra ?? ''); };
const comp = (it, type) => ((it && it.components) || []).find(c => c.type === type);
const nameOf = it => { const c = comp(it, 'custom_name'); return c ? flat(c.data) : ''; };
const bag = b => b.inventory.items().filter(i => i.name === 'rabbit_hide').map(i => nameOf(i) + ' x' + i.count).join(', ') || 'aucun';
const near = (b, pos, r, name) => Object.values(b.entities).filter(e => e.name === name && e.position.distanceTo(pos) <= r);
const r2 = v => Math.round(v * 100) / 100;
const only = process.argv.slice(2).map(Number); let stepNo = 0;
const step = async (tag, f) => { if (only.length && !only.includes(++stepNo)) return; log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };

(async () => {
  const T = await mk('Tester'); await sleep(500); const V = await mk('Vic'); await sleep(1500);
  for (const b of [T, V]) b.on('windowOpen', w => setTimeout(() => { try { b.closeWindow(w); } catch (e) {} }, 150));      // le menu du mode test
  let hp = 20; const hits = [];
  V.on('health', () => { if (V.health < hp - 0.001) hits.push(r2(V.health - hp)); hp = V.health; });
  con('op Tester'); con('op Vic'); await sleep(1500);
  // /cf test bascule : un bot expulse en plein essai y est encore a son retour, et la commande l'en ferait sortir
  const enter = async b => { for (let k = 0; k < 2; k++) { const at = b.msgs.length; b.chat('/cf test'); await sleep(2500); if (b.msgs.slice(at).some(m => /Mode test activ/.test(m))) return true; } return false; };
  for (const b of [T, V]) if (!await enter(b)) log('!!', b.username, "n'est pas entre en mode test :", b.msgs.slice(-3).join(' | '));
  await sleep(500);
  const home = T.entity.position.clone(), front = home.offset(0, 0, 4);
  const place = async (b, x, y, z) => { con(`execute in minecraft:crossfight_test run tp ${b.username} ${x} ${y} ${z}`); await sleep(900); };
  let n = 0; const news = () => { const m = T.msgs.slice(n); n = T.msgs.length; return m.filter(x => /Pikmin/.test(x)).join(' | ') || '-'; };
  // la case de la barre ou est ce Pikmin (son nom exact), ou -1
  const slotOf = name => { for (let k = 0; k < 9; k++) { const it = T.inventory.slots[36 + k]; if (it && it.name === 'rabbit_hide' && nameOf(it) === name) return k; } return -1; };
  const toss = async (name, times) => {
    const k = slotOf(name); if (k < 0) { log('!! pas de', name, 'en barre :', bag(T)); return 0; }
    T.setQuickBarSlot(k); await sleep(200); await T.lookAt(front.offset(0, 1.0, 0), true); await sleep(200);
    let done = 0;
    for (; done < times; done++) { const it = T.inventory.slots[36 + k]; if (!it || nameOf(it) !== name) break; T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(300); }
    return done;
  };
  const heal = async () => { con('effect give Vic minecraft:instant_health 1 20'); await sleep(700); hp = V.health; hits.length = 0; };
  // son maitre reprend ceux qui sont tombes aux pieds de Vic : ils reviennent a qui passe a un bloc et demi (un seul
  // aller-retour, a cote de Vic et de l'autre cote : un bot teleporte dans un autre joueur se fait expulser)
  const fetch = async () => {
    for (const dz of [-0.7, 0.7]) { if (!near(T, front, 3, 'interaction').length) break; await place(T, front.x, front.y, front.z + dz); await sleep(700); }
    await place(T, home.x, home.y, home.z);
  };
  const kit = async stage => { con('clear Tester'); await sleep(600); T.chat('/cf pikmin' + (stage ? ' ' + stage : '')); await sleep(1200); news(); };
  await place(V, front.x, front.y, front.z);

  await step('/cf pikmin fleur : un rouge a fleur mord de 1,6 (0,8 coeur)', async () => {
    await kit('fleur'); log('   sac :', bag(T));
    const it = T.inventory.slots[36 + slotOf('Pikmin rouge à fleur')];
    log('   brille :', it ? JSON.stringify((comp(it, 'enchantment_glint_override') || {}).data) : '?', '| image', it ? (comp(it, 'item_model') || {}).data : '?');
    await heal(); await toss('Pikmin rouge à fleur', 1); await sleep(6800);
    log('   pertes de Vic :', hits.join(' '), '| total', r2(hits.reduce((a, b) => a + b, 0)));
    await fetch(); log('   repris :', bag(T));
  });

  await step('/cf pikmin bourgeon : un bleu a bourgeon mord de 0,2 (0,1 coeur)', async () => {
    await kit('bourgeon'); log('   sac :', bag(T));
    await heal(); await toss('Pikmin bleu à bourgeon', 1); await sleep(6800);
    log('   pertes de Vic :', hits.join(' '), '| total', r2(hits.reduce((a, b) => a + b, 0)));
    await fetch();
  });

  await step('cinq rouges a feuille : 10 coeurs infliges en deux lancers de cinq, un bourgeon', async () => {
    await kit(''); log('   sac :', bag(T));
    for (let v = 1; v <= 2; v++) {
      await heal(); const sent = await toss('Pikmin rouge', 5); await sleep(7200);
      log('   volee', v, ':', sent, 'lances | Vic perd', r2(-hits.reduce((a, b) => a + b, 0)), '| chat :', news());
      await fetch(); log('   repris :', bag(T));
    }
    await heal(); const sent = await toss('Pikmin rouge à bourgeon', 1); await sleep(6800);
    log('   le bourgeon seul (' + sent + ' lance) : pertes', hits.join(' '));
    await fetch(); log('   repris :', bag(T));
  });

  await step('quatre rouges a bourgeon : 20 coeurs infliges en trois lancers, une fleur', async () => {
    await kit('bourgeon'); log('   sac :', bag(T));
    for (let v = 1; v <= 3; v++) {
      await heal(); const sent = await toss('Pikmin rouge à bourgeon', 4); await sleep(7200);
      log('   volee', v, ':', sent, 'lances | Vic perd', r2(-hits.reduce((a, b) => a + b, 0)), '| chat :', news());
      await fetch(); log('   repris :', bag(T));
    }
    await heal(); const sent = await toss('Pikmin rouge à fleur', 1); await sleep(6800);
    log('   la fleur seule (' + sent + ' lance) : pertes', hits.join(' '), '| chat :', news());
    await fetch(); log('   repris :', bag(T));
  });

  T.chat('/cf test'); await sleep(1500); V.chat('/cf test'); await sleep(1500); T.quit(); V.quit(); await sleep(500);
  log('FIN'); process.exit(0);
})();
