// La depouille en vraie partie, avec deux bots (deux equipes d'un joueur) : Vic meurt, sa depouille est dans son
// hologramme ; Tester la prend, la donne a l'Oignon de Forest of Hope, lance les Pikmin sur Vic, les rappelle au
// sifflet ; Vic, lui, ne tire rien de sa propre depouille ; a sa derniere vie, elle tombe au sol. Il faut que le lieu soit pose sur la map du serveur de test (node pikmin_lieu.js
// d'abord). Usage : node pikmin_partie.js
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|WARN|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly|ViaVersion/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const flat = c => { if (c == null) return ''; if (typeof c === 'string') return c; if (c.type && c.value !== undefined) return flat(c.value); if (Array.isArray(c)) return c.map(flat).join(''); return flat(c.text ?? '') + flat(c[''] ?? '') + flat(c.extra ?? ''); };
const nameOf = it => { const c = ((it && it.components) || []).find(c => c.type === 'custom_name'); return c ? flat(c.data) : ''; };
const pik = b => b.inventory.items().filter(i => i.name === 'rabbit_hide').map(i => nameOf(i) + ' x' + i.count).join(', ') || 'aucun';
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };
const click = (b, e, dy) => { b._client.write('use_entity', { target: e.id, mouse: 2, sneaking: false, hand: 0, x: 0, y: dy, z: 0 }); b._client.write('use_entity', { target: e.id, mouse: 0, sneaking: false, hand: 0 }); };

(async () => {
  const T = await mk('Tester'); await sleep(500); const V = await mk('Vic'); await sleep(1500);
  con('op Tester'); await sleep(1000);
  const since = {}; const news = b => { const m = b.msgs.slice(since[b.username] || 0); since[b.username] = b.msgs.length; return m.join(' | ').slice(0, 900); };
  for (const b of [T, V]) {
    b.bars = []; const bar = t => { if (t && b.bars[b.bars.length - 1] !== t) b.bars.push(t); };
    b._client.on('system_chat', d => { if (d.isActionBar) bar(flat(d.content)); }); b._client.on('action_bar', d => bar(flat(d.text)));
  }
  const lastBar = b => b.bars[b.bars.length - 1] || '-';
  let spot = null;      // ou se tenir pour cliquer sur l'Oignon
  let hp = 20; V.on('health', () => { if (V.health < hp - 0.001 && V.health > 0) log(`   Vic ${hp.toFixed(1)} -> ${V.health.toFixed(1)} (${(V.health - hp).toFixed(2)})`); hp = V.health; });

  await step('lancement de la partie', async () => {
    T.chat('/cf stop'); await sleep(4000); news(T); T.msgs.length = 0; since.Tester = 0;      // une partie restee ouverte
    T.chat('/cf team create solo'); await sleep(600); V.chat('/cf team create solo'); await sleep(800);
    T.chat('/cf start'); await sleep(2000); log('   start ->', news(T).slice(-300));
    T.chat('/cf perso yuki'); V.chat('/cf perso shoja'); await sleep(800);      // sinon ils sont tires au sort
    for (let i = 0; i < 150 && !T.has(/La partie commence/); i++) await sleep(1000);
    log('   commence :', T.has(/La partie commence/), '| Tester', T.entity.position.floored().toString(), '| Vic', V.entity.position.floored().toString());
    // La map du serveur de test sert plusieurs fois : ce qu'une partie d'avant a laisse au sol pres de l'Oignon (des
    // depouilles, justement) fausserait la suite. On l'enleve depuis la console, sans deplacer personne.
    const map = ((fs.readFileSync(srv, 'utf8').match(/\(\[minecraft:crossfight_map_\w+\]/g) || []).pop() || '').slice(2, -1);
    const at = T.msgs.join('\n').match(/Forest of hope[^\n]* en (-?\d+) (-?\d+)/i);
    if (map && at) {
      const x = +at[1], z = +at[2], area = `${x - 40} ${z - 40} ${x + 40} ${z + 40}`, inMap = c => con(`execute in ${map} run ${c}`);
      inMap('forceload add ' + area); await sleep(2500); inMap(`kill @e[type=item,x=${x},y=64,z=${z},distance=..120]`); await sleep(500); inMap('forceload remove ' + area);
    } else log('   (pas de nettoyage du sol : map', map || '?', '| lieu', at ? at[0] : '?', ')');
    await sleep(31000);      // l'invincibilite du depart
    for (const b of [T, V]) { if (b.currentWindow) b.closeWindow(b.currentWindow); }
    news(T); news(V);
  });
  if (!T.has(/La partie commence/)) { log('!! la partie n\'a pas commence'); T.chat('/cf stop'); await sleep(1000); process.exit(1); }

  let died = null;
  // Vic meurt de la main de Tester. Certains personnages survivent une fois a un coup fatal (Yuki tient quinze secondes
  // a un demi-coeur) : on recommence alors.
  const kill = async () => {
    for (let n = 0; n < 3; n++) {
      const from = V.msgs.length;
      con('damage Vic 1000 minecraft:player_attack by Tester'); await sleep(5000);
      if (V.msgs.slice(from).some(m => /Tu es mort|derni.re vie/.test(m))) return true;
      log('   (Vic a survecu :', V.msgs.slice(from).join(' | ').slice(0, 120), ') on recommence dans 16 s'); await sleep(16000);
    }
    log('!! Vic ne meurt pas'); return false;
  };
  await step('Vic meurt (il lui reste des vies) : sa depouille est dans son hologramme', async () => {
    died = V.entity.position.clone();
    await kill();
    log('   Vic :', news(V).slice(0, 400)); log('   Tester :', news(T).slice(0, 300));
    T.chat(`/tp Tester ${died.x.toFixed(2)} ${died.y.toFixed(2)} ${(died.z + 1.5).toFixed(2)}`); await sleep(2500);
    const parts = Object.values(T.entities).filter(e => (e.name === 'mannequin' || e.name === 'interaction') && e.position.distanceTo(died) < 3);
    log('   pres du lieu de la mort :', parts.map(e => e.name).join(' ') || 'rien');
    let win = null; T.once('windowOpen', w => { win = w; });
    for (const e of parts) { if (win) break; click(T, e, 1.0); await sleep(700); }
    if (!win) { log('!! l\'hologramme ne s\'ouvre pas | barre/chat :', news(T)); return; }
    const loot = win.slots.slice(0, win.inventoryStart).map((i, k) => i && !/glass/.test(i.name) ? k + ':' + i.name + (nameOf(i) ? '(' + nameOf(i) + ')' : '') : null).filter(Boolean);
    log('   butin de l\'hologramme :', loot.join(' ') || 'vide');
    const k = win.slots.findIndex((i, n) => i && n < win.inventoryStart && i.name === 'player_head');
    if (k < 0) { log('!! pas de depouille dans le butin'); T.closeWindow(win); return; }
    await T.clickWindow(k, 0, 1); await sleep(600); T.closeWindow(win); await sleep(600);
    log('   prise :', T.inventory.items().filter(i => i.name === 'player_head').map(nameOf).join(' ') || 'RIEN');
  });

  await step('Vic ne peut rien faire de sa propre depouille ; Tester la change en Pikmin', async () => {
    T.chat('/cf quete tp forest_of_hope'); await sleep(4000); news(T);
    const onion = T.nearestEntity(e => e.name === 'interaction');
    if (!onion) { log('!! pas d\'Oignon en vue'); return; }
    spot = T.entity.position.clone();
    click(T, onion, 0.5); await sleep(1500);
    log('   Tester :', news(T), '| sac :', pik(T), '| tete', T.inventory.items().filter(i => i.name === 'player_head').length);
  });

  await step('les Pikmin lances sur Vic, en partie', async () => {
    // une ligne degagee a partir de Tester : quatre blocs d'air a hauteur de pieds et de tete, et un sol au bout
    const here = T.entity.position.floored().offset(0.5, 0, 0.5);
    const free = (x, y, z) => { const b = T.blockAt(here.offset(x, y, z)); return b && b.boundingBox === 'empty' && !/water|lava/.test(b.name); };
    const dir = [[0, 1], [1, 0], [0, -1], [-1, 0]].find(([dx, dz]) => [1, 2, 3, 4].every(d => free(dx * d, 0, dz * d) && free(dx * d, 1, dz * d)) && !free(dx * 4, -1, dz * 4));
    if (!dir) { log('!! pas de ligne degagee autour de', here.toString()); return; }
    const there = here.offset(dir[0] * 4, 0, dir[1] * 4);
    T.chat(`/tp Tester ${here.x.toFixed(2)} ${here.y.toFixed(2)} ${here.z.toFixed(2)}`); await sleep(700);
    T.chat(`/tp Vic ${there.x.toFixed(2)} ${there.y.toFixed(2)} ${there.z.toFixed(2)}`); await sleep(1500); hp = V.health;
    const n = T.inventory.items().filter(i => i.name === 'rabbit_hide').reduce((a, i) => a + i.count, 0);
    for (let k = 0; k < 9; k++) {
      let it = T.inventory.slots[36 + k]; if (!it || it.name !== 'rabbit_hide') continue;
      T.setQuickBarSlot(k); await sleep(200); await T.lookAt(there.offset(0, 1.0, 0), true); await sleep(200);
      while ((it = T.inventory.slots[36 + k]) && it.name === 'rabbit_hide') { T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(300); }
    }
    log('   lances :', n - T.inventory.items().filter(i => i.name === 'rabbit_hide').reduce((a, i) => a + i.count, 0), 'sur', n, '(ceux de la barre) | pv de Vic', hp.toFixed(1)); await sleep(7000);
    log('   apres 7 s : pv de Vic', V.health.toFixed(1), '| Vic :', news(V).slice(0, 200));
    // le sifflet, en partie : la quete finie le donne, un coup rappelle les Pikmin poses au sol
    T.chat('/cf quete lancer forest_of_hope'); await sleep(2000); T.chat('/cf quete finir forest_of_hope'); await sleep(3500);
    for (const b of [T, V]) { if (b.currentWindow) b.closeWindow(b.currentWindow); }
    const ground = () => Object.values(T.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(there) < 2.5).length;
    const w = [0, 1, 2, 3, 4, 5, 6, 7, 8].find(k => { const it = T.inventory.slots[36 + k]; return it && it.name === 'disc_fragment_5'; });
    log('   quete finie :', news(T).slice(-260), '| sifflet en case', w === undefined ? 'AUCUNE (' + (T.inventory.items().some(i => i.name === 'disc_fragment_5') ? 'dans le sac' : 'absent') + ')' : w, '| au sol', ground(), '| en sac', pik(T));
    if (w !== undefined) {
      T.setQuickBarSlot(w); await sleep(250); T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(400);
      log('   coup de sifflet :', lastBar(T)); await sleep(3000);
      log('   apres le sifflet : au sol', ground(), '| en sac', pik(T));
    }
    // son maitre reprend a pied ceux qui restent
    for (const e of Object.values(T.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(there) < 2.5)) { T.chat(`/tp Tester ${e.position.x.toFixed(2)} ${e.position.y.toFixed(2)} ${e.position.z.toFixed(2)}`); await sleep(900); }
    log('   repris :', pik(T));
  });

  await step('la derniere vie : la depouille tombe au sol', async () => {
    // (un joueur qui vient de reapparaitre est protege quelques secondes : on laisse passer douze secondes entre deux morts)
    for (let k = 0; k < 2; k++) {
      await sleep(12000); news(V); news(T);
      T.chat('/tp Tester Vic'); await sleep(1500); T.chat('/tp Tester ~ ~ ~3'); await sleep(1500); died = V.entity.position.clone();
      await kill();
      log('   mort', k + 2, ': Vic :', news(V).slice(0, 320));
      if (k === 0 && spot) {      // il lui reste une vie : sa depouille est dans son hologramme, il la reprend et la porte a l'Oignon
        await sleep(3000); for (const b of [T, V]) { if (b.currentWindow) b.closeWindow(b.currentWindow); }
        T.chat(`/tp Vic ${died.x.toFixed(2)} ${died.y.toFixed(2)} ${(died.z + 1.2).toFixed(2)}`); await sleep(2500);
        let win = null; const onWin = x => { win = x; }; V.once('windowOpen', onWin);
        for (const e of Object.values(V.entities).filter(e => (e.name === 'mannequin' || e.name === 'interaction') && e.position.distanceTo(died) < 3)) { if (win) break; click(V, e, 1.0); await sleep(700); }
        if (win) { const n = win.slots.findIndex((i, m) => i && m < win.inventoryStart && i.name === 'player_head'); if (n >= 0) { await V.clickWindow(n, 0, 1); await sleep(600); } V.closeWindow(win); await sleep(600); }
        else V.removeListener('windowOpen', onWin);
        log('   Vic devant son hologramme : fenetre', !!win, '| tete en sac :', V.inventory.items().filter(i => i.name === 'player_head').map(nameOf).join(' ') || 'aucune', '|', news(V).slice(0, 200), '| barre :', lastBar(V));
        T.chat(`/tp Vic ${spot.x.toFixed(2)} ${spot.y.toFixed(2)} ${spot.z.toFixed(2)}`); await sleep(2500);
        const onion = V.nearestEntity(e => e.name === 'interaction');
        if (onion) { click(V, onion, 0.5); await sleep(1500); log('   Vic donne sa propre depouille a l\'Oignon :', lastBar(V), '|', news(V).slice(0, 200), '| Pikmin de Vic :', pik(V), '| tete gardee', V.inventory.items().filter(i => i.name === 'player_head').length); }
        else log('!! Vic ne voit pas l\'Oignon');
      }
    }
    const drops = Object.values(T.entities).filter(e => e.name === 'item' && e.position.distanceTo(died) < 8).map(e => { try { const it = e.getDroppedItem(); return it ? it.name + (nameOf(it) ? '(' + nameOf(it) + ')' : '') : '?'; } catch (x) { return '?'; } });
    log('   au sol, la ou il est tombe :', drops.join(' ') || 'rien', '| ramasse par Tester :', T.inventory.items().filter(i => i.name === 'player_head').map(nameOf).join(' ') || 'rien');
    log('   Tester :', news(T).slice(0, 400));
  });

  T.chat('/kill @e[type=item]'); await sleep(500);      // rien ne reste au sol pour le passage suivant
  T.chat('/cf stop'); await sleep(3000); log('fin :', news(T).slice(0, 300), '| Pikmin encore en sac de Tester :', pik(T));
  T.quit(); V.quit(); await sleep(600); log('FIN'); process.exit(0);
})();
