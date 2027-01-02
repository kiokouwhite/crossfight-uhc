// Les deux voies de Corrin, avec un bot en mode test : `node corrin_voies.js tenebres` ou `node corrin_voies.js lumiere`.
// Tenebres : la Malediction abyssale posee par un coup de Yato, le bonus de Dragon Dechu, le Croc du Dragon, le carre
// d'eau de Sang Draconique et la vague. Lumiere : les coeurs bleus, leur retour dans l'eau de Corrin, la Resistance de
// Dragon Gardien, la pomme doree par-dessus.
const mineflayer = require('mineflayer'); const fs = require('fs');
const voie = (process.argv[2] || 'tenebres').toLowerCase();
const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'Tester', version: '1.21.10' });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(1) + 's', ...a);
const consoleCmd = c => fs.appendFileSync('/home/user/testserver/console.in', c + '\n');
bot._client.on('add_resource_pack', d => bot._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }));
let msgs = []; bot.on('message', m => msgs.push(m.toString()));
// Le menu de la Yato : on clique la voie demandee.
bot.on('windowOpen', async w => {
  await sleep(300);
  const want = voie.startsWith('l') ? 'Lumi' : 'bres';
  const it = w.slots.find(s => s && JSON.stringify(s).includes(want));
  if (it) { log('menu : clic sur', want, 'case', it.slot); await bot.clickWindow(it.slot, 0, 0).catch(() => {}); }
  else { log('menu sans la voie :', JSON.stringify(w.slots.filter(Boolean)).slice(0, 400)); bot.closeWindow(w); }
});
const ask = async cmd => { msgs = []; bot.chat(cmd); await sleep(350); return msgs.join(' '); };
const num = async (cmd, re = /data: (-?[0-9.]+)/) => parseFloat(((await ask(cmd)).match(re) || [0, 'NaN'])[1]);
const health = tag => num(`/data get entity @e[tag=${tag},limit=1] Health`);
const absorption = () => num('/data get entity @s AbsorptionAmount');
const myHealth = () => num('/data get entity @s Health');
const V = require('vec3');
const face = async () => { await bot.lookAt(new V(bot.entity.position.x, bot.entity.position.y + 1.62, bot.entity.position.z + 10), true); await sleep(200); };
const use = async slot => { await face(); bot.setQuickBarSlot(slot); await sleep(250); bot.activateItem(); await sleep(80); bot.deactivateItem(); };
const water = (x0, z0, x1, z1, y) => { let n = 0; for (let x = x0; x <= x1; x++) for (let z = z0; z <= z1; z++) { const b = bot.blockAt(new (require('vec3'))(x, y, z)); if (b && b.name === 'water') n++; } return n; };
const zombie = (tag, x, z) => bot.chat(`/summon zombie ${x} 65 ${z} {Tags:["cf_mannequin","${tag}"],PersistenceRequired:1b,Silent:1b,NoAI:1b,attributes:[{id:"minecraft:max_health",base:100}],Health:100f}`);
const hit = async tag => { const e = Object.values(bot.entities).filter(x => x.name === 'zombie').sort((a, b) => a.position.distanceTo(bot.entity.position) - b.position.distanceTo(bot.entity.position))[0]; if (!e) return log('pas de zombie'); bot.setQuickBarSlot(0); await sleep(150); bot.attack(e); };

bot.once('spawn', async () => {
  await sleep(2500);
  consoleCmd('op Tester'); await sleep(800);
  bot.chat('/cf stop'); await sleep(800);
  bot.chat('/cf test'); await sleep(3000);
  bot.chat('/cf change corrin'); await sleep(4500);   // le menu s'ouvre 2 s apres
  bot.chat('/cf clear'); await sleep(1500);
  bot.chat('/tp @s 0.5 65 0.5 0 0'); await sleep(800);
  log('objets :', bot.inventory.slots.filter(Boolean).map(s => (s.slot - 36) + ':' + s.name).join(' '));
  log('effets :', Object.values(bot.entity.effects || {}).map(e => e.id + ':' + (e.amplifier + 1)).join(' '));

  if (voie.startsWith('t')) {
    for (const kills of (process.argv[3] ? [] : [0, 1, 5])) {
      bot.chat('/cf kills ' + kills); await sleep(1800);
      bot.chat('/kill @e[type=zombie]'); await sleep(600);
      zombie('z', 0.5, 2.5); await sleep(1200);
      const h0 = await health('z');
      await hit(); await sleep(250);
      const h1 = await health('z');
      const trace = [];
      for (let i = 0; i < 8; i++) { await sleep(650); trace.push((await health('z')).toFixed(2)); }
      log(`kills=${kills} : 1er coup ${(h0 - h1).toFixed(2)} ; vie ensuite (1 mesure/s) : ${trace.join(' ')}`);
      // Un second coup sur une cible maudite : le bonus de Dragon Dechu.
      await hit(); await sleep(700);
      const a = await health('z'); await sleep(900); await hit(); await sleep(250); const b = await health('z');
      log(`kills=${kills} : coup sur cible maudite ${(a - b).toFixed(2)} (malediction comprise si elle a battu entre les deux mesures)`);
      await sleep(7000);
    }
    // Le Croc du Dragon : 2 coeurs, la Malediction, la trainee d'eau.
    bot.chat('/cf kills 0'); await sleep(1500);
    if (process.argv[3] !== 'vague') {
    bot.chat('/kill @e[type=zombie]'); await sleep(600);
    zombie('c', 0.5, 8.5); await sleep(1200);
    bot.chat('/tp @s 0.5 65 0.5 0 0'); await sleep(600);
    const c0 = await health('c');
    await face(); log('regard :', await ask('/data get entity @s Rotation'), await ask('/data get entity @s Pos'));
    await use(2); await sleep(900);
    const c1 = await health('c'); await sleep(4500); const c2 = await health('c');
    log(`Croc du Dragon : ${(c0 - c1).toFixed(2)} aussitot, ${(c0 - c2).toFixed(2)} apres la Malediction ; eau de la trainee : ${water(-2, 0, 2, 16, 65)} blocs`);
    await sleep(5000);
    log(`trainee 9,5 s apres : ${water(-2, 0, 2, 16, 65)} blocs d'eau`);
    // Sang Draconique : le carre de 10x10, 2 coeurs et la Malediction a l'atterrissage.
    bot.chat('/kill @e[type=zombie]'); await sleep(600);
    zombie('s', 2.5, 2.5); await sleep(1000);
    const s0 = await health('s');
    await use(1); await sleep(12000);
    const s1 = await health('s');
    const p = bot.entity.position;
    log(`Sang Draconique : position ${p.x.toFixed(1)} ${p.y.toFixed(1)} ${p.z.toFixed(1)} ; eau du carre : ${water(-8, -8, 8, 8, Math.floor(p.y))} blocs ; zombie -${(s0 - s1).toFixed(2)}`);
    await sleep(14000);
    log(`carre 20 s apres : ${water(-8, -8, 8, 8, 65)} blocs d'eau`);
    }
    // La vague : 2 coeurs au palier 0, la Malediction, l'eau laissee.
    bot.chat('/kill @e[type=zombie]'); await sleep(600);
    bot.chat('/tp @s 0.5 65 0.5 0 0'); await sleep(800);
    bot.chat('/summon zombie 0.5 65 10.5 {Tags:["cf_mannequin","u"],PersistenceRequired:1b,Silent:1b,attributes:[{id:"minecraft:max_health",base:100},{id:"minecraft:movement_speed",base:0}],Health:100f}'); await sleep(1000);
    const u0 = await health('u');
    bot.chat('/cf ult'); await sleep(600);
    await use(8); await sleep(1800);
    const u1 = await health('u');
    let top = 0; for (let i = 0; i < 6; i++) { top = Math.max(top, await num('/data get entity @e[tag=u,limit=1] Pos[1]')); await sleep(100); }
    log('Vague : hauteur du zombie pendant l ejection', (top - 65).toFixed(1), 'blocs (mesure partielle)');
    log(`Vague : zombie -${(u0 - u1).toFixed(2)} apres 3 s ; eau laissee : ${water(-6, 1, 6, 44, 65)} blocs`);
    await sleep(9000);
    let low = 999, lowAt = 0; const tl = Date.now(); for (let i = 0; i < 40; i++) { const h = await health('u'); if (h < low) { low = h; lowAt = Date.now() - tl; } }
    log('Vague : vie la plus basse du zombie ensuite', low.toFixed(2), 'a', (lowAt / 1000).toFixed(1), 's');
    const u2 = await health('u');
    log(`Vague : zombie -${(u0 - u2).toFixed(2)} apres la chute ; eau 15 s apres le depart : ${water(-6, 1, 6, 44, 65)} blocs`);
  } else {
    log('absorption de depart :', await absorption(), 'vie', await myHealth());
    bot.chat('/damage @s 3 minecraft:generic'); await sleep(700);
    log('apres 3 degats (Resistance I attendue : 2,4) : absorption', await absorption(), 'vie', await myHealth());
    // Hors de l'eau : rien ne revient.
    await sleep(3000);
    log('3 s plus tard hors de l eau : absorption', await absorption());
    // Le Croc pose de l'eau devant elle : elle y entre, les coeurs reviennent.
    await use(2); await sleep(800);
    log('trainee :', water(-2, 0, 2, 16, 65), 'blocs');
    bot.chat('/tp @s 0.5 65 4.5 0 0');
    const back = [];
    for (let i = 0; i < 7; i++) { await sleep(650); back.push((await absorption()).toFixed(1)); }
    log('dans l eau de Corrin, absorption (1 mesure/s) :', back.join(' '));
    // Tous les coeurs bleus perdus : plus de Resistance.
    bot.chat('/tp @s 0.5 65 -6.5 0 0'); await sleep(800);
    bot.chat('/damage @s 4 minecraft:generic'); await sleep(700);
    bot.chat('/damage @s 2 minecraft:generic'); await sleep(700);
    const h0 = await myHealth(), a0 = await absorption();
    bot.chat('/damage @s 5 minecraft:generic'); await sleep(700);
    log(`sans coeur bleu (absorption ${a0}) : 5 degats retirent ${(h0 - await myHealth()).toFixed(2)} de vie (5 attendu)`);
    // La pomme doree : ses 2 coeurs par-dessus, partent les premiers.
    await sleep(9000);
    await use(2); await sleep(600); bot.chat('/tp @s 0.5 65 4.5 0 0'); await sleep(6000);
    bot.chat('/tp @s 0.5 65 -6.5 0 0'); await sleep(600);
    log('coeurs bleus refaits :', await absorption());
    bot.chat('/effect give @s minecraft:absorption 30 0'); await sleep(900);
    log('avec Absorption I (4 bleus + 4 attendus) :', await absorption());
    bot.chat('/damage @s 5 minecraft:generic'); await sleep(700);
    log('apres 5 degats (Resistance I : 4, donc 4 restants) :', await absorption());
    bot.chat('/effect clear @s minecraft:absorption'); await sleep(900);
    log('effet retire (les bleus restent) :', await absorption());
    for (const kills of [2, 5]) {
      bot.chat('/cf kills ' + kills); await sleep(2500);
      log(`kills=${kills} : absorption ${await absorption()} ; effets ${Object.values(bot.entity.effects || {}).map(e => e.id + ':' + (e.amplifier + 1)).join(' ')} ; vie max ${bot.entity.attributes && JSON.stringify(bot.entity.attributes['minecraft:max_health'] || '')}`);
      const h = await myHealth(), a = await absorption();
      bot.chat('/damage @s 5 minecraft:generic'); await sleep(700);
      log(`kills=${kills} : 5 degats retirent ${((h + a) - (await myHealth()) - (await absorption())).toFixed(2)} (Resistance ${kills === 2 ? 'II : 3' : 'III : 2'})`);
    }
  }
  bot.chat('/cf kills 0'); await sleep(500);
  bot.chat('/cf clear'); await sleep(1000);
  bot.chat('/cf test'); await sleep(800); bot.quit(); process.exit(0);
});
