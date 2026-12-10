// Forest of Hope, hors partie, avec un bot admin : l'Oignon change une depouille en Pikmin, un clic sur Anna ne lance
// pas le Pikmin tenu en main, la quete finie donne le sifflet, et le sifflet rappelle les Pikmin poses au sol.
// Il faut que le lieu soit installe sur le serveur de test (/cf structure liste). Usage : node pikmin_lieu.js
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
const nameOf = it => { const c = (it.components || []).find(c => c.type === 'custom_name'); return c ? flat(c.data) : ''; };
const loreOf = it => { const c = (it.components || []).find(c => c.type === 'lore'); return c ? c.data.map(flat).join(' / ') : ''; };
const count = (b, word) => b.inventory.items().filter(i => i.name === 'rabbit_hide' && nameOf(i).includes(word)).reduce((n, i) => n + i.count, 0);
const counts = b => ['rouge', 'jaune', 'bleu'].map(w => w + ' ' + count(b, w)).join(', ');
const total = b => count(b, 'rouge') + count(b, 'jaune') + count(b, 'bleu');
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };

(async () => {
  const T = await mk('Tester'); await sleep(1500); con('op Tester'); await sleep(1000);
  T.on('windowOpen', w => setTimeout(() => { try { T.closeWindow(w); } catch (e) {} }, 150));
  T.bars = []; const bar = t => { if (t && T.bars[T.bars.length - 1] !== t) T.bars.push(t); };
  T._client.on('system_chat', d => { if (d.isActionBar) bar(flat(d.content)); });
  T._client.on('action_bar', d => bar(flat(d.text)));
  let n = 0; const news = () => { const m = T.msgs.slice(n); n = T.msgs.length; return m.join(' | ').slice(0, 1400); };
  const lastBar = () => T.bars[T.bars.length - 1] || '-';
  const slotOf = pred => { for (let k = 0; k < 9; k++) { const it = T.inventory.slots[36 + k]; if (it && pred(it)) return k; } return -1; };
  const hold = async pred => { const k = slotOf(pred); if (k < 0) return false; T.setQuickBarSlot(k); await sleep(200); return true; };
  const use = async () => { T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(300); };
  // Le clic droit sur une entite, comme le vrai client : "interact at" (avec le point vise) puis "interact". A travers
  // ViaBackwards vers un serveur 26.x, seul le premier arrive.
  const click = (e, dy) => { T.activateEntityAt(e, e.position.offset(0, dy, 0)); T.activateEntity(e); };

  T.chat('/cf test forest_of_hope');
  for (let i = 0; i < 120 && !T.has(/Te voil/); i++) await sleep(1000);
  await sleep(2500); log('arrive :', T.entity.position.toString(), '|', news().slice(-260));
  const here = T.entity.position.clone();
  const anna = T.nearestEntity(e => e.name === 'mannequin'), onion = T.nearestEntity(e => e.name === 'interaction');
  log('Anna', anna && anna.position.toString(), '| Oignon', onion && onion.position.toString());
  if (!anna || !onion) { log('!! pas de lieu ici'); process.exit(1); }

  await step('l\'Oignon : une depouille d\'adversaire devient 2 a 5 Pikmin', async () => {
    con('clear Tester'); await sleep(600); T.chat('/cf pikmin'); await sleep(1200); news();
    const before = total(T); T.setQuickBarSlot(8); await sleep(200);
    await T.lookAt(onion.position.offset(0, 0.5, 0), true); click(onion, 0.5); await sleep(1200);
    log('   Pikmin', before, '->', total(T), '(' + counts(T) + ') | tete restante', T.inventory.items().filter(i => i.name === 'player_head').length, '|', news());
    click(onion, 0.5); await sleep(900); log('   sans depouille :', lastBar(), '| Pikmin', total(T));
  });

  await step('un clic sur Anna avec un Pikmin en main ne le lance pas', async () => {
    await hold(i => nameOf(i).includes('rouge')); const before = count(T, 'rouge');
    await T.lookAt(anna.position.offset(0, 1.4, 0), true);
    // comme le vrai client : le clic sur l'entite, puis le meme clic "dans le vide", dans cet ordre (les paquets a la
    // main : activateEntity attend la fin du regard et partirait apres use_item)
    T._client.write('use_entity', { target: anna.id, mouse: 2, sneaking: false, hand: 0, x: 0, y: 1.4, z: 0 });
    T._client.write('use_entity', { target: anna.id, mouse: 0, sneaking: false, hand: 0 });
    T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(1500);
    log('   rouges', before, '->', count(T, 'rouge'), '|', news().slice(0, 300));
    await T.lookAt(here.offset(6, 0, 6), true); await use(); await sleep(1500);
    log('   lance seul (temoin) : rouges ->', count(T, 'rouge'), '| zones de clic en vue', Object.values(T.entities).filter(e => e.name === 'interaction').length - 1);
  });

  await step('la quete finie donne le sifflet', async () => {
    T.chat('/cf quete oublier forest_of_hope'); await sleep(800); news();
    T.chat('/cf quete lancer forest_of_hope'); await sleep(2500); log('   lancer :', news());
    T.chat('/cf quete finir forest_of_hope'); await sleep(3500); log('   finir :', news());
    const w = T.inventory.items().find(i => i.name === 'disc_fragment_5');
    log('   sifflet :', w ? nameOf(w) + ' | ' + loreOf(w) + ' | image ' + ((w.components || []).find(c => c.type === 'item_model') || {}).data : 'ABSENT');
    T.chat('/cf quete parler forest_of_hope'); await sleep(2500); log('   reparler :', news());
  });

  await step('le sifflet rappelle les Pikmin poses au sol', async () => {
    for (const [w, dx, dz] of [['rouge', 5, 2], ['jaune', -4, 5], ['bleu', 2, -6]]) { if (!await hold(i => nameOf(i).includes(w))) continue; await T.lookAt(here.offset(dx, 0, dz), true); await use(); }
    await sleep(2500); const out = Object.values(T.entities).filter(e => e.name === 'interaction').length - 1;
    log('   au sol :', out, '| en sac', counts(T));
    T.chat('/tp ~9 ~ ~9'); await sleep(1500);
    if (!await hold(i => i.name === 'disc_fragment_5')) { log('!! sifflet pas dans la barre'); return; }
    await use(); log('   coup de sifflet :', lastBar()); await sleep(2500);
    log('   apres :', counts(T), '| zones restantes', Object.values(T.entities).filter(e => e.name === 'interaction').length - 1);
    await use(); await sleep(600); log('   second coup tout de suite (5 s d\'attente) :', lastBar());
  });

  T.chat('/cf quete oublier forest_of_hope'); await sleep(1500); log('quete oubliee :', news().slice(0, 300), '| sifflet encore la ?', !!T.inventory.items().find(i => i.name === 'disc_fragment_5'));
  await sleep(1500); log('une seconde apres :', !!T.inventory.items().find(i => i.name === 'disc_fragment_5'), '|', news().slice(0, 200), '|', lastBar());
  con('clear Tester'); await sleep(500); T.quit(); await sleep(500);
  log('FIN'); process.exit(0);
})();
