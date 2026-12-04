// Regle combat, mode test (Combat Test 8c), suite : boucliers (leve, accroupi, banniere, hache, fleche), repas
// interrompu, potions bues en 1 seconde, Soin instantane, boules de neige, precision de l'arc et recul en l'air.
// Un mannequin d'attaque (zombie) sans armure frappe le bot pour 9 ; il ne bouge que le temps de chaque mesure.
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Invite', version: '1.21.10' });
bot._client.on('add_resource_pack', d => bot._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }));
const chat = []; bot.on('messagestr', m => chat.push(m));
const cmd = async (c, wait = 350) => { bot.chat(c); await sleep(wait); };
// La vie du bot a chaque changement, et les temps de recharge que le serveur lui impose.
const hurts = []; let hp = 20;
bot._client.on('update_health', p => { if (p.health < hp - 1e-6) hurts.push({ t: Date.now(), d: +(hp - p.health).toFixed(2) }); hp = p.health; });
const cooldowns = []; bot._client.on('set_cooldown', p => cooldowns.push({ t: Date.now(), item: p.cooldownGroup || p.itemID || p.itemId, ticks: p.cooldownTicks }));
const arrows = []; bot._client.on('spawn_entity', p => { if (bot.registry.entities[p.type] && bot.registry.entities[p.type].name === 'arrow') arrows.push({ t: Date.now(), v: p.velocity }); });
const velocities = []; bot._client.on('entity_velocity', p => velocities.push({ t: Date.now(), id: p.entityId, v: p.velocity || { x: p.velocityX / 8000, y: p.velocityY / 8000, z: p.velocityZ / 8000 } }));
async function nbt(sel, path) { chat.length = 0; await cmd(`/data get entity ${sel} ${path}`, 400); return (chat.find(s => /entity data/.test(s)) || '?').replace(/.*data: /, ''); }
async function heal() { await cmd('/effect give @s minecraft:instant_health 1 5 true', 300); await cmd('/effect clear @s', 200); await sleep(600); }
const zombie = () => Object.values(bot.entities).find(e => e.name === 'zombie');
// Attend le prochain coup du zombie (au plus `ms`), le regard sur lui ; rend les degats.
async function nextHit(ms = 4000) {
  const t = Date.now();
  while (Date.now() - t < ms) { const z = zombie(); if (z) await bot.lookAt(z.position.offset(0, 1.6, 0), true); if (hurts.some(h => h.t >= t)) break; await sleep(50); }
  await sleep(150);
  return hurts.filter(h => h.t >= t).map(h => h.d).join('+') || '0';
}
async function attacker(item) {
  await cmd('/cf mannequin clear', 400);
  await cmd('/cf mannequin attaque', 900);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cf_mannequin] armor.' + s + ' with air', 120);
  await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:attack_damage base set 9', 200);
  await cmd('/item replace entity @e[tag=cf_mannequin,limit=1] weapon.mainhand with ' + (item || 'air'), 300);
  await zombieAI(false);
}
const zombieAI = on => cmd('/data merge entity @e[tag=cf_mannequin,limit=1] {NoAI:' + (on ? 0 : 1) + 'b}', 200);
// L'armure que porte le bot (le mode test du plugin la lui remet a sa connexion) : points, robustesse, niveaux de Protection.
async function q(c) { chat.length = 0; await cmd(c, 450); return chat.filter(m => !/^\[Crossfight\]/.test(m)).join(' '); }
async function armour() {
  const num = x => parseFloat((x.match(/ is (-?[\d.]+)/) || [0, 'NaN'])[1]);
  const a = num(await q('/attribute @s minecraft:armor get')), t = num(await q('/attribute @s minecraft:armor_toughness get'));
  let epf = 0; for (const m of (await q('/data get entity @s equipment')).matchAll(/minecraft:protection"?: (\d+)/g)) epf += +m[1];
  return { a, t, epf };
}
// Les degats qui passent l'armure, avec la formule du jeu (armure et robustesse, puis Protection).
const afterArmour = (d, w) => d <= 0 ? 0 : +(d * (1 - Math.max(w.a * 0.2, Math.min(20, w.a - d / (2 + w.t / 4))) / 25) * (1 - Math.min(20, w.epf) / 25)).toFixed(2);
// Un coup du zombie, le bot soigne ; `before` : les degats attendus avant l'armure.
async function measured(label, before, setup) {
  await heal(); const w = await armour();
  if (setup) await setup();
  await zombieAI(true); const got = await nextHit(); await zombieAI(false);
  log(label + ' :', got, '(attendu ' + afterArmour(before, w) + ' : ' + before + ' avant l\'armure du bot, ' + w.a + ' points, Protection ' + w.epf + ')');
}
const sneak = async () => { bot.setControlState('sneak', true); await sleep(300); };
const raise = async () => { bot.activateItem(true); await sleep(400); };
async function offhand(item) { await cmd('/item replace entity @s weapon.offhand with ' + item, 400); }

bot.once('spawn', async () => {
  await sleep(2500);
  await cmd('/gamemode survival', 300); await cmd('/difficulty normal', 300); await cmd('/cf regle combat test', 500);
  await cmd('/clear', 300); await heal();

  // ---- Boucliers, contre un zombie qui frappe pour 9
  await attacker();
  await measured('sans bouclier', 9);
  await offhand('shield'); await sleep(1300); // le bouclier du Combat Test se pose sur l'objet (chaque seconde)
  await cmd('/scoreboard objectives add ct_blk minecraft.custom:minecraft.damage_blocked_by_shield', 200); await cmd('/scoreboard players set @s ct_blk 0', 200);
  await measured('bouclier leve', 4, raise);
  log('  arrete d\'apres le jeu (en dixiemes) :', (await q('/scoreboard players get @s ct_blk')).replace(/.*has (\d+).*/, '$1'), '(attendu 50 : 5 degats)');
  bot.deactivateItem(); await cmd('/scoreboard objectives remove ct_blk', 200);
  await measured('accroupi, bouclier en main gauche', 4, sneak);
  bot.setControlState('sneak', false);
  await offhand('shield[base_color=red]'); await sleep(1300);
  await measured('accroupi, bouclier a banniere', 0, sneak);
  bot.setControlState('sneak', false);
  // Une hache (17 de degats) bloque le bouclier 1,6 seconde (32 ticks) ; le bouclier a banniere en arrete 10.
  await attacker('iron_axe');
  let t = Date.now();
  await measured('hache contre le bouclier accroupi', 7, sneak);
  log('  recharge du bouclier :', cooldowns.filter(c => c.t >= t).map(c => c.ticks).join(',') || 'aucune', '(attendu 32)');
  bot.setControlState('sneak', false); await sleep(2000);
  t = Date.now();
  await measured('hache contre le bouclier leve', 7, raise);
  log('  recharge du bouclier :', cooldowns.filter(c => c.t >= t).map(c => c.ticks).join(',') || 'aucune', '(attendu 32)');
  bot.deactivateItem(); await cmd('/cf mannequin clear', 400); await heal();
  // Une fleche arrive de face : le bouclier accroupi l'arrete en entier.
  bot.setControlState('sneak', true); await sleep(200);
  const me = bot.entity.position;
  await bot.lookAt(me.offset(-5, 1.6, 0), true); await sleep(300);
  t = Date.now();
  await cmd(`/summon arrow ${(me.x - 4).toFixed(2)} ${(me.y + 1.3).toFixed(2)} ${me.z.toFixed(2)} {Motion:[1.5d,0.05d,0d],damage:4d}`, 900);
  log('fleche contre le bouclier accroupi :', hurts.filter(h => h.t >= t).map(h => h.d).join('+') || '0', '(attendu 0)');
  bot.setControlState('sneak', false); await offhand('air'); await heal();

  // ---- Le repas interrompu par un coup. Le mode test du plugin garde la faim pleine : un steak qui se mange rassasie.
  const meal = async () => {
    bot.setQuickBarSlot(0); await cmd('/item replace entity @s hotbar.0 with cooked_beef[food={nutrition:8,saturation:12.8,can_always_eat:true}] 4', 500);
    bot.activateItem(); const t1 = Date.now();
    while (Date.now() - t1 < 2500) { const z = zombie(); if (z) await bot.lookAt(z.position.offset(0, 1.6, 0), true); await sleep(50); }
    bot.deactivateItem(); await sleep(300);
    return bot.inventory.slots[36] ? bot.inventory.slots[36].count : 0;
  };
  log('repas sans coup : il reste', await meal(), 'steaks (attendu 3)');
  await attacker(); await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:attack_damage base set 1', 200); await zombieAI(true);
  log('repas frappe : il reste', await meal(), 'steaks (attendu 4 : le coup a coupe le repas)');
  await cmd('/cf mannequin clear', 400); await heal();

  // ---- Potions : bues en 1 seconde (1,6 aujourd'hui)
  await cmd('/item replace entity @s hotbar.0 with potion[potion_contents={potion:"minecraft:swiftness"}]', 500); bot.setQuickBarSlot(0);
  bot.activateItem(); t = Date.now();
  while (Date.now() - t < 3000 && bot.inventory.slots[36] && bot.inventory.slots[36].name === 'potion') await sleep(20);
  log('potion bue en', Date.now() - t, 'ms (attendu environ 1000)');
  bot.deactivateItem();
  // ---- Soin instantane : 6 par niveau
  await cmd('/effect clear @s', 200); await cmd('/damage @s 10 minecraft:generic', 1200);
  const before = hp; await cmd('/effect give @s minecraft:instant_health 1 0', 600);
  log('Soin instantane I :', +(hp - before).toFixed(2), '(attendu 6, 4 aujourd\'hui)');
  await heal();

  // ---- Boules de neige : une toutes les 4 ticks
  await cmd('/item replace entity @s hotbar.0 with snowball 16', 400); bot.setQuickBarSlot(0);
  await bot.look(0, 0.3, true); t = Date.now();
  bot.activateItem(); await sleep(30); bot.activateItem(); await sleep(400);
  log('deux lancers en 30 ms : il reste', bot.inventory.slots[36] ? bot.inventory.slots[36].count : 0, 'boules (attendu 15) | recharge', cooldowns.filter(c => c.t >= t).map(c => c.ticks).join(','));

  // ---- L'arc : imprecision 0,25 (1 aujourd'hui), critique perdu apres 3 secondes bande
  await cmd('/item replace entity @s hotbar.0 with bow', 300); await cmd('/item replace entity @s hotbar.1 with arrow 64', 300); bot.setQuickBarSlot(0);
  const devs = [];
  for (let i = 0; i < 6; i++) {
    await bot.look(Math.PI / 2, 0, true); await sleep(150);
    const rot = (await nbt('@s', 'Rotation')).match(/-?[\d.]+/g).map(Number);
    const yaw = rot[0] * Math.PI / 180, pitch = rot[1] * Math.PI / 180;
    const look = { x: -Math.sin(yaw) * Math.cos(pitch), y: -Math.sin(pitch), z: Math.cos(yaw) * Math.cos(pitch) };
    const t1 = Date.now();
    bot.activateItem(); await sleep(1300); bot.deactivateItem(); await sleep(300);
    const a = arrows.filter(x => x.t >= t1)[0];
    // Ecart horizontal seulement : la gravite a deja tire la fleche vers le bas quand le jeu la recoit.
    if (a) { const v = a.v, n = Math.hypot(v.x, v.z), m = Math.hypot(look.x, look.z); devs.push(+(Math.acos(Math.min(1, (v.x * look.x + v.z * look.z) / (n * m))) * 180 / Math.PI).toFixed(3)); }
    await cmd('/kill @e[type=arrow]', 200);
  }
  log('arc bande 1,3 s, ecart horizontal avec le regard (degres) :', devs.join(' '), '(attendu < 0,2 ; jusqu\'a 1,4 aujourd\'hui)');
  bot.activateItem(); await sleep(4000); bot.deactivateItem(); await sleep(150);
  log('arc bande 4 s : critique =', await nbt('@e[type=arrow,limit=1,sort=nearest]', 'crit'), '(attendu 0b)');
  await cmd('/kill @e[type=arrow]', 200);

  // ---- Recul en l'air : un mannequin qui tombe est repousse vers le haut aussi
  await cmd('/clear', 300); await cmd('/item replace entity @s hotbar.0 with diamond_sword', 400); bot.setQuickBarSlot(0);
  await cmd('/cf mannequin', 900);
  const d = Object.values(bot.entities).find(e => e.name === 'mannequin');
  await cmd(`/tp @s ${(d.position.x + 2.2).toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)} 90 0`, 600);
  await cmd(`/tp @e[tag=cf_mannequin,limit=1] ~ ~2 ~`, 1);
  await sleep(250); await bot.lookAt(d.position.offset(0, 1, 0), true);
  t = Date.now(); bot.attack(d); await sleep(300);
  const kick = velocities.filter(v => v.id === d.id && v.t >= t)[0];
  log('mannequin frappe en tombant, vitesse verticale juste apres :', kick ? +kick.v.y.toFixed(3) : '?', '(attendu positive : il remonte)');

  await cmd('/cf mannequin clear', 300); await cmd('/clear', 300); await cmd('/difficulty easy', 300);
  bot.quit(); process.exit(0);
});
