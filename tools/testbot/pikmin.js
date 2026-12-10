// Les Pikmin de Forest of Hope, en mode test, avec deux bots : Tester lance, Vic encaisse. Le lancer, l'accroche, les
// morsures, le lacher au bout de cinq secondes, la reprise au sol, l'ecrasement, l'eau, le jaune qui s'accroche en
// frolant, la portee. Usage : node pikmin.js   (serveur de test lance, voir tools/README.md)
const { sleep, log, con, mk } = require('./partie_lib');
const { Vec3 } = require('vec3');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|WARN|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const nameOf = it => { const c = (it.components || []).find(c => c.type === 'custom_name'); return c ? JSON.stringify(c.data) : it.customName ? JSON.stringify(it.customName) : ''; };
const stacks = (b, word) => b.inventory.items().filter(i => i.name === 'rabbit_hide' && nameOf(i).includes(word));
const count = (b, word) => stacks(b, word).reduce((n, i) => n + i.count, 0);
const counts = b => ['rouge', 'jaune', 'bleu'].map(w => w + ' ' + count(b, w)).join(', ');
const near = (b, pos, r, name) => Object.values(b.entities).filter(e => e.name === name && e.position.distanceTo(pos) <= r);
const r2 = v => Math.round(v * 100) / 100;
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };

(async () => {
  const T = await mk('Tester'); await sleep(500); const V = await mk('Vic'); await sleep(1500);
  for (const b of [T, V]) {
    b.bars = []; b.on('actionBar', m => { const t = m.toString(); if (b.bars[b.bars.length - 1] !== t) b.bars.push(t); });
    // Le mode test ouvre son menu : un vrai joueur ne lance rien menu ouvert, on le ferme.
    b.on('windowOpen', w => setTimeout(() => { try { b.closeWindow(w); } catch (e) {} }, 150));
  }
  let hp = 20; const hits = [];
  V.on('health', () => { if (Math.abs(V.health - hp) > 0.001) { hits.push(r2(V.health - hp)); log(`   Vic ${r2(hp)} -> ${r2(V.health)} (${r2(V.health - hp)})`); hp = V.health; } });
  con('op Tester'); con('op Vic'); await sleep(1500);
  T.chat('/cf test'); await sleep(2500); V.chat('/cf test'); await sleep(3000);
  log('Tester', T.entity.position.toString(), '| Vic', V.entity.position.toString(), '| mode', T.game.gameMode);
  log('   Tester :', T.msgs.slice(-3).join(' | ').slice(0, 300));
  const home = T.entity.position.clone();
  // (/tp depuis la console vise le monde de la console : on nomme celui du mode test)
  const place = async (b, x, y, z) => { con(`execute in minecraft:crossfight_test run tp ${b.username} ${x} ${y} ${z}`); await sleep(900); };
  // Sac vide puis /cf pikmin : rouges, jaunes et bleus prennent les trois premieres cases de la barre (aucun clic de fenetre).
  const SLOT = { rouge: 0, jaune: 1, bleu: 2 };
  const toss = async (word, at) => {
    const it = T.inventory.slots[36 + SLOT[word]]; if (!it || !nameOf(it).includes(word)) { log('!! plus de Pikmin', word, 'en barre'); return; }
    T.setQuickBarSlot(SLOT[word]); await sleep(200); await T.lookAt(at, true); await sleep(200); T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(270);
  };
  const front = home.offset(0, 0, 4);

  await step('/cf pikmin', async () => {
    con('clear Tester'); await sleep(600); T.chat('/cf pikmin'); await sleep(1200);
    log('   sac :', counts(T), '| tete', T.inventory.items().filter(i => i.name === 'player_head').map(i => nameOf(i)).join(' '));
    const it = stacks(T, 'rouge')[0]; log('   objet rouge :', it ? JSON.stringify(it.components || it.nbt).slice(0, 700) : '-');
  });

  await step('un rouge sur Vic : 5 morsures de 0,4 puis il lache', async () => {
    await place(V, front.x, front.y, front.z); hp = V.health; hits.length = 0;
    await toss('rouge', front.offset(0, 1.0, 0)); log('   lance, il reste', counts(T));
    await sleep(2500); log('   a 2,5 s : affichages pres de Vic', near(T, front.offset(0, 1, 0), 1.6, 'item_display').length, '| barre de Vic :', V.bars.slice(-1)[0]);
    await sleep(4500);
    log('   pertes de Vic :', hits.join(' '), '| total', r2(hits.reduce((a, b) => a + b, 0)));
    const idle = near(T, front, 1.6, 'interaction'); log('   au sol pres de Vic : zones de clic', idle.length, idle.map(e => e.position.toString()).join(' '), '| affichages', near(T, front, 1.6, 'item_display').length);
  });

  await step('son maitre le reprend en passant dessus', async () => {
    const idle = near(T, front, 1.6, 'interaction')[0]; if (!idle) { log('!! rien au sol'); return; }
    const before = count(T, 'rouge'); await place(T, idle.position.x, idle.position.y, idle.position.z); await sleep(700);
    log('   rouges', before, '->', count(T, 'rouge'), '| zones de clic restantes', near(T, front, 1.6, 'interaction').length);
    await place(T, home.x, home.y, home.z);
  });

  await step('un adversaire l\'ecrase d\'un coup ; son maitre ne lui fait rien', async () => {
    await toss('rouge', front.offset(0, 1.0, 0)); await sleep(6800);
    let idle = near(V, front, 1.6, 'interaction')[0]; if (!idle) { log('!! rien au sol'); return; }
    T.attack(near(T, front, 1.6, 'interaction')[0]); await sleep(700); log('   frappe par son maitre : zones de clic', near(T, front, 1.6, 'interaction').length);
    idle = near(V, front, 1.6, 'interaction')[0]; await V.lookAt(idle.position, true); V.attack(idle); await sleep(800);
    log('   frappe par Vic : zones de clic', near(T, front, 1.6, 'interaction').length, '| affichages', near(T, front, 1.6, 'item_display').length, '| barre de Tester :', T.bars.slice(-1)[0], '| rouges', count(T, 'rouge'));
  });

  await step('l\'eau : 2 rouges et 2 bleus, puis de l\'eau a ses pieds', async () => {
    hp = V.health; hits.length = 0;
    for (const w of ['rouge', 'rouge', 'bleu', 'bleu']) await toss(w, front.offset(0, 1.0, 0));
    await sleep(1300); log('   avant l\'eau : pertes', hits.join(' '), '| affichages', near(T, front.offset(0, 1, 0), 1.6, 'item_display').length, '| barre de Vic :', V.bars.slice(-1)[0]);
    con(`execute in minecraft:crossfight_test run setblock ${Math.floor(front.x)} ${Math.floor(front.y)} ${Math.floor(front.z)} water`); hits.length = 0; await sleep(2600);
    log('   dans l\'eau : pertes', hits.join(' '), '| zones de clic au sol', near(T, front, 2, 'interaction').length, '| barre de Vic :', V.bars.slice(-1)[0]);
    con(`execute in minecraft:crossfight_test run setblock ${Math.floor(front.x)} ${Math.floor(front.y)} ${Math.floor(front.z)} air`); await sleep(3500);
    log('   a la fin : zones de clic au sol', near(T, front, 2, 'interaction').length, '| pertes depuis l\'eau', hits.join(' '));
    for (const e of near(T, front, 2.5, 'interaction')) { await place(T, e.position.x, e.position.y, e.position.z); } await sleep(600);
    await place(T, home.x, home.y, home.z); log('   repris :', counts(T));
  });

  await step('le jaune s\'accroche en frolant (Vic a 0,95 bloc de la ligne), pas le rouge', async () => {
    await place(V, front.x + 0.95, front.y, front.z); hp = V.health; hits.length = 0;
    const before = new Set(Object.keys(T.entities));
    await toss('rouge', front.offset(0, 1.0, 0)); await sleep(3000); log('   rouge : pertes', hits.join(' ') || 'aucune');
    const landed = Object.values(T.entities).filter(e => !before.has(String(e.id)) && e.name === 'interaction');
    log('   le rouge est tombe a', landed.map(e => r2(e.position.distanceTo(home)) + ' blocs').join(' ') || '?');
    hits.length = 0; await toss('jaune', front.offset(0, 1.0, 0)); await sleep(3000); log('   jaune : pertes', hits.join(' ') || 'aucune');
    await sleep(3500);
  });

  await step('la portee a l\'horizontale : rouge, puis jaune', async () => {
    await place(V, home.x + 12, home.y, home.z - 12);
    for (const w of ['rouge', 'jaune']) {
      const before = new Set(Object.keys(T.entities));
      await toss(w, home.offset(0, 1.62, 60)); await sleep(3500);
      const landed = Object.values(T.entities).filter(e => !before.has(String(e.id)) && e.name === 'interaction');
      log('  ', w, ': tombe a', landed.map(e => r2(Math.hypot(e.position.x - home.x, e.position.z - home.z)) + ' blocs (y ' + r2(e.position.y - home.y) + ')').join(' ') || '? (hors de vue ou perdu)');
    }
  });

  await step('la deconnexion rend les Pikmin dehors', async () => {
    log('   avant :', counts(T)); T.quit(); await sleep(2500);
    const T2 = await mk('Tester'); await sleep(2500); log('   apres retour :', counts(T2), '| zones de clic en vue', Object.values(T2.entities).filter(e => e.name === 'interaction').length);
    T2.chat('/cf test'); await sleep(1500); T2.quit();
  });
  V.chat('/cf test'); await sleep(1500); V.quit(); await sleep(500);
  log('FIN'); process.exit(0);
})();
