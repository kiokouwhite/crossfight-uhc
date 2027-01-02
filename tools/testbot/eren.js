// Eren, son nouveau kit, sur un serveur de test : node eren.js [humain|titan|plaques|tout]
// (plaques : comme titan, avec la minute d'attente des plaques du Cuirasse)
// Humain : la Rage (les coeurs perdus, le maximum selon les titans), Se mordre la main (les 2 coeurs, la charge d'ultime,
// le refus a Rage pleine), Determination (le drain, la Regeneration, l'arret a vie pleine) et l'Acharnement (les degats
// coup apres coup sur un mannequin). Titan : les coeurs venus de la Rage, la taille, les objets, la Volee de pierres, la
// Morsure (3 coeurs sans diamant, l'armure affaiblie avec), les Pieux, la Forge, les plaques du Cuirasse, la regeneration
// du Charrette, le Cristal, puis la mort du Titan et l'explosion du Colossal.
const mineflayer = require('mineflayer');
const quoi = process.argv[2] || 'tout';
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Tester', version: '1.21.10' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const flat = c => { if (c == null) return ''; if (typeof c === 'string') return c; if (c.type) return flat(c.value); if (Array.isArray(c)) return c.map(flat).join(''); return flat(c.text ?? '') + flat(c[''] ?? '') + flat(c.extra ?? ''); };
const nu = x => String(x).normalize('NFD').replace(/[\u0300-\u036f]/g, '');
let chat = []; bot.on('messagestr', m => chat.push(nu(m)));
let elans = 0; bot._client.on('packet', (p, meta) => { if (/velocity/.test(meta.name) && p.entityId === bot.entity?.id) elans++; });
const barres = {}; bot._client.on('boss_bar', d => { if (d.action === 1) { delete barres[d.entityUUID]; return; } if (d.title !== undefined) barres[d.entityUUID] = nu(flat(d.title)); });
const rage = () => Object.values(barres).find(t => /Rage/.test(t)) || '(pas de barre de Rage)';
let bars = []; bot._client.on('action_bar', p => bars.push(nu(flat(p.text ?? p))));
const lastBar = re => { const b = bars.filter(x => re.test(x)).pop(); return b ? b.slice(0, 200) : '-'; };
const lastChat = re => { const b = chat.filter(x => re.test(x)).pop(); return b ? b.slice(0, 220) : '-'; };
const mobs = () => Object.values(bot.entities).filter(e => e !== bot.entity && e.type !== 'player' && e.position.distanceTo(bot.entity.position) < 60 && !/display|item|arrow|orb|interaction|text/i.test(e.name || ''));
const nearest = () => mobs().sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position))[0];
const hotbar = () => bot.inventory.slots.slice(36, 45).map(s => s ? s.name : '-').join(',');
const hp = () => bot.health.toFixed(2);
const slot = n => bot.inventory.slots.slice(36, 45).findIndex(s => s && s.name === n);
async function cmd(c, re, ms = 350) { chat = []; bot.chat(c); await sleep(ms); return re ? lastChat(re) : ''; }
async function attr(who, a) { const r = await cmd(`/attribute ${who} minecraft:${a} get`, /attribute|value/i); const m = r.match(/(-?[0-9.]+)\s*$/); return m ? Number(m[1]).toFixed(3) : r; }
async function zHealth() { const r = await cmd('/data get entity @e[type=!player,type=!item_display,type=!block_display,type=!text_display,type=!interaction,type=!item,type=!arrow,limit=1,sort=nearest] Health', /entity data/); return Number(r.replace(/.*data: /, '').replace('f', '')).toFixed(2); }
async function click(n, ms) { const s = slot(n); if (s < 0) { log('   (objet absent : ' + n + ')'); return false; } bot.setQuickBarSlot(s); await sleep(200); bot.activateItem(); await sleep(60); bot.deactivateItem(); await sleep(ms); return true; }
async function approach(e, d = 2.4) { for (let i = 0; i < 60; i++) { const t = bot.entities[e.id]; if (!t || t.position.distanceTo(bot.entity.position) < d) break; await bot.lookAt(t.position.offset(0, 1, 0), true); bot.setControlState('forward', true); await sleep(100); } bot.setControlState('forward', false); await sleep(150); }
async function hit(e) { const t = bot.entities[e.id]; await approach(e); await bot.lookAt(t.position.offset(0, 1, 0), true); bot.attack(t); }
async function vise(e, taille = 1) { const t = bot.entities[e.id].position.offset(0, 1, 0), o = bot.entity.position.offset(0, 1.62 * taille, 0); const dx = t.x - o.x, dy = t.y - o.y, dz = t.z - o.z; await bot.look(Math.atan2(-dx, -dz), Math.atan2(dy, Math.hypot(dx, dz)), true); await sleep(150); }
async function back(ms) { bot.setControlState('back', true); await sleep(ms); bot.setControlState('back', false); await sleep(300); }
bot.on('kicked', r => log('KICK', JSON.stringify(r).slice(0, 200)));
bot.on('error', e => log('ERR', e.message));

async function humain() {
  log('== HUMAIN ==');
  log('barre:', hotbar(), '| vie', hp(), '|', rage());
  // ---- la Rage : 2 coeurs perdus = 10 de Rage sans titan
  let b = hp(); await cmd('/damage Tester 4 minecraft:magic'); await sleep(1300); log('4 de degats magiques: vie', b, '->', hp(), '|', rage());
  // ---- Se mordre la main
  b = hp(); await cmd('/cf ult 0'); await click('redstone', 1300); log('Se mordre la main: vie', b, '->', hp(), '|', rage(), '|', lastBar(/mordre/));
  b = hp(); await click('redstone', 1300); log('...une seconde fois tout de suite (30 s):', b, '->', hp(), '|', lastBar(/mordre/));
  // ---- Determination : 5 de Rage par seconde, Resistance, Regeneration, arret a vie pleine
  await click('blaze_powder', 300); log('Determination allumee:', rage(), 'vie', hp());
  const suivi = []; for (let i = 0; i < 6; i++) { await sleep(1000); suivi.push(hp() + ' ' + rage().replace(/[^0-9/]/g, '')); }
  log('   vie et Rage par seconde:', suivi.join(' | '));
  log('   ', lastBar(/Determination/), '|', lastChat(/Determination/));
  // ---- Rage pleine : Se mordre la main refusee
  await cmd('/cf cooldown off');
  for (let i = 0; i < 8; i++) { await cmd('/damage Tester 6 minecraft:magic'); await sleep(600); await cmd('/cf heal'); await sleep(300); }
  log('apres 8 x 6 de degats:', rage(), 'vie', hp());
  b = hp(); bars = []; await click('redstone', 900); log('Se mordre la main a Rage pleine: vie', b, '->', hp(), '|', lastBar(/mordre/));
  // ---- /cf titan : le maximum grandit
  for (const t of ['colossal', 'bestial']) { await cmd('/cf titan ' + t); await sleep(300); }
  await sleep(1200); log('2 titans:', rage(), '|', lastChat(/Rage maximale/));
  await cmd('/damage Tester 4 minecraft:magic'); await sleep(1300); log('2 coeurs perdus avec 2 titans (6,4 x 2 attendus):', rage());
  // ---- Acharnement : six coups sur le meme mannequin
  await cmd('/cf heal'); await cmd('/cf mannequin clear'); await cmd('/cf mannequin'); await sleep(1500);
  let z = nearest(); bot.setQuickBarSlot(0); await sleep(300);
  const coups = []; let v = await zHealth();
  for (let i = 0; i < 7; i++) { await hit(z); await sleep(900); const n = await zHealth(); coups.push((v - n).toFixed(2) + ' [' + lastBar(/Acharnement/).replace(/Acharnement /, '') + ']'); v = n; }
  log('Acharnement, degats des 7 coups:', coups.join(' '));
  await sleep(5500); await hit(z); await sleep(900); log('apres 5,5 s sans frapper:', lastBar(/Acharnement/));
}

async function titan() {
  log('== TITAN ==');
  await cmd('/cf cooldown off'); await cmd('/cf heal'); await cmd('/cf mannequin clear');
  await cmd('/cf titan tous'); await sleep(800);
  for (let i = 0; i < 3; i++) { await cmd('/damage Tester 8 minecraft:magic'); await sleep(600); await cmd('/cf heal'); await sleep(300); }
  await sleep(800); log('avant ultime:', rage(), 'vie', hp(), '| barre', hotbar(), '| attaque', await attr('Tester', 'attack_damage'));
  log('   vie max', await attr('Tester', 'max_health'), 'taille', await attr('Tester', 'scale'), 'vitesse', await attr('Tester', 'movement_speed'));
  await click('rotten_flesh', 6000);
  log('apres ultime: vie', hp(), '|', rage(), '| barre', hotbar());
  log('   vie max', await attr('Tester', 'max_health'), 'taille', await attr('Tester', 'scale'), 'vitesse', await attr('Tester', 'movement_speed'), 'attaque', await attr('Tester', 'attack_damage'));
  log('   ', lastChat(/Rage \(/), '|', lastChat(/Titan Assaillant/));
  // ---- Charrette : un demi-coeur toutes les 2 secondes
  await cmd('/damage Tester 10 minecraft:magic'); await sleep(500); let b = hp(); await sleep(6200); log('Charrette, 6 s de regeneration:', b, '->', hp());
  // ---- Volee de pierres
  await cmd('/cf mannequin'); await sleep(1500); let z = nearest();
  await back(1800); z = nearest(); await vise(z, 2.5); let v = await zHealth();
  await click('cobblestone', 2200); let n = await zHealth(); log('Volee de pierres a', z.position.distanceTo(bot.entity.position).toFixed(1), 'blocs: mannequin', v, '->', n, '(2 par eclat)');
  // ---- Pieux
  await vise(z, 2.5); v = await zHealth(); bars = [];
  await click('anvil', 1500); n = await zHealth(); log('Pieux: mannequin', v, '->', n, '(6 attendus) |', lastBar(/Pieux/));
  // ---- Morsure sans diamant : 3 coeurs (un mannequin porte du diamant : on lui met du fer)
  const cible = '@e[type=!player,type=!item_display,type=!block_display,type=!text_display,type=!interaction,type=!item,type=!arrow,limit=1,sort=nearest]';
  for (const [c, m] of [['head', 'helmet'], ['chest', 'chestplate'], ['legs', 'leggings'], ['feet', 'boots']]) await cmd(`/item replace entity ${cible} armor.${c} with minecraft:iron_${m}`, null, 150);
  z = nearest(); await approach(z, 2.0); await vise(z, 2.5); v = await zHealth(); const d0 = z.position.distanceTo(bot.entity.position); elans = 0; bars = [];
  await click('bone', 1800); n = await zHealth(); z = nearest();
  log('Morsure sans diamant: distance', d0.toFixed(1), '->', z.position.distanceTo(bot.entity.position).toFixed(1), '| mannequin', v, '->', n, '(6 attendus) |', lastBar(/Machoire/));
  // ---- Morsure sur du diamant : l'armure ne vaut plus que du fer pendant 10 s
  await cmd(`/item replace entity ${cible} armor.chest with minecraft:diamond_chestplate`); await cmd(`/item replace entity ${cible} armor.head with minecraft:diamond_helmet`);
  await cmd(`/item replace entity ${cible} armor.legs with minecraft:iron_leggings`); await sleep(300);
  const a0 = await attr(cible, 'armor'), t0a = await attr(cible, 'armor_toughness');
  z = nearest(); await approach(z, 2.0); await vise(z, 2.5); v = await zHealth(); bars = [];
  await click('bone', 1800); n = await zHealth();
  log('Morsure sur du diamant: mannequin', v, '->', n, '(0 attendu) | armure', a0, '->', await attr(cible, 'armor'), '| robustesse', t0a, '->', await attr(cible, 'armor_toughness'), '|', lastBar(/Machoire/));
  await sleep(10500); log('   10 s plus tard: armure', await attr(cible, 'armor'), 'robustesse', await attr(cible, 'armor_toughness'));
  // ---- Bond dans le vide
  await cmd('/cf mannequin clear'); await cmd('/cf cooldown on'); await bot.look(bot.entity.yaw + Math.PI, 0, true); const p0 = bot.entity.position.clone();
  bars = []; elans = 0; await click('bone', 2500); log('Morsure dans le vide: deplacement', bot.entity.position.distanceTo(p0).toFixed(1), 'blocs |', lastBar(/Machoire/), '| elans recus', elans);
  bars = []; await click('bone', 700); log('   temps de chargement restant (25 s, la moitie attendue):', lastBar(/encore/));
  await cmd('/cf cooldown off');
  // ---- Forge : le menu, puis le marteau
  bot.once('windowOpen', async w => { log('Forge, menu:', w.slots.filter(s => s).map(s => s.slot + ':' + s.name).join(' ')); const s = w.slots.find(x => x && x.name === 'mace'); if (s) await bot.clickWindow(s.slot, 0, 0); });
  await click('netherite_ingot', 2500); log('apres la Forge: barre', hotbar(), '| inventaire', bot.inventory.slots.slice(9, 36).filter(s => s).map(s => s.name).join(','), '|', lastBar(/Marteau/));
  await cmd('/cf mannequin'); await sleep(1500); z = nearest(); const arme = bot.inventory.slots.findIndex(s => s && s.name === 'netherite_sword');
  if (arme >= 0) {
    if (arme < 36) { await bot.moveSlotItem(arme, 40); await sleep(400); } bot.setQuickBarSlot(arme < 36 ? 4 : arme - 36); await sleep(300); const coups = []; v = await zHealth();
    for (let i = 0; i < 5; i++) { const t = bot.entities[z.id]; await approach(z, 3.2); await bot.lookAt(t.position.offset(0, 1, 0), true); const q0 = t.position.clone(); bot.attack(t); await sleep(1100); n = await zHealth(); coups.push((v - n).toFixed(1) + ' (recul ' + bot.entities[z.id].position.distanceTo(q0).toFixed(1) + ')'); v = n; }
    log('Marteau de guerre, 5 coups:', coups.join(' | '), '|', lastBar(/brise/), '| reste', bot.inventory.slots.some(s => s && s.name === 'netherite_sword'));
  } else log('   pas de marteau');
  // ---- Cuirasse : Resistance II, puis les plaques se brisent sous 5 coeurs
  await cmd('/cf mannequin clear'); await cmd('/cf heal'); await sleep(400);
  b = hp(); await cmd('/damage Tester 10 minecraft:magic'); await sleep(500); log('Cuirasse, 10 de degats avec les plaques (6 attendus):', b, '->', hp());
  const max = Number(await attr('Tester', 'max_health'));
  await cmd('/damage Tester ' + Math.ceil((bot.health - 8) / 0.36) + ' minecraft:magic'); await sleep(900);
  log('sous 5 coeurs: vie', hp(), '/', max, '|', lastBar(/Cuirasse/), '| vitesse', await attr('Tester', 'movement_speed'));
  b = hp(); await cmd('/damage Tester 2 minecraft:magic'); await sleep(300); log('   2 de degats sans plaques (1,2 attendu):', b, '->', hp());
  if (quoi === 'plaques') {
    // une minute plus tard les plaques repoussent, meme sous 5 coeurs, et ne se brisent pas a nouveau tant qu'il n'est pas remonte
    bars = []; await sleep(60500); log('   une minute plus tard: vie', hp(), '|', lastBar(/Cuirasse/), '| vitesse', await attr('Tester', 'movement_speed'));
    await cmd('/effect give Tester minecraft:instant_damage 1 0'); await sleep(1500); bars = []; await sleep(1500); log('   encore sous 5 coeurs, un coup de plus: vie', hp(), '|', lastBar(/Cuirasse/), '(rien attendu)');
    await cmd('/cf heal'); await sleep(1500); bars = []; b = hp(); await cmd('/damage Tester ' + Math.ceil((bot.health - 8) / 0.36) + ' minecraft:magic'); await sleep(1500); log('   soigne puis retombe sous 5 coeurs: vie', b, '->', hp(), '|', lastBar(/Cuirasse/));
  }
  // ---- Cristal : le coup mortel
  bars = []; await cmd('/damage Tester 500 minecraft:magic'); await sleep(1000); log('coup mortel: vie', hp(), '|', lastChat(/Cristal/));
  await cmd('/damage Tester 500 minecraft:magic'); await sleep(1500); log('   autre coup pendant le cristal: vie', hp());
  await sleep(3200); log('   a la sortie: vie', hp(), '(10 attendus) |', lastBar(/cristal/));
  // ---- la mort du Titan : l'explosion du Colossal, puis Eren redevient humain
  await cmd('/cf mannequin'); await sleep(1500); z = nearest(); await approach(z, 4); v = await zHealth();
  await sleep(3500); await cmd('/damage Tester 500 minecraft:magic'); await sleep(1200); n = await zHealth();
  log('mort du Titan: mannequin', v, '->', n, '(6 de souffle, puis 1 par seconde) |', lastChat(/aucune vie|Titan d'Eren/));
  await sleep(5500); log('   5 s plus tard: mannequin', await zHealth());
  log('   redevenu humain: vie', hp(), '|', rage(), '| barre', hotbar());
  log('   vie max', await attr('Tester', 'max_health'), 'taille', await attr('Tester', 'scale'), 'vitesse', await attr('Tester', 'movement_speed'));
  await sleep(3500); await cmd('/damage Tester 4 minecraft:magic'); await sleep(1300); log('   la Rage remonte apres le Titan (2,4 points de vie perdus, 12 attendus):', rage());
}

bot.once('spawn', async () => {
  await sleep(2000); bot.chat('/cf test'); await sleep(2500);
  bot.chat('/cf change eren'); await sleep(2500);
  if (!/iron_sword/.test(hotbar())) { bot.chat('/cf test'); await sleep(2500); bot.chat('/cf change eren'); await sleep(2500); }
  await cmd('/difficulty easy'); await cmd('/cf mannequin clear'); await cmd('/cf cooldown on');
  try {
    if (quoi !== 'titan' && quoi !== 'plaques') await humain();
    if (quoi !== 'humain') await titan();
  } catch (e) { log('ERREUR DU ROBOT', e.stack); }
  log('messages:', chat.slice(-8).join(' // ').slice(0, 700));
  await cmd('/cf cooldown off'); await cmd('/cf mannequin clear'); bot.chat('/cf test'); await sleep(800);
  bot.quit(); setTimeout(() => process.exit(0), 500);
});
setTimeout(() => { log('TIMEOUT'); process.exit(1); }, 360000);
