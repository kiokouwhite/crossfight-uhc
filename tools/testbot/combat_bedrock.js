// Regle combat, mode bedrock (Bedrock comme sur The Hive), contre un mannequin sans armure : degats des armes de Bedrock,
// pas de critique, Tranchant arrondi, pas de balayage, six coups par seconde, recul identique en courant, fleche
// d'arbalete a 9, pas d'envol a l'arc, projectiles sans l'elan du tireur, perle qui repousse ; la hache de Bedrock sur un
// husk (une hache fabriquee ne blesse pas un mannequin) ; puis le bouclier leve en s'accroupissant (devant, derriere,
// hache, fleche, usure, attaquant repousse), la pomme doree enchantee, la regeneration ; enfin le retour au mode moderne
// (les reglages de Paper reviennent : critique et elan des projectiles).
// Lancer depuis un dossier ou mineflayer est installe, sur un serveur de test en mode test (le bot s'appelle Invite).
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Invite', version: '1.21.10' });
bot._client.on('add_resource_pack', d => bot._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }));
const chat = []; bot.on('messagestr', m => chat.push(m));
const cmd = async (c, wait = 350) => { bot.chat(c); await sleep(wait); };
async function q(c) { chat.length = 0; await cmd(c, 450); return chat.filter(m => !/^\[Crossfight\]/.test(m)).join(' '); }

// Les degats recus par chaque mannequin (sa vie, donnee 9), la vie du bot, les vitesses envoyees, les projectiles lances.
const life = {}; const drops = [];
bot._client.on('entity_metadata', p => { for (const m of p.metadata) if (m.key === 9 && typeof m.value === 'number') { const before = life[p.entityId]; life[p.entityId] = m.value; if (before !== undefined && m.value < before - 1e-6) drops.push({ id: p.entityId, t: Date.now(), d: +(before - m.value).toFixed(2) }); } });
const took = (id, since) => drops.filter(x => x.id === id && x.t >= since).map(x => x.d);
const hurts = []; let hp = 20;
bot._client.on('update_health', p => { if (p.health < hp - 1e-6) hurts.push({ t: Date.now(), d: +(hp - p.health).toFixed(2) }); hp = p.health; });
const velocities = []; bot._client.on('entity_velocity', p => velocities.push({ t: Date.now(), id: p.entityId, v: p.velocity || { x: p.velocityX / 8000, y: p.velocityY / 8000, z: p.velocityZ / 8000 } }));
const spawned = []; bot._client.on('spawn_entity', p => { const e = bot.registry.entities[p.type]; spawned.push({ t: Date.now(), name: e ? e.name : '?', v: p.velocity }); });
const cooldowns = []; bot._client.on('set_cooldown', p => cooldowns.push({ t: Date.now(), ticks: p.cooldownTicks }));
// Chaque coup arrete au bouclier l'use (3 degats et plus) : le serveur renvoie alors le bouclier de la main gauche (case 45).
// (Le son ne sert pas : les numeros des sons de minecraft-data 1.21.9 sont decales d'un cran sur un serveur 1.21.10.)
const wears = []; bot.once('spawn', () => bot.inventory.on('updateSlot', (slot, before, after) => {
  if (slot === 45 && before && after && before.name === 'shield' && after.name === 'shield') wears.push({ t: Date.now() });
}));
const blocked = since => wears.filter(s => s.t >= since);
// La course : mineflayer envoie encore l'ancien numero (3), que le serveur 1.21.10 lit comme un saut a cheval ; on envoie
// le bon (1 pour courir, 2 pour s'arreter).
const sprint = on => bot._client.write('entity_action', { entityId: bot.entity.id, actionId: on ? 1 : 2, jumpBoost: 0 });

const dummies = () => Object.values(bot.entities).filter(e => e.name === 'mannequin').sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position));
async function hand(item) { bot.setQuickBarSlot(0); await sleep(150); await cmd('/item replace entity @s hotbar.0 with ' + item, 600); }
async function fresh(firm = true, dist = 2.2) {
  await cmd('/cf mannequin clear', 400);
  await cmd('/cf mannequin', 900);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cf_mannequin] armor.' + s + ' with air', 150);
  await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:knockback_resistance base set ' + (firm ? 1 : 0), 200);
  const d = dummies()[0];
  await cmd(`/tp @s ${(d.position.x + dist).toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)} 90 0`, 600);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true); await sleep(200);
  return d;
}
async function one(d, setup) {
  await sleep(1600);
  if (setup) await setup();
  const t = Date.now(); bot.attack(d); await sleep(500);
  return took(d.id, t).join('+') || '0';
}
async function spam(d, every, ms) {
  await sleep(1600);
  const t = Date.now(), end = t + ms;
  while (Date.now() < end) { bot.attack(d); await sleep(every); }
  await sleep(600);
  return drops.filter(x => x.id === d.id && x.t >= t).map(x => x.d + '@' + (x.t - t)).join(' ');
}
const falling = async () => { bot.chat('/tp @s ~ ~2 ~'); await sleep(250); };
// Le recul horizontal recu par le mannequin juste apres un coup (le premier paquet de vitesse).
async function kick(d, running) {
  await sleep(1200);
  await cmd(`/tp @s ${(d.position.x + 2.6).toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)} 90 0`, 500);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true);
  if (running) { sprint(true); await sleep(150); }
  const t = Date.now(); bot.attack(d); await sleep(60);
  if (running) sprint(false);
  await sleep(300);
  const v = velocities.filter(x => x.id === d.id && x.t >= t)[0];
  await cmd(`/tp @e[tag=cf_mannequin,limit=1] ${d.position.x.toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)}`, 300);
  return v ? +Math.hypot(v.v.x, v.v.z).toFixed(3) : '?';
}
function uuidInts(u) { const h = u.replace(/-/g, ''); return [0, 8, 16, 24].map(i => { let v = parseInt(h.substr(i, 8), 16); if (v >= 2 ** 31) v -= 2 ** 32; return v; }); }
async function heal() { await cmd('/effect give @s minecraft:instant_health 1 5 true', 300); await cmd('/effect clear @s', 200); await sleep(600); }

// Le zombie d'attaque (9 de degats) pour le bouclier ; il ne bouge que le temps de chaque mesure.
const zombie = () => Object.values(bot.entities).find(e => e.name === 'zombie');
const zombieAI = on => cmd('/data merge entity @e[tag=cf_mannequin,limit=1] {NoAI:' + (on ? 0 : 1) + 'b}', 200);
// Le zombie nait avec son IA : on le fige aussitot, sinon il frappe le bot pendant qu'on l'equipe.
async function attacker(item) {
  await cmd('/cf mannequin clear', 400);
  await cmd('/cf mannequin attaque', 100); await zombieAI(false); await sleep(500);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cf_mannequin] armor.' + s + ' with air', 120);
  await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:attack_damage base set 9', 200);
  await cmd('/item replace entity @e[tag=cf_mannequin,limit=1] weapon.mainhand with ' + (item || 'air'), 300);
}
async function shieldWear() { const m = (await q('/data get entity @s equipment.offhand')).match(/minecraft:damage"?: (\d+)/); return m ? +m[1] : 0; }
// Accroupi, le regard sur le zombie (ou a l'oppose), on attend son premier coup : arrete (le son du bouclier) ou recu
// (la vie baisse) ; puis on le fige. Le recul du zombie : la plus grande vitesse vers l'exterieur juste apres l'arret.
async function guarded(label, expect, opts = {}) {
  await heal();
  bot.setControlState('sneak', true); await sleep(400);
  const t = Date.now(); await zombieAI(true);
  let stop = null, hit = null, dir = null;
  while (Date.now() - t < 5000 && !stop && !hit) {
    const z = zombie(); const me = bot.entity.position;
    if (z) {
      const p = opts.away ? me.plus(me.minus(z.position)) : z.position;
      await bot.lookAt(p.offset(0, 1.6, 0), true);
      const far = Math.hypot(z.position.x - me.x, z.position.z - me.z) || 1;
      dir = { x: (z.position.x - me.x) / far, z: (z.position.z - me.z) / far };
    }
    stop = blocked(t)[0]; hit = hurts.find(h => h.t >= t);
    if (!stop && !hit) await sleep(50);
  }
  await sleep(400); await zombieAI(false);
  bot.setControlState('sneak', false);
  const z = zombie();
  const outs = stop && z && dir ? velocities.filter(v => v.id === z.id && v.t >= stop.t && v.t <= stop.t + 400).map(v => v.v.x * dir.x + v.v.z * dir.z) : [];
  const out = outs.length ? +Math.max(...outs).toFixed(3) : 'aucun';
  log(label + ' :', hit ? hit.d + ' de degats' : stop ? 'arrete' : 'rien en 5 s', '(attendu ' + expect + ') | coups arretes :', blocked(t).length,
      '| recul du zombie vers l\'exterieur :', out);
  return t;
}

bot.once('spawn', async () => {
  await sleep(2500);
  await cmd('/gamemode survival', 300); await cmd('/difficulty normal', 300);
  chat.length = 0; await cmd('/cf regle combat bedrock', 900);
  log('regle :', chat.filter(m => /combat/i.test(m)).join(' | '));

  // ---- Les degats
  let d = await fresh();
  await hand('diamond_sword');
  log('epee en diamant, un coup :', await one(d), '(attendu 8 ; 7 sur Java)');
  log('epee en diamant en tombant :', await one(d, falling), '(attendu 8 : pas de critique)');
  log('clics toutes les 100 ms pendant 1,2 s :', await spam(d, 100, 1200), '(attendu 8 toutes les 500 ms environ)');
  await hand('diamond_sword[enchantments={"minecraft:sharpness":2}]');
  log('Tranchant II :', await one(d), '(attendu 10 : 8 + 2,5 arrondi a 2)');
  await hand('diamond_sword[enchantments={"minecraft:sharpness":5}]');
  log('Tranchant V :', await one(d), '(attendu 14 : 8 + 6,25 arrondi a 6)');
  await hand('iron_axe');
  log('hache en fer fabriquee sur le mannequin :', await one(d), '(attendu 0 : une hache fabriquee ne blesse ni joueur ni mannequin)');
  await hand('stone_pickaxe');
  log('pioche en pierre :', await one(d), '(attendu 4 ; 3 sur Java)');
  await hand('air');
  log('main nue :', await one(d), '(attendu 1)');
  // La hache de Bedrock sur un monstre ordinaire (un husk fige, qui ne brule pas au soleil, sans ses 2 points d'armure).
  const p0 = d.position;
  await cmd(`/summon husk ${p0.x} ${p0.y} ${(p0.z - 1.5).toFixed(2)} {NoAI:1b,Silent:1b,IsBaby:0b,PersistenceRequired:1b,Tags:["cible"],attributes:[{id:"minecraft:max_health",base:100},{id:"minecraft:knockback_resistance",base:1},{id:"minecraft:armor",base:0}],Health:100f}`, 600);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cible] armor.' + s + ' with air', 120);
  await cmd('/item replace entity @e[tag=cible] weapon.mainhand with air', 200);
  const husk = Object.values(bot.entities).find(e => e.name === 'husk');
  await bot.lookAt(husk.position.offset(0, 1.2, 0), true);
  await hand('iron_axe');
  log('hache en fer sur un husk :', await one(husk), '(attendu 6 ; 9 sur Java)');
  await cmd('/kill @e[tag=cible]', 300);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true);
  // Balayage : un second mannequin a cote.
  const p = d.position;
  await cmd(`/summon mannequin ${p.x} ${p.y} ${(p.z + 1.2).toFixed(2)} {Tags:["cf_mannequin","balaye"],attributes:[{id:"minecraft:max_health",base:100}],Health:100f}`, 600);
  const side = Object.values(bot.entities).find(e => e.name === 'mannequin' && e.id !== d.id);
  await hand('diamond_sword');
  let t = Date.now();
  log('balayage : cible', await one(d), '| voisin', took(side.id, t).join('+') || '0', '(attendu 0)');
  await cmd('/kill @e[tag=balaye]', 300);

  // ---- Le recul : le meme en courant, a bedrock ; plus fort en 1.8
  d = await fresh(false);
  await hand('diamond_sword');
  log('recul horizontal, sans courir :', await kick(d, false), '| en courant :', await kick(d, true), '(attendu le meme, 0,4 environ)');
  await cmd('/cf regle combat 1.8', 900);
  log('  meme essai en 1.8 : sans courir', await kick(d, false), '| en courant', await kick(d, true), '(attendu 0,4 puis 0,9 environ)');
  await cmd('/cf regle combat bedrock', 900);
  await cmd(`/tp @e[tag=cf_mannequin,limit=1] ~ ~2 ~`, 1); await sleep(250); await bot.lookAt(d.position.offset(0, 1, 0), true);
  t = Date.now(); bot.attack(d); await sleep(300);
  const up = velocities.filter(v => v.id === d.id && v.t >= t)[0];
  log('mannequin frappe en tombant, vitesse verticale juste apres :', up ? +up.v.y.toFixed(3) : '?', '(attendu positive : il remonte)');

  // ---- Arbalete : 9 a chaque fleche
  d = await fresh(true, 5);
  await cmd('/item replace entity @s hotbar.1 with arrow 64', 300);
  const bolts = [];
  for (let i = 0; i < 3; i++) {
    await hand('crossbow[charged_projectiles=[{id:"minecraft:arrow",count:1}]]');
    await bot.lookAt(d.position.offset(0, 1.0, 0), true); await sleep(1200);
    t = Date.now(); bot.activateItem(); await sleep(80); bot.deactivateItem(); await sleep(700);
    bolts.push(took(d.id, t).join('+') || '0');
  }
  log('arbalete, 3 fleches :', bolts.join(' '), '(attendu 9 9 9 ; 7 a 11 sur Java)');
  await cmd('/kill @e[type=arrow]', 200);

  // ---- Pas d'envol a l'arc : sa propre fleche ne touche pas le tireur
  await heal();
  const own = uuidInts(bot.player.uuid).join(',');
  t = Date.now();
  await cmd(`/summon arrow ~ ~3.2 ~ {Motion:[0d,-1.2d,0d],damage:2d,Owner:[I;${own}]}`, 1200);
  log('sa propre fleche qui lui tombe dessus :', hurts.filter(h => h.t >= t).map(h => h.d).join('+') || '0', '(attendu 0)');
  await cmd('/kill @e[type=arrow]', 200);

  // ---- Projectiles sans l'elan du tireur : boules de neige lancees en marchant de cote
  await cmd('/cf mannequin clear', 300);
  const lateral = async () => {
    const out = [];
    for (let i = 0; i < 4; i++) {
      await hand('snowball 16'); await bot.look(-Math.PI / 2, 0, true); await sleep(200);
      bot.setControlState('left', true); await sleep(500);
      const t1 = Date.now(); bot.activateItem(); await sleep(150); bot.deactivateItem();
      bot.clearControlStates(); await sleep(300);
      const s = spawned.filter(x => x.t >= t1 && x.name === 'snowball')[0];
      if (s) out.push(+Math.abs(s.v.z).toFixed(3));
    }
    await cmd('/kill @e[type=snowball]', 200);
    return out.join(' ');
  };
  log('boule de neige lancee vers l\'est en marchant de cote, vitesse de cote :', await lateral(), '(attendu < 0,05)');

  // ---- La perle repousse la cible
  d = await fresh(false, 5);
  await hand('ender_pearl 4'); await bot.lookAt(d.position.offset(0, 1.0, 0), true); await sleep(300);
  t = Date.now(); bot.activateItem(); await sleep(80); bot.deactivateItem(); await sleep(700);
  const pv = velocities.filter(v => v.id === d.id && v.t >= t)[0];
  log('perle sur le mannequin : recul horizontal', pv ? +Math.hypot(pv.v.x, pv.v.z).toFixed(3) : 'aucun', '(attendu 0,4 environ)');

  // ---- Le bouclier leve en s'accroupissant
  await cmd('/clear', 300);
  await attacker();
  await cmd('/item replace entity @s weapon.offhand with shield', 400);
  await guarded('accroupi, bouclier en main gauche, zombie devant', 'arrete, 1 coup ; recul 0,4 a 0,5');
  log('  usure du bouclier :', await shieldWear(), '(attendu 9 : les degats arretes, arrondis au-dessus)');
  await guarded('accroupi, zombie derriere', '9 de degats', { away: true });
  await attacker('iron_axe');
  t = await guarded('accroupi, zombie a la hache (9 + 8 de la hache)', 'arrete');
  log('  bouclier bloque :', cooldowns.filter(c => c.t >= t && c.ticks > 0).map(c => c.ticks).join(',') || 'non', '(attendu 100)');
  await guarded('  coup suivant, bouclier bloque', '17 de degats');
  await cmd('/cf mannequin clear', 400); await sleep(5200);
  // Une fleche de face, accroupi.
  await heal(); bot.setControlState('sneak', true); await sleep(400);
  const me = bot.entity.position;
  await bot.lookAt(me.offset(-5, 1.6, 0), true); await sleep(300);
  t = Date.now();
  await cmd(`/summon arrow ${(me.x - 4).toFixed(2)} ${(me.y + 1.3).toFixed(2)} ${me.z.toFixed(2)} {Motion:[1.5d,0.05d,0d],damage:4d}`, 900);
  log('fleche contre le bouclier accroupi :', hurts.filter(h => h.t >= t).map(h => h.d).join('+') || '0', '| arretee :', blocked(t).length, '(attendu 0 | 1)');
  bot.setControlState('sneak', false);
  await cmd('/item replace entity @s weapon.offhand with air', 300); await cmd('/kill @e[type=arrow]', 200);

  // ---- La pomme doree enchantee : Regeneration II 30 s
  await cmd('/effect clear @s', 200);
  await hand('enchanted_golden_apple');
  bot.activateItem(); await sleep(2000); bot.deactivateItem(); await sleep(400);
  const effects = await q('/data get entity @s active_effects');
  const regen = effects.match(/id: "minecraft:regeneration"[^}]*?duration: (\d+)|duration: (\d+)[^}]*?id: "minecraft:regeneration"/);
  log('pomme doree enchantee, Regeneration restante :', regen ? (regen[1] || regen[2]) + ' ticks' : effects.slice(0, 200), '(attendu un peu moins de 600 ; 400 sur Java)');
  await cmd('/effect clear @s', 200);

  // ---- La regeneration naturelle : 1 PV toutes les 4 secondes, sans l'acceleration de la saturation
  const rule = (await q('/gamerule naturalRegeneration')).match(/(true|false)\s*$/);
  await cmd('/gamerule naturalRegeneration true', 300);
  const regenGain = async () => {
    await heal(); await cmd('/effect give @s minecraft:saturation 1 20 true', 600); await cmd('/effect clear @s', 200);
    await cmd('/damage @s 6 minecraft:generic', 400);
    const before = hp; await sleep(3000); return +(hp - before).toFixed(2);
  };
  log('vie regagnee en 3 s, faim pleine et saturee :', await regenGain(), '(attendu 1 au plus ; 6 sur Java)');
  await cmd('/cf regle combat moderne', 900);
  log('  meme essai en moderne :', await regenGain(), '(attendu 6 environ)');
  await cmd('/gamerule naturalRegeneration ' + (rule ? rule[1] : 'false'), 300);
  await heal();

  // ---- Retour au mode moderne : le critique et l'elan des projectiles reviennent
  d = await fresh();
  await hand('diamond_sword');
  log('moderne, epee en diamant en tombant :', await one(d, falling), '(attendu 10,5 : le critique revient)');
  log('moderne, boule de neige en marchant de cote, vitesse de cote :', await lateral(), '(attendu 0,2 environ : l\'elan revient)');

  await cmd('/cf regle combat test', 900);
  await cmd('/cf mannequin clear', 300); await cmd('/clear', 300); await cmd('/difficulty easy', 300);
  bot.quit(); process.exit(0);
});
setTimeout(() => { console.log('DELAI', chat.slice(-6).join(' // ')); process.exit(1); }, 300000);
