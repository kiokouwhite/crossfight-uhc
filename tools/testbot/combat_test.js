// Regle combat, mode test (Combat Test 8c) contre un mannequin sans armure : cadence et degats des armes, coups
// gardes des 80 %, critiques (meme en courant), usure de la hache, balayage avec Affilage, coup a travers l'herbe,
// puis les chiffres synchronises au jeu dans chaque mode (test, 1.7, 1.8, moderne).
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Invite', version: '1.21.10' });
bot._client.on('add_resource_pack', d => bot._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }));
const chat = []; bot.on('messagestr', m => chat.push(m));
const cmd = async (c, wait = 350) => { bot.chat(c); await sleep(wait); };
// Les attributs que le serveur envoie au jeu (le paquet update_attributes), sans passer par mineflayer.
const attrs = {};
bot._client.on('entity_update_attributes', p => { if (bot.entity && p.entityId === bot.entity.id) for (const a of p.properties) attrs[String(a.key).replace('minecraft:', '').replace('generic.', '').replace('player.', '')] = a; });
const attr = name => { const a = attrs[name]; if (!a) return undefined; let v = a.value; for (const m of a.modifiers || []) if ((m.operation ?? m.amount_operation) === 0 || m.operation === 'add_value') v += m.amount; return +v.toFixed(3); };
// Les degats recus par chaque mannequin, lus dans sa vie (donnee 9) a chaque changement : les soins du mannequin ne comptent pas.
const life = {}; const drops = [];
bot._client.on('entity_metadata', p => { for (const m of p.metadata) if (m.key === 9 && typeof m.value === 'number') { const before = life[p.entityId]; life[p.entityId] = m.value; if (before !== undefined && m.value < before - 1e-6) drops.push({ id: p.entityId, t: Date.now(), d: +(before - m.value).toFixed(2) }); } });
const took = (id, since) => drops.filter(x => x.id === id && x.t >= since).map(x => x.d);
const dummies = () => Object.values(bot.entities).filter(e => e.name === 'mannequin').sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position));

async function health(sel = '@e[tag=cf_mannequin,limit=1,sort=nearest]') {
  chat.length = 0; await cmd('/data get entity ' + sel + ' Health', 400);
  const m = chat.map(s => s.match(/entity data: ([\d.]+)f/)).find(Boolean);
  return m ? parseFloat(m[1]) : NaN;
}
async function hand(item) { bot.setQuickBarSlot(0); await sleep(150); await cmd('/item replace entity @s hotbar.0 with ' + item, 600); }
async function fresh() {
  await cmd('/cf mannequin clear', 400);
  await cmd('/cf mannequin', 900);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cf_mannequin] armor.' + s + ' with air', 150);
  // Le mannequin ne recule pas : les coups se mesurent a la meme distance.
  await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:knockback_resistance base set 1', 200);
  const d = dummies()[0];
  await cmd(`/tp @s ${(d.position.x + 2.2).toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)} 90 0`, 600);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true); await sleep(200);
  return d;
}
// Des clics toutes les `every` ms pendant `ms` ms ; rend les coups qui ont porte (degats et instant, en ms).
async function spam(d, every, ms) {
  await sleep(1600);
  const t = Date.now(), end = t + ms;
  while (Date.now() < end) { bot.attack(d); await sleep(every); }
  await sleep(600);
  return drops.filter(x => x.id === d.id && x.t >= t).map(x => x.d + '@' + (x.t - t)).join(' ');
}
async function one(d, setup) {
  await sleep(1600);
  if (setup) await setup();
  const t = Date.now(); bot.attack(d); await sleep(500);
  return took(d.id, t).join('+') || '0';
}
async function falling() { bot.chat('/tp @s ~ ~2 ~'); await sleep(250); }

bot.once('spawn', async () => {
  await sleep(2500);
  await cmd('/gamemode survival', 300); chat.length = 0; await cmd('/cf regle combat test', 500);
  log('regle :', chat.join(' | '));
  let d = await fresh();
  await hand('diamond_sword');
  log('attributs recus :', Object.keys(attrs).join(', '));
  log('epee en diamant : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'));
  log('  un coup a pleine charge :', await one(d), '(attendu 6)');
  log('  clics toutes les 100 ms pendant 1 s :', await spam(d, 100, 1000), '(attendu 18 ou 24 : un coup toutes les 7 ticks)');
  log('  critique en tombant :', await one(d, falling), '(attendu 9)');
  // En courant : le jeu dit au serveur que le joueur sprinte (le serveur le croit tant qu'il a assez faim).
  log('  critique en courant :', await one(d, async () => { bot._client.write('entity_action', { entityId: bot.entity.id, actionId: 'start_sprinting', jumpBoost: 0 }); await sleep(100); await falling(); }), '(attendu 9, le jeu d\'aujourd\'hui n\'en fait pas)');
  bot._client.write('entity_action', { entityId: bot.entity.id, actionId: 'stop_sprinting', jumpBoost: 0 });
  d = await fresh();
  await hand('air');
  log('main nue : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'));
  log('  clics toutes les 100 ms pendant 1 s :', await spam(d, 100, 1000), '(attendu 6 : un coup de 2 toutes les 8 ticks)');
  await hand('iron_axe');
  log('hache en fer : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'));
  // Une hache fabriquee ne blesse ni joueur ni mannequin (regle du plugin) : l'usure se mesure sur un cochon.
  const at = bot.entity.position.offset(-1.6, 0, 1.2);
  await cmd(`/summon pig ${at.x.toFixed(2)} ${at.y} ${at.z.toFixed(2)} {NoAI:1b,Tags:["cochon"],attributes:[{id:"minecraft:max_health",base:100}],Health:100f}`, 700);
  const pig = Object.values(bot.entities).find(e => e.name === 'pig');
  await bot.lookAt(pig.position.offset(0, 0.5, 0), true);
  log('  un coup sur un cochon :', await one(pig), '(attendu 6)');
  chat.length = 0; await cmd('/data get entity @s Inventory[{Slot:0b}].components."minecraft:damage"', 400);
  log('  usure apres un coup :', (chat.find(s => /entity data/.test(s)) || '?').replace(/.*data: /, ''), '(attendu 1, 2 aujourd\'hui)');
  await cmd('/kill @e[tag=cochon]', 300);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true);
  await hand('trident');
  log('trident : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'), '| un coup :', await one(d), '(attendu 7)');
  await hand('golden_hoe');
  log('houe en or : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'));
  await hand('mace');
  log('masse (inchangee) : vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'));

  // Balayage : deux mannequins cote a cote, Affilage III et 200 % de charge.
  d = await fresh();
  const p = d.position;
  await cmd(`/summon mannequin ${p.x} ${p.y} ${(p.z + 1.2).toFixed(2)} {Tags:["cf_mannequin","balaye"],attributes:[{id:"minecraft:max_health",base:100}],Health:100f}`, 600);
  const side = Object.values(bot.entities).find(e => e.name === 'mannequin' && e.id !== d.id);
  await hand('diamond_sword[enchantments={"minecraft:sweeping_edge":3}]');
  let t = Date.now();
  log('balayage, Affilage III a 200 % : cible', await one(d), '| voisin', took(side.id, t).join('+') || '0', '(attendus 6 et 3,25)');
  await hand('diamond_sword');
  t = Date.now();
  log('sans Affilage : cible', await one(d), '| voisin', took(side.id, t).join('+') || '0', '(attendus 6 et 0)');
  await cmd('/kill @e[tag=balaye]', 300);

  // A travers l'herbe : une touffe posee sur un bloc, a hauteur des yeux, entre le joueur et le mannequin. Le jeu vise
  // l'herbe (il envoie un clic sur le bloc), le serveur frappe le mannequin derriere sans casser l'herbe.
  d = await fresh();
  const me = bot.entity.position.floored(); const grass = me.offset(-1, 1, 0);
  await cmd(`/setblock ${grass.x} ${grass.y - 1} ${grass.z} dirt`, 200);
  await cmd(`/setblock ${grass.x} ${grass.y} ${grass.z} short_grass`, 500);
  await bot.lookAt(d.position.offset(0, 1.3, 0), true); await sleep(1600);
  log('herbe posee :', bot.blockAt(grass).name);
  t = Date.now();
  bot._client.write('block_dig', { status: 0, location: grass, face: 5, sequence: 1 }); bot.swingArm('right'); await sleep(500);
  log('a travers l\'herbe :', took(d.id, t).join('+') || '0', '(attendu 6) | herbe encore la :', bot.blockAt(grass).name);
  await cmd(`/setblock ${grass.x} ${grass.y} ${grass.z} air`, 100); await cmd(`/setblock ${grass.x} ${grass.y - 1} ${grass.z} air`, 300);

  // Les chiffres synchronises au jeu dans chaque mode, epee en diamant en main.
  await hand('diamond_sword');
  for (const mode of ['1.7', '1.8', 'moderne', 'test']) {
    await cmd('/cf regle combat ' + mode, 900);
    log('mode', mode, ': vitesse', attr('attack_speed'), '| portee', attr('entity_interaction_range'), '| pas', attr('step_height'));
  }
  chat.length = 0; await cmd('/cf regle combat 1.9', 500);
  log('valeur inconnue :', chat.filter(m => /combat/.test(m)).pop());
  await cmd('/cf mannequin clear', 300); await cmd('/clear', 300);
  bot.quit(); process.exit(0);
});
