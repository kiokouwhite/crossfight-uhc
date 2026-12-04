// Regle combat, modes 1.7, 1.8 et moderne contre un mannequin sans armure : degats de l'epee en diamant (coup, critique en
// tombant, Tranchant II), une demi-seconde d'invulnerabilite, pas de balayage en 1.7 et 1.8, la carotte de la 1.7, les
// endermites des perles ; puis le critique en tombant du mode test.
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Invite', version: '1.21.10' });
bot._client.on('add_resource_pack', d => bot._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }));
const chat = []; bot.on('messagestr', m => chat.push(m));
const cmd = async (c, wait = 350) => { bot.chat(c); await sleep(wait); };
// Les degats recus par chaque mannequin, lus dans sa vie (donnee 9) a chaque changement.
const life = {}; const drops = [];
bot._client.on('entity_metadata', p => { for (const m of p.metadata) if (m.key === 9 && typeof m.value === 'number') { const before = life[p.entityId]; life[p.entityId] = m.value; if (before !== undefined && m.value < before - 1e-6) drops.push({ id: p.entityId, t: Date.now(), d: +(before - m.value).toFixed(2) }); } });
const took = (id, since) => drops.filter(x => x.id === id && x.t >= since).map(x => x.d);
const dummies = () => Object.values(bot.entities).filter(e => e.name === 'mannequin').sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position));
// La faim du bot, et les endermites qui apparaissent.
let food = 20; bot._client.on('update_health', p => { food = p.food; });
let mites = 0; bot._client.on('spawn_entity', p => { const e = bot.registry.entities[p.type]; if (e && e.name === 'endermite') mites++; });

async function hand(item) { bot.setQuickBarSlot(0); await sleep(150); await cmd('/item replace entity @s hotbar.0 with ' + item, 600); }
async function fresh() {
  await cmd('/cf mannequin clear', 400);
  await cmd('/cf mannequin', 900);
  for (const s of ['head', 'chest', 'legs', 'feet']) await cmd('/item replace entity @e[tag=cf_mannequin] armor.' + s + ' with air', 150);
  await cmd('/attribute @e[tag=cf_mannequin,limit=1] minecraft:knockback_resistance base set 1', 200);
  const d = dummies()[0];
  await cmd(`/tp @s ${(d.position.x + 2.2).toFixed(2)} ${d.position.y} ${d.position.z.toFixed(2)} 90 0`, 600);
  await bot.lookAt(d.position.offset(0, 1.2, 0), true); await sleep(200);
  return d;
}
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
  await cmd('/gamemode survival', 300);
  for (const mode of ['1.7', '1.8', 'moderne']) {
    await cmd('/cf regle combat ' + mode, 900);
    log('==== mode', mode);
    let d = await fresh();
    await hand('diamond_sword');
    log('  un coup :', await one(d), '(attendu 7)');
    log('  critique en tombant :', await one(d, falling), '(attendu 10,5)');
    log('  clics toutes les 100 ms pendant 1,2 s :', await spam(d, 100, 1200), mode === 'moderne' ? '(recharge : peu de coups)' : '(attendu 7 toutes les 500 ms environ)');
    await hand('diamond_sword[enchantments={"minecraft:sharpness":2}]');
    log('  Tranchant II :', await one(d), mode === 'moderne' ? '(attendu 8,5)' : '(attendu 9,5 : 1,25 par niveau)');
    // Balayage : un second mannequin a cote.
    const p = d.position;
    await cmd(`/summon mannequin ${p.x} ${p.y} ${(p.z + 1.2).toFixed(2)} {Tags:["cf_mannequin","balaye"],attributes:[{id:"minecraft:max_health",base:100}],Health:100f}`, 600);
    const side = Object.values(bot.entities).find(e => e.name === 'mannequin' && e.id !== d.id);
    await hand('diamond_sword');
    const t = Date.now();
    log('  balayage : cible', await one(d), '| voisin', took(side.id, t).join('+') || '0', mode === 'moderne' ? '(attendu 1)' : '(attendu 0)');
    await cmd('/kill @e[tag=balaye]', 300);
    // Une carotte, l'estomac vide : 4 en 1.7, 3 ensuite. En aventure (le mode test du plugin remplit la faim en survie).
    await cmd('/gamemode adventure', 300);
    await cmd('/effect give @s minecraft:hunger 4 255 true', 4300); await cmd('/effect clear @s', 600);
    await hand('carrot');
    const before = food; bot.activateItem(); await sleep(2200); bot.deactivateItem(); await sleep(400);
    log('  carotte : faim', before, '->', food, mode === '1.7' ? '(attendu +4)' : '(attendu +3)');
    await cmd('/effect give @s minecraft:saturation 1 20 true', 800); await cmd('/gamemode survival', 300);
  }
  // Les endermites des perles : jamais en 1.7, une chance sur vingt en 1.8 (80 perles jetees a ses pieds, en creatif).
  // Le monde doit laisser naitre les monstres le temps de l'essai : ses deux regles sont lues puis remises.
  const gamerule = async name => { chat.length = 0; await cmd('/gamerule ' + name, 400); const m = chat.map(x => x.match(/(true|false)\s*$/)).find(Boolean); return m ? m[1] : null; };
  const rules = { doMobSpawning: await gamerule('doMobSpawning'), spawnMonsters: await gamerule('spawnMonsters') };
  log('regles du monde :', JSON.stringify(rules));
  for (const r in rules) await cmd('/gamerule ' + r + ' true', 300);
  await cmd('/gamemode creative', 300); await hand('ender_pearl 16'); await bot.look(0, -Math.PI / 2, true);
  for (const mode of ['1.7', '1.8']) {
    await cmd('/cf regle combat ' + mode, 900);
    mites = 0;
    for (let i = 0; i < 80; i++) { bot.activateItem(); await sleep(60); bot.deactivateItem(); await sleep(140); }
    await sleep(800);
    log('mode', mode, ': endermites pour 80 perles :', mites, mode === '1.7' ? '(attendu 0)' : '(attendu 4 environ)');
    await cmd('/kill @e[type=endermite]', 300);
  }
  for (const r in rules) if (rules[r]) await cmd('/gamerule ' + r + ' ' + rules[r], 300);
  await cmd('/gamemode survival', 300);
  // Le critique en tombant du mode test : 6 x 1,5.
  await cmd('/cf regle combat test', 900);
  const d = await fresh();
  await hand('diamond_sword');
  log('==== mode test : critique en tombant :', await one(d, falling), '(attendu 9)');
  await cmd('/cf mannequin clear', 300); await cmd('/clear', 300);
  bot.quit(); process.exit(0);
});
setTimeout(() => { console.log('DELAI', chat.slice(-6).join(' // ')); process.exit(1); }, 240000);
