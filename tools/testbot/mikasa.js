// Mikasa, ses trois stances, sur un serveur de test : node mikasa.js
// (Les robots ne suivent pas les tractions : le vol du grappin et la ruee du Style Garde ne se verifient pas ici.)
// Chasse (Mille Entailles, Style Traque, Ombre de l'Echarpe Rouge, Dix Mille Lames), Harmonie (l'echarpe a un mannequin
// allie, Offrande du Coeur, Serment, Ombre Ackermann), Nihilite (clic accroupi sur l'echarpe en mode test : Plaies,
// Dernier Serment, Ombre Sans Echarpe), puis l'ultime.
const mineflayer = require('mineflayer');
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Tester', version: '1.21.10' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
let chat = []; bot.on('messagestr', m => chat.push(m));
let bars = []; bot._client.on('action_bar', p => bars.push(JSON.stringify(p).replace(/"[a-z_]+":/g, '').replace(/[^A-Za-z0-9%:.,()/ !|'\[\]-]/g, '')));
const lastBar = re => { const b = bars.filter(x => re.test(x)).pop(); return b ? b.slice(0, 200) : '-'; };
const lastChat = re => { const b = chat.filter(x => re.test(x)).pop(); return b ? b.slice(0, 160) : '-'; };
const mobs = () => Object.values(bot.entities).filter(e => e !== bot.entity && e.type !== 'player' && e.position.distanceTo(bot.entity.position) < 20 && /zombie|mannequin|husk|villager|armor/i.test(e.name || ''));
const nearest = () => mobs().sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position))[0];
const label = e => { try { return (JSON.stringify(e.metadata).match(/(\d+)\s*%/) || [])[1] + '%'; } catch (x) { return '?'; } };
const hotbar = () => bot.inventory.slots.slice(36, 45).map(s => s ? s.name + (s.count > 1 ? 'x' + s.count : '') : '-').join(',');
async function click(slot, ms) { bot.setQuickBarSlot(slot); await sleep(150); bot.activateItem(); await sleep(60); bot.deactivateItem(); await sleep(ms); }
async function sneakClick(slot, ms) { bot.setControlState('sneak', true); await sleep(250); await click(slot, 200); bot.setControlState('sneak', false); await sleep(ms); }
async function approach(e) { for (let i = 0; i < 30; i++) { const t = bot.entities[e.id]; if (!t || t.position.distanceTo(bot.entity.position) < 2.4) break; await bot.lookAt(t.position.offset(0, 1, 0), true); bot.setControlState('forward', true); await sleep(100); } bot.setControlState('forward', false); await sleep(150); }
// Au contact avant chaque coup : le recul eloigne le mannequin, et un coup hors de portee ne compte pas.
async function hit(e, n, gap) { bot.setQuickBarSlot(0); await sleep(150); for (let i = 0; i < n; i++) { const t = bot.entities[e.id]; if (!t) break; await approach(e); await bot.lookAt(t.position.offset(0, 1, 0), true); bot.attack(t); await sleep(gap); } }
bot.on('kicked', r => log('KICK', JSON.stringify(r).slice(0, 200)));
bot.on('error', e => log('ERR', e.message));
bot.once('spawn', async () => {
  await sleep(1500); bot.chat('/cf test'); await sleep(2500);
  bot.chat('/cf change mikasa'); await sleep(2500);
  // (deja en mode test : la commande en a fait sortir, on y retourne)
  if (!/diamond_sword/.test(hotbar())) { bot.chat('/cf test'); await sleep(2500); bot.chat('/cf change mikasa'); await sleep(2500); }
  bot.chat('/cf mannequin clear'); await sleep(600);
  log('MIKASA barre:', hotbar());
  // ---------------- Stance Chasse
  bot.chat('/cf mannequin'); await sleep(1200);
  let z = nearest(); log(' mannequin adverse:', z ? z.name + ' ' + z.position.toString() + ' ' + label(z) : '-');
  if (z) { await bot.lookAt(z.position.offset(0, 1, 0), true); bot.setControlState('forward', true); await sleep(900); bot.setControlState('forward', false); }
  z = nearest();
  await hit(z, 12, 750);
  log(' 12 coups -> barre:', lastBar(/Entailles/), '| annonce:', lastBar(/Mille Entailles/), '| vie mannequin', label(bot.entities[z.id] || z));
  await click(4, 1200); log(' Ombre de l Echarpe Rouge:', lastBar(/Ombre/));
  await sleep(1500); log(' ombre apres 1,5 s:', lastBar(/Flux|Ombre/));
  await click(4, 800); log(' ombre arretee:', lastBar(/arretee|Flux/));
  await click(3, 800); log(' Dix Mille Lames:', lastBar(/Dix Mille|Lames/), '| barre', lastBar(/Stance/));
  await hit(z, 6, 450); log(' 6 coups rapides -> ', lastBar(/Entailles/), '| vie mannequin', label(bot.entities[z.id] || z));
  bot.setControlState('back', true); await sleep(1200); bot.setControlState('back', false);
  await bot.lookAt((bot.entities[z.id] || z).position.offset(0, 1, 0), true); await click(1, 2000);
  log(' Style Traque (grappin sur le mannequin):', lastBar(/Style Traque/), '|', lastBar(/Entailles/));
  // ---------------- Stance Harmonie
  bot.chat('/cf mannequin allie'); await sleep(1500);
  log(' entites:', mobs().map(e => e.name + '@' + e.position.distanceTo(bot.entity.position).toFixed(1)).join(' '));
  await click(2, 1500); log(' echarpe donnee:', lastChat(/echarpe/), '| barre:', hotbar());
  log(' barre Harmonie:', lastBar(/Serment/), '|', lastBar(/Stance/));
  await sneakClick(3, 600); log(' Offrande, clic accroupi:', lastBar(/Offrande/), '| barre:', hotbar());
  await sneakClick(3, 600); await sneakClick(3, 600); await sneakClick(3, 600); log(' retour a 2 coeurs:', lastBar(/Offrande/), '| barre:', hotbar());
  const hp0 = bot.health; await click(3, 1200); log(' Offrande du Coeur: vie', hp0, '->', bot.health, '|', lastBar(/Serment/));
  bot.chat('/cf mannequin attaque'); await sleep(6000);
  log(' apres 6 s avec un mannequin qui attaque: vie', bot.health, '|', lastBar(/Serment/), '|', lastBar(/Flux/));
  await click(4, 1500); log(' Ombre Ackermann:', lastBar(/Ombre/));
  await click(4, 800); log(' ombre arretee:', lastBar(/arretee|Flux|assez/));
  await click(2, 1500); log(' echarpe reprise:', lastBar(/Stance/), '| barre:', hotbar());
  // ---------------- Stance Nihilite (mode test, sans coequipier)
  bot.chat('/cf mannequin clear'); await sleep(1000); bot.chat('/cf mannequin'); await sleep(1500);
  await sneakClick(2, 1500); log(' Nihilite:', lastChat(/Nihilite/), '| barre:', hotbar(), '|', lastBar(/Stance/));
  z = nearest();
  if (z) { await bot.lookAt(z.position.offset(0, 1, 0), true); bot.setControlState('forward', true); await sleep(700); bot.setControlState('forward', false); }
  const hp1 = bot.health; await hit(z, 6, 750);
  log(' 6 coups -> ', lastBar(/Plaies/), '| vie mannequin', label(bot.entities[z.id] || z), '| ma vie', hp1, '->', bot.health);
  await sleep(4500); log(' 4,5 s de saignement: vie mannequin', label(bot.entities[z.id] || z), '| ma vie', bot.health, '|', lastBar(/Plaies|Flux/));
  await click(3, 800); log(' Dernier Serment:', lastBar(/Dernier Serment/));
  await click(4, 3000); log(' Ombre Sans Echarpe (3 s):', lastBar(/Ombre/), '|', lastBar(/Plaies/));
  bot.setControlState('back', true); await sleep(900); bot.setControlState('back', false);
  await bot.lookAt((bot.entities[z.id] || z).position.offset(0, 1, 0), true); await click(1, 2000); log(' Style Deuil:', lastBar(/Style Deuil/));
  await click(8, 1500); log(' ultime:', lastChat(/Egale/));
  await sneakClick(2, 1500); log(' sortie de la Nihilite:', lastChat(/Chasse|Nihilite/), '| barre:', hotbar());
  log('messages rouges:', chat.filter(x => /seulement en Stance|Erreur/.test(x)).slice(-5).join(' / ') || 'aucun');
  bot.quit(); setTimeout(() => process.exit(0), 500);
});
