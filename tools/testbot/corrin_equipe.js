// La Benediction aquatique de Corrin sur son equipe, en vraie partie : un trio de robots, le premier joue Corrin et
// choisit la Lumiere. On relit l'absorption de chacun : les coeurs bleus donnes a toute l'equipe, leur perte, leur
// retour dans l'eau de Corrin (le Croc du Dragon) et pas ailleurs, puis la fin de la Benediction quand Corrin change.
// Le serveur doit etre au lobby, hors mode test.   node corrin_equipe.js
const { sleep, log, con, mk } = require('./partie_lib');
let failures = 0; const check = (ok, what) => { if (!ok) failures++; log((ok ? 'ok    ' : 'ECHEC ') + what); };
(async () => {
  const bots = []; for (const n of ['CorA', 'CorB', 'CorC']) { bots.push(await mk(n)); await sleep(500); }
  const [a, b, c] = bots;
  for (const x of bots) con('op ' + x.username);
  await sleep(800);
  a.on('windowOpen', async w => { await sleep(300); const it = w.slots.find(s => s && JSON.stringify(s).includes('Lumi')); if (it) await a.clickWindow(it.slot, 0, 0).catch(() => {}); });
  a.chat('/cf team create trio'); await sleep(700); b.chat('/cf team join 1'); c.chat('/cf team join 1'); await sleep(1000);
  // La licence du trio est tiree au sort : on relance jusqu'a Fire Emblem.
  for (let essai = 0; essai < 25; essai++) {
    a.msgs.length = 0; con('cf start');
    for (let i = 0; i < 30 && !a.has(/Choisissez votre personnage/); i++) await sleep(500);
    if (a.has(/Licence : FIRE EMBLEM/)) break;
    con('cf stop'); await sleep(2500);
  }
  if (!a.has(/Licence : FIRE EMBLEM/)) { log('ECHEC : pas de partie en Fire Emblem'); process.exit(1); }
  await sleep(1500); a.chat('/cf perso corrin'); await sleep(500); b.chat('/cf perso marth'); await sleep(500); c.chat('/cf perso takumi');
  for (let i = 0; i < 200 && !a.has(/La partie commence/); i++) await sleep(1000);
  if (!a.has(/La partie commence/)) { log('ECHEC : la partie n\'a pas commence |', a.msgs.slice(-6).join(' | ')); process.exit(1); }
  await sleep(34000);   // les 30 secondes d'invincibilite du debut de partie
  const abs = async x => { x.msgs.length = 0; x.chat('/data get entity @s AbsorptionAmount'); await sleep(500); return parseFloat(((x.msgs.join(' ').match(/data: (-?[0-9.]+)/)) || [0, 'NaN'])[1]); };
  check(await abs(a) === 4 && await abs(b) === 4 && await abs(c) === 4, `2 coeurs bleus pour Corrin et ses deux allies (${await abs(a)} ${await abs(b)} ${await abs(c)})`);
  // L'allie perd ses coeurs bleus : ils ne reviennent pas tout seuls.
  b.chat('/damage @s 3 minecraft:magic'); await sleep(800);
  const lost = await abs(b); await sleep(5000);
  check(lost < 4 && await abs(b) === lost, `un allie blesse (${lost}) ne regagne rien hors de l'eau`);
  // Dans une eau ordinaire non plus.
  b.chat('/setblock ~ ~ ~ minecraft:water'); await sleep(5000);
  check(await abs(b) === lost, 'ni dans une eau ordinaire (' + await abs(b) + ')');
  b.chat('/setblock ~ ~ ~ minecraft:air'); await sleep(500);
  // Corrin crache son Croc sur lui : 1 coeur bleu rendu au passage, puis l'eau de Corrin le regenere.
  a.chat(`/tp @s ${b.username}`); await sleep(800); a.chat('/tp @s ~ ~ ~-4 0 0'); await sleep(1000);
  const before = await abs(b);
  a.setQuickBarSlot(2); await sleep(300); a.activateItem(); await sleep(80); a.deactivateItem(); await sleep(6000);
  check(await abs(b) === 4, `apres le Croc du Dragon de Corrin, l'allie dans la trainee retrouve ses coeurs bleus (${before} -> ${await abs(b)})`);
  // Corrin change de personnage : la Benediction de l'equipe s'arrete.
  b.chat('/damage @s 2 minecraft:magic'); await sleep(800);
  con('cf stop'); await sleep(3000);
  check(await abs(b) === 0 && await abs(c) === 0, `partie arretee : plus de coeurs bleus (${await abs(b)} ${await abs(c)})`);
  log(failures ? failures + ' ECHEC(S)' : 'tout est bon');
  con('cf stop'); await sleep(1500); process.exit(failures ? 1 : 0);
})();
