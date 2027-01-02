// Eren dans une vraie partie, avec six bots : les sept titans confies aux adversaires, le vol d'un titan quand Eren prend
// une vie a un porteur (et rien quand le porteur tombe seulement a terre), le maximum de Rage qui grandit, l'Acharnement
// sur un porteur, puis le Titan et sa mort sans vie perdue. (Le dos du Titan Charrette s'essaie en mode test : eren_dos.js.)
// Le serveur de test doit etre au lobby. SIMLOG=/chemin/journal node eren_partie.js
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const nu = x => String(x).normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const flat = c => { if (c == null) return ''; if (typeof c === 'string') return c; if (c.type) return flat(c.value); if (Array.isArray(c)) return c.map(flat).join(''); return flat(c.text ?? '') + flat(c[''] ?? '') + flat(c.extra ?? ''); };
const B = {}; let all = [];
const since = {}; const news = b => { const n = b.msgs.slice(since[b.username] || 0); since[b.username] = b.msgs.length; return nu(n.join(' | ')).slice(0, 900); };
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };
const hotbar = b => b.inventory.slots.slice(36, 45).map(s => s ? s.name : '-').join(',');
(async () => {
  for (const n of ['Tester', 'Trio2', 'Trio3', 'Duo1', 'Duo2', 'Solo1']) { B[n] = await mk(n); await sleep(400); }
  all = Object.values(B); con('op Tester'); await sleep(1500);
  const T = B.Tester;
  const barres = {}; T._client.on('boss_bar', d => { if (d.action === 1) { delete barres[d.entityUUID]; return; } if (d.title !== undefined) barres[d.entityUUID] = nu(flat(d.title)); });
  const rage = () => Object.values(barres).find(t => /Rage/.test(t)) || '(pas de barre de Rage)';
  let bars = []; T._client.on('action_bar', p => bars.push(nu(flat(p.text ?? p))));
  const lastBar = re => { const b = bars.filter(x => re.test(x)).pop(); return b ? b.slice(0, 160) : '-'; };
  const trios = ['valorant', 'fire_emblem', 'earth_delta', 'rwby', 'unordinary'];
  await step('nouvelle map', async () => {
    T.chat('/cf regenere'); for (let i = 0; i < 150 && !all.some(b => b.has(/Nouvelle map prete|pas pu etre/i)); i++) await sleep(1000);
    await sleep(4000); log('  ', news(T).slice(-200));
  });
  await step('equipes et licence', async () => {
    for (const l of trios) { T.chat('/cf desactiver ' + l); await sleep(300); }
    T.chat('/cf setpvp 0'); await sleep(300);
    T.chat('/cf team create trio'); await sleep(600); B.Duo1.chat('/cf team create duo'); await sleep(600); B.Solo1.chat('/cf team create solo'); await sleep(600);
    B.Trio2.chat('/cf team join 1'); B.Trio3.chat('/cf team join 1'); B.Duo2.chat('/cf team join 2'); await sleep(1000);
    T.chat('/cf start'); await sleep(3000); log('  ', news(T).slice(-300));
  });
  await step('selection', async () => {
    T.chat('/cf perso eren'); await sleep(1000); log('  ', news(T).slice(-300));
    for (let i = 0; i < 120 && !T.has(/La partie commence/); i++) await sleep(1000);
    await sleep(3000);
    log('  Tester :', news(T));
    log('  barre de Tester :', hotbar(T), '|', rage());
    // (la premiere minute de la partie, personne ne peut etre blesse)
    await sleep(62000);
    for (const n of ['Duo1', 'Duo2', 'Solo1']) log('  ' + n + ' (ne doit rien savoir des titans) :', /titan/i.test(nu(B[n].msgs.join(' '))) ? 'PREVENU !' : 'rien sur les titans');
  });
  const kill = async (victim, by) => { con(`damage ${victim} 1000 minecraft:player_attack by ${by}`); await sleep(5000); };
  await step('une vie prise a Solo1 (seul : il meurt tout de suite)', async () => {
    await kill('Solo1', 'Tester'); log('  Tester :', news(T)); log('  ', rage()); log('  Solo1 :', news(B.Solo1).slice(0, 300));
  });
  await step('Duo1 tombe a terre (Duo2 est debout) : pas de vie perdue, pas de titan', async () => {
    con('tp Duo1 Duo2'); await sleep(1000);
    await kill('Duo1', 'Tester'); log('  Tester :', news(T) || '(rien)'); log('  ', rage()); log('  Duo1 :', news(B.Duo1).slice(0, 300));
  });
  await step('Duo1 acheve : une vie perdue, un titan', async () => {
    await kill('Duo1', 'Tester'); log('  Tester :', news(T) || '(rien)'); log('  ', rage()); log('  Duo1 :', news(B.Duo1).slice(0, 300));
  });
  await step('un kill qui n est pas le sien ne donne rien', async () => {
    await sleep(8000); await kill('Solo1', 'Trio2'); log('  Tester :', news(T) || '(rien)'); log('  ', rage());
  });
  await step('Acharnement sur Duo2 (porteur)', async () => {
    con('tp Tester Duo2'); await sleep(1500); T.setQuickBarSlot(0); await sleep(300);
    for (let i = 0; i < 3; i++) { const t = T.nearestEntity(e => e.username === 'Duo2'); if (!t) { log('  Duo2 invisible'); break; } await T.lookAt(t.position.offset(0, 1.5, 0), true); T.attack(t); await sleep(800); log('   coup', i + 1, ':', lastBar(/Acharnement/), '| Duo2', B.Duo2.health.toFixed(1)); }
  });
  await step('la Rage monte avec les coeurs perdus, et repart de zero', async () => {
    con('damage Tester 6 minecraft:magic'); await sleep(1500); log('  apres 6 de degats :', rage(), 'vie', T.health.toFixed(1));
  });
  await step('Titan (avec un titan vole, s il en a)', async () => {
    T.chat('/cf ult 100'); await sleep(500);
    const s = T.inventory.slots.slice(36, 45).findIndex(i => i && i.name === 'rotten_flesh'); T.setQuickBarSlot(s); await sleep(200); T.activateItem(); await sleep(6500);
    log('  Tester :', news(T)); log('  barre :', hotbar(T), '|', rage(), '| vie', T.health.toFixed(1));
  });
  await step('Titan frappe a mort, ses coequipiers debout a cote : a terre ou mort ?', async () => {
    con('tp Trio2 Tester'); await sleep(1500);
    await kill('Tester', 'Duo2'); log('  Tester :', news(T) || '(rien)'); log('  barre :', hotbar(T), '| vie', T.health.toFixed(1));
    con('tp Trio2 Duo1'); await sleep(1500);
  });
  await step('mort du Titan : aucune vie perdue, les cavaliers descendent', async () => {
    await kill('Tester', 'Duo2'); log('  Tester :', news(T)); log('  barre :', hotbar(T), '|', rage(), '| vie', T.health.toFixed(1));
  });
  await step('une vraie mort d Eren : la Rage repart de zero', async () => {
    con('damage Tester 6 minecraft:magic'); await sleep(1500); log('  avant :', rage());
    await kill('Tester', 'Duo2'); await sleep(9000); log('  Tester :', news(T).slice(0, 500)); log('  apres :', rage());
  });
  await step('fin', async () => {
    T.chat('/cf stop'); await sleep(2500); T.chat('/cf lobby'); await sleep(3000);
    for (const l of trios) { T.chat('/cf activer ' + l); await sleep(300); }
    T.chat('/cf setpvp 20'); await sleep(300); log('  ', news(T).slice(-300));
  });
  for (const b of all) b.quit(); setTimeout(() => process.exit(0), 800);
})();
setTimeout(() => { log('TIMEOUT'); process.exit(1); }, 560000);
