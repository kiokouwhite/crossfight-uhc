// Livai, sa refonte en canon de verre, sur un serveur de test : node livai.js
// Un Choix Sans Regret (corps, puis tete), L'Eveil Ackermann (sans Flux, arme, place, expire), Echo d'Acier (le drain,
// le coup en echo et son ejection : l'eloignement du mannequin toutes les 100 ms), les bras tranches contre un mannequin
// agressif (deux secondes sans coup recu), Le Plus Fort de l'Humanite (1 coeur, 100 de degats encaisses, retour a
// 10 coeurs) et le Style Predateur (le gaz rendu pres d'un adversaire).
const mineflayer = require('mineflayer');
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Tester', version: '1.21.10' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
let chat = []; bot.on('messagestr', m => chat.push(m));
let gas = null; bot._client.on('boss_bar', p => { if (p.health !== undefined) gas = p.health; });
let hurts = []; bot.on('health', () => hurts.push([((Date.now() - t0) / 1000).toFixed(2), bot.health.toFixed(2)]));
let bars = []; bot._client.on('action_bar', p => bars.push(JSON.stringify(p).replace(/"[a-z_]+":/g, '').replace(/[^A-Za-zÀ-ÿ0-9%:.,()/ !|'+\[\]-]/g, '')));
const lastBar = re => { const b = bars.filter(x => re.test(x)).pop(); return b ? b.slice(0, 220) : '-'; };
const lastChat = re => { const b = chat.filter(x => re.test(x)).pop(); return b ? b.slice(0, 200) : '-'; };
const mobs = () => Object.values(bot.entities).filter(e => e !== bot.entity && e.type !== 'player' && e.position.distanceTo(bot.entity.position) < 40 && !/display|item|arrow|orb|interaction|text/i.test(e.name || ''));
const nearest = () => mobs().sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position))[0];
const label = e => { try { return (JSON.stringify(e.metadata).match(/(\d+)\s*%/) || [])[1] + '%'; } catch (x) { return '?'; } };
const hotbar = () => bot.inventory.slots.slice(36, 45).map(s => s ? s.name : '-').join(',');
const hp = () => bot.health.toFixed(2);
async function click(slot, ms) { bot.setQuickBarSlot(slot); await sleep(200); bot.activateItem(); await sleep(60); bot.deactivateItem(); await sleep(ms); }
async function approach(e) { for (let i = 0; i < 40; i++) { const t = bot.entities[e.id]; if (!t || t.position.distanceTo(bot.entity.position) < 2.4) break; await bot.lookAt(t.position.offset(0, 1, 0), true); bot.setControlState('forward', true); await sleep(100); } bot.setControlState('forward', false); await sleep(150); }
async function hit(e) { bot.setQuickBarSlot(0); await sleep(200); const t = bot.entities[e.id]; await approach(e); await bot.lookAt(t.position.offset(0, 1, 0), true); bot.attack(t); }
bot.on('kicked', r => log('KICK', JSON.stringify(r).slice(0, 200)));
bot.on('error', e => log('ERR', e.message));
bot.once('spawn', async () => {
  await sleep(2000); bot.chat('/cf test'); await sleep(2500);
  bot.chat('/cf change livai'); await sleep(2500);
  if (!/diamond_sword/.test(hotbar())) { bot.chat('/cf test'); await sleep(2500); bot.chat('/cf change livai'); await sleep(2500); }
  // (le monde de test a sa propre difficulte : en paisible, le mannequin agressif n'apparait pas)
  bot.chat('/difficulty easy'); await sleep(400);
  bot.chat('/cf mannequin clear'); await sleep(600);
  log('barre:', hotbar(), '| vie', hp());
  const slots = bot.inventory.slots.slice(36, 45).map(s => s ? s.name : '-');
  const S = n => slots.indexOf(n);
  const CHOIX = S('prismarine_shard'), ECHO = S('flint'), EVEIL = S('echo_shard'), ULT = S('totem_of_undying'), ODM = S('arrow');
  log('emplacements', { CHOIX, ECHO, EVEIL, ULT, ODM });
  bot.chat('/cf mannequin'); await sleep(1500);
  let z = nearest(); log('mannequin', z ? z.name + ' ' + z.position.toString() + ' ' + label(z) : '-');
  // ---- Eveil sans Flux
  await click(EVEIL, 800); log('Eveil sans Flux:', lastBar(/Eveil|veil/));
  // ---- Un Choix Sans Regret : dans le corps, puis dans la tete
  await approach(z); z = nearest();
  bot.setControlState('back', true); await sleep(900); bot.setControlState('back', false); await sleep(300);
  z = nearest(); log('distance', z.position.distanceTo(bot.entity.position).toFixed(2), 'hauteur', z.height);
  await bot.lookAt(z.position.offset(0, 0.6, 0), true); let b = hp(), m = label(z);
  await click(CHOIX, 1500); z = nearest(); log('Choix corps: vie', b, '->', hp(), '| mannequin', m, '->', label(z), '|', lastBar(/Choix/), '| flux', lastBar(/Flux/));
  await bot.lookAt(z.position.offset(0, (z.height || 1.8) - 0.12, 0), true); b = hp(); m = label(z);
  await click(CHOIX, 1500); z = nearest(); log('Choix tete: vie', b, '->', hp(), '| mannequin', m, '->', label(z), '|', lastBar(/Choix/), '| flux', lastBar(/Flux/));
  // ---- Eveil a 6 Flux : yeux + bras
  await click(EVEIL, 600); log('Eveil arme:', lastBar(/veil/));
  m = label(z); await hit(z); await sleep(1200); z = nearest();
  log('Demembrement:', lastBar(/membrement/), '| mannequin', m, '->', label(z), '| flux', lastBar(/Flux/));
  // ---- Echo d'Acier
  await click(ECHO, 300); log('Echo allume:', lastBar(/Echo|cho/), 'vie', hp());
  z = nearest(); await approach(z); await hit(z); const tr = []; const a0 = bot.entities[z.id].position.clone();
  for (let i = 0; i < 16; i++) { await sleep(100); tr.push(bot.entities[z.id].position.distanceTo(a0).toFixed(2)); }
  log('Echo, eloignement du mannequin par 100 ms (le second elan arrive vers 500 ms):', tr.join(' '));
  await sleep(1500); log('Echo drain: vie', hp(), '| flux', lastBar(/Flux/));
  await click(ECHO, 600); log('Echo coupe:', lastBar(/Echo|cho/)); const h1 = hp(); await sleep(2200); log('plus de drain:', h1, '->', hp());
  // ---- Eveil expire
  await click(EVEIL, 500); log('Eveil arme:', lastBar(/veil/)); await sleep(31500); log('apres 31 s:', lastBar(/veil/), '| flux', lastBar(/Flux/));
  // ---- Ultime : 1 coeur, +9 Flux, immortel, puis 10 coeurs
  bot.chat('/cf mannequin clear'); await sleep(500);
  b = hp(); await click(ULT, 1200); log('Ultime: vie', b, '->', hp(), '|', lastChat(/Plus Fort/), '| barre', lastBar(/IMMORTEL|Flux/));
  bot.chat('/damage Tester 100'); await sleep(600); log('100 de degats pendant l ultime: vie', hp());
  await sleep(14000); log('fin ultime: vie', hp(), '|', lastBar(/10 c/));
  // ---- Bras tranches : 6 Flux (deux lames dans le vide), puis le coup arme sur un mannequin agressif
  await bot.look(0, 0.5, true); await click(CHOIX, 700); await click(CHOIX, 700); log('deux lames dans le vide: vie', hp());
  bot.chat('/cf mannequin attaque'); await sleep(2600); z = nearest();
  await click(EVEIL, 300); hurts = []; await hit(z); const th = ((Date.now() - t0) / 1000).toFixed(2); await sleep(5000);
  log('coup arme a ' + th + 's ; degats recus ensuite (2 s de trou attendues):', hurts.map(x => x.join('=')).join(' ') || 'aucun', '|', lastBar(/membrement/).slice(-90));
  bot.chat('/cf mannequin clear'); await sleep(600);
  // ---- Style Predateur : le gaz baisse sans adversaire, il est rendu pres d'un adversaire
  await bot.look(0, -0.12, true); await sleep(200);
  let g0 = gas; await click(ODM, 1600); log('grappin sans adversaire: gaz', g0, '->', gas); await sleep(3500);
  bot.chat('/cf mannequin'); await sleep(1500); z = nearest();
  await bot.lookAt(z.position.offset(0, 1, 0), true); g0 = gas; await click(ODM, 1600); log('grappin sur un adversaire: gaz', g0, '->', gas);
  log('messages:', chat.slice(-6).join(' // ').slice(0, 500));
  bot.quit(); setTimeout(() => process.exit(0), 500);
});
setTimeout(() => { log('TIMEOUT'); process.exit(1); }, 170000);
