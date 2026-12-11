// Le scenario Safe Miners, en vraie partie, avec deux bots chacun dans son equipe : sous la couche 32 de la map, ce qui
// ne vient pas d'un joueur ne retire que la moitie (chute, lave, monstre) ; au-dessus, ou scenario decoche, tout ; le coup
// d'un joueur compte en entier, et sa victime n'est plus protegee pendant 10 secondes. Avant la partie : le menu des
// scenarios de l'administrateur (quatre rangees, Safe Miners au bout de la premiere, le scenario en chantier dessous).
// Les degats viennent de la commande /damage de la console ; la vie est lue par le bot. Usage : node safe_miners.js
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
const monde = 'minecraft:' + (fs.readFileSync('/home/user/testserver/plugins/CrossfightUHC/config.yml', 'utf8').match(/^world:\n(?:\s+#.*\n)*\s+name:\s*(\S+)/m) || [])[1];
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly|Via/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };
const X = 300, Z = 300;                                   // ou l'on creuse les deux abris de l'essai
const dans = c => con('execute in ' + monde + ' run ' + c);

(async () => {
  const T = await mk('Tester'); await sleep(500); const V = await mk('Vic'); await sleep(1500);
  con('op Tester'); await sleep(1000);
  const since = {}; const news = b => { const m = b.msgs.slice(since[b.username] || 0); since[b.username] = b.msgs.length; return m.join(' | ').slice(0, 600); };
  // Un coup de la console : la vie remise a fond, puis ce que le coup retire (en points de vie).
  const coup = async (source, attente) => {
    con('effect give Tester minecraft:instant_health 1 20 true'); await sleep(900);
    const avant = T.health; con('damage Tester 6 ' + source); await sleep(attente || 900);
    return Math.round((avant - T.health) * 100) / 100;
  };
  // Une cellule de pierre d'une case sur deux de haut, le sol a y - 1.
  const cellule = async (x, y, z) => {
    dans(`fill ${x - 1} ${y - 1} ${z - 1} ${x + 1} ${y + 2} ${z + 1} minecraft:stone`); await sleep(400);
    dans(`fill ${x} ${y} ${z} ${x} ${y + 1} ${z} minecraft:air`); await sleep(400);
  };
  const abri = async y => {                                 // Tester dans sa cellule, a cette hauteur
    await cellule(X, y, Z); dans(`tp Tester ${X + .5} ${y} ${Z + .5}`); await sleep(1500);
    return Math.round(T.entity.position.y * 10) / 10;
  };
  const MONSTRE = 'minecraft:mob_attack by @e[tag=sm_essai,limit=1]', JOUEUR = 'minecraft:player_attack by Vic';

  await step('le menu des scenarios : quatre rangees, Safe Miners se coche', async () => {
    T.chat('/cf stop'); await sleep(4000); T.chat('/cf scenario safeminers non'); await sleep(800); news(T);
    T.setQuickBarSlot(4); await sleep(400);
    const ouvert = new Promise(r => T.once('windowOpen', r)); T.activateItem();
    const w = await Promise.race([ouvert, sleep(4000).then(() => null)]);
    if (!w) { log('   le menu ne s\'est pas ouvert (objet tenu :', (T.heldItem || {}).name, ')'); return; }
    const nom = i => w.slots[i] ? w.slots[i].name : '-';
    log('   cases du coffre :', w.inventoryStart, '| case 16 :', nom(16), '| case 17 :', nom(17), '| case 19 :', nom(19), '| case 20 :', nom(20));
    await T.clickWindow(16, 0, 0); await sleep(600); T.closeWindow(w); await sleep(900);
    log('   apres le clic :', news(T).slice(-160));
    T.chat('/cf scenario'); await sleep(700); log('   liste :', (news(T).match(/Safe Miners[^|]*/) || ['?'])[0]);
  });

  await step('deux equipes, et la partie', async () => {
    for (const b of [T, V]) { b.msgs.length = 0; since[b.username] = 0; }
    T.chat('/cf team create solo'); await sleep(800); V.chat('/cf team create solo'); await sleep(800);
    T.chat('/cf start'); await sleep(2000);
    T.chat('/cf perso yuki'); V.chat('/cf perso shoja'); await sleep(800);
    for (let i = 0; i < 150 && !T.has(/La partie commence/); i++) await sleep(1000);
    log('   commence :', T.has(/La partie commence/), '| scenarios annonces :', (T.msgs.join(' | ').match(/Sc[eé]narios : [^|]*/) || ['?'])[0]);
    await sleep(3000); for (const b of [T, V]) { if (b.currentWindow) b.closeWindow(b.currentWindow); news(b); }
  });
  const depart = Date.now();
  if (!T.has(/La partie commence/)) { log('!! la partie n\'a pas commence'); T.chat('/cf stop'); await sleep(1000); process.exit(1); }
  for (const b of [T, V]) b.on('windowOpen', w => setTimeout(() => { try { b.closeWindow(w); } catch (e) {} }, 150));

  await step('sous la couche 32 : la moitie', async () => {
    dans(`forceload add ${X - 16} ${Z - 16} ${X + 16} ${Z + 16}`); await sleep(1500);
    log('   Tester a y =', await abri(20), '| armure :', T.armor());
    // Le monstre et l'autre joueur, chacun dans sa cellule, a l'ecart.
    await cellule(X + 5, 20, Z); dans(`summon minecraft:zombie ${X + 5.5} 20 ${Z + .5} {NoAI:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Tags:["sm_essai"]}`);
    await cellule(X - 5, 20, Z); dans(`tp Vic ${X - 4.5} 20 ${Z + .5}`); await sleep(1500);
    const reste = 33000 - (Date.now() - depart); if (reste > 0) { log('   (fin de l\'invincibilite du depart dans', Math.round(reste / 1000), 's)'); await sleep(reste); }
    log('   chute de 6 :', await coup('minecraft:fall'), '| lave de 6 :', await coup('minecraft:lava'), '| noyade de 6 :', await coup('minecraft:drown'), '| monstre de 6 :', await coup(MONSTRE));
    log('   jamais reduits, vide de 6 :', await coup('minecraft:out_of_world'), '| generique (plugin) de 6 :', await coup('minecraft:generic'));
  });

  await step('le coup d\'un joueur : entier, puis 10 secondes sans protection', async () => {
    log('   coup de Vic de 6 :', await coup(JOUEUR));
    log('   chute juste apres :', await coup('minecraft:fall'), '| monstre juste apres :', await coup(MONSTRE));
    await sleep(10500);
    log('   chute 12 s apres le coup :', await coup('minecraft:fall'));
  });

  await step('a la couche 32 et au-dessus : tout', async () => {
    log('   Tester a y =', await abri(32)); log('   chute de 6 :', await coup('minecraft:fall'));
    log('   Tester a y =', await abri(40));
    log('   chute de 6 :', await coup('minecraft:fall'), '| lave de 6 :', await coup('minecraft:lava'), '| noyade de 6 :', await coup('minecraft:drown'), '| monstre de 6 :', await coup(MONSTRE), '| coup de Vic de 6 :', await coup(JOUEUR));
  });

  await step('scenario decoche : tout, meme en bas', async () => {
    log('   Tester a y =', await abri(20));
    T.chat('/cf scenario safeminers non'); await sleep(800);
    log('   chute de 6 :', await coup('minecraft:fall'), '| monstre de 6 :', await coup(MONSTRE));
    T.chat('/cf scenario safeminers oui'); await sleep(800);
    log('   recoche (le coup de Vic date de moins de 10 s ?), chute de 6 :', await coup('minecraft:fall'));
    await sleep(10500); log('   10 s plus tard, chute de 6 :', await coup('minecraft:fall'));
  });

  await step('fin', async () => {
    con('kill @e[tag=sm_essai]'); dans(`forceload remove ${X - 16} ${Z - 16} ${X + 16} ${Z + 16}`);
    T.chat('/cf scenario safeminers non'); await sleep(600); T.chat('/cf stop'); await sleep(3000);
  });
  log('FIN'); await sleep(500); process.exit(0);
})();
