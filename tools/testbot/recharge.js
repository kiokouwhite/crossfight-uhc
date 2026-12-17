// Les capacites en recharge sur leur objet (hud/CooldownIcons) : l'icone grisee, le temps ecrit dessus.
// Une vraie partie (le mode test n'a pas de temps de recharge) : des robots solitaires, le premier joue Yuki et lance
// ses capacites. On relit custom_model_data sur leurs objets : « 1,N » (gris, N secondes) qui descend d'une seconde a
// la fois, puis plus rien quand la capacite est prete. Deux passes : le temps en bas a droite (le reglage de base),
// puis au milieu (100 + N) apres un clic sur la ligne « Temps de recharge » du menu /cf hud.
// Le serveur doit etre au lobby, hors mode test, avec le pack complet dans le dossier du plugin.
//   node recharge.js [sortie.txt]        ROBOTS=Rech1,Rech2   PERSO=yuki   SECONDES=30   GARDER=1 (ne pas arreter la partie)
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const comp = (it, t) => { const c = it && it.components && it.components.find(c => c.type === t); return c ? c.data : undefined; };
const number = it => { const d = comp(it, 'custom_model_data'); return d && d.floats && d.floats.length ? d.floats.map(f => Math.round(f)).join(',') : '-'; };
const model = it => String(comp(it, 'item_model') || '');
const lines = []; const say = (...a) => { log(...a); lines.push(a.join(' ')); };
let failures = 0; const check = (ok, what) => { if (!ok) failures++; say((ok ? 'ok    ' : 'ECHEC ') + what); };
(async () => {
  const names = (process.env.ROBOTS || 'Rech1,Rech2').split(',');
  const bots = []; for (const n of names) { bots.push(await mk(n)); await sleep(500); }
  for (const b of bots) { b.chat('/cf team create solo'); await sleep(700); }
  con('cf start');
  const b = bots[0];
  for (let i = 0; i < 30 && !b.has(/Choisissez votre personnage/); i++) await sleep(500);
  await sleep(1500); b.chat('/cf perso ' + (process.env.PERSO || 'yuki'));
  for (let i = 0; i < 200 && !b.has(/La partie commence/); i++) await sleep(1000);
  if (!b.has(/La partie commence/)) { say('ECHEC : la partie n\'a pas commence |', b.msgs.slice(-6).join(' | ')); process.exit(1); }
  await sleep(3000);
  const icons = [];
  for (let s = 0; s < 9; s++) {
    const it = b.inventory.slots[36 + s]; if (!it) continue;
    say('case', s, it.name, model(it) || '(sans icone)', number(it));
    if (model(it).startsWith('crossfight:icone/')) icons.push(s);
  }
  check(icons.length > 0, 'des objets de capacite portent une icone du pack (' + icons.length + ')');
  check(icons.every(s => number(b.inventory.slots[36 + s]) === '-'), 'pretes, aucune ne porte de nombre');

  // Une passe : lancer chaque capacite, suivre le nombre de son objet jusqu'a son retour.
  const pass = async (offset, label) => {
    for (const s of icons) { b.setQuickBarSlot(s); await sleep(200); b.activateItem(); await sleep(350); b.deactivateItem(); await sleep(250); }
    const seen = {}, last = {}; for (const s of icons) seen[s] = [];
    for (let t = 0; t < 4 * (+process.env.SECONDES || 30); t++) {
      for (const s of icons) { const n = number(b.inventory.slots[36 + s]); if (n !== last[s]) { last[s] = n; seen[s].push(n); } }
      // toutes revenues apres avoir compte : inutile d'attendre davantage
      if (t > 8 && icons.some(s => seen[s].length > 1) && icons.every(s => last[s] === '-')) break;
      await sleep(250);
    }
    let counted = 0, back = 0;
    for (const s of icons) {
      const run = seen[s].filter(n => n !== '-').map(n => +n.split(',')[1] - offset);
      if (!run.length) { say('  case', s, model(b.inventory.slots[36 + s]), ': pas de recharge'); continue; }
      // Le gris pose (1), un temps entre 1 et 99 qui ne fait que descendre, d'une seconde a la fois.
      const regular = seen[s].every(n => n === '-' || n.startsWith('1,')) && run.every((v, i) => v >= 1 && v <= 99 && (i === 0 || v === run[i - 1] - 1));
      const returned = seen[s][seen[s].length - 1] === '-';
      say('  case', s, model(b.inventory.slots[36 + s]), ':', seen[s].join(' > '));
      if (regular && run.length > 1) counted++;
      if (regular && returned && run[run.length - 1] === 1) back++;
      if (!regular) check(false, label + ' : decompte irregulier case ' + s);
    }
    check(counted > 0, label + ' : ' + counted + ' capacite(s) grisee(s), le temps descend d\'une seconde a la fois');
    check(back > 0, label + ' : ' + back + ' capacite(s) revenue(s) en couleurs apres « 1 »');
  };
  // Le reglage du joueur : la ligne « Temps de recharge » du menu /cf hud. Il est garde d'une partie a l'autre : on le
  // lit avant de s'en servir, et on le remet a sa valeur de base a la fin.
  const place = async (centred) => {
    b.chat('/cf hud'); await sleep(1200);
    const w = b.currentWindow;
    const title = i => JSON.stringify(comp(i, 'custom_name') || '');
    const k = w ? w.slots.findIndex((i, n) => i && n < w.inventoryStart && /Temps de recharge/.test(title(i))) : -1;
    if (k >= 0 && /au milieu/.test(title(w.slots[k])) !== centred) { await b.clickWindow(k, 0, 0); await sleep(900); }
    const w2 = b.currentWindow, now = w2 && k >= 0 && w2.slots[k] ? /au milieu/.test(title(w2.slots[k])) : null;
    if (b.currentWindow) b.closeWindow(b.currentWindow); await sleep(600);
    return k >= 0 && now === centred;
  };
  check(await place(false), 'menu /cf hud : la ligne « Temps de recharge » dit « en bas a droite »');
  await pass(0, 'en bas a droite');
  check(await place(true), 'menu /cf hud : un clic, la ligne dit « au milieu »');
  await pass(100, 'au milieu');
  check(await place(false), 'menu /cf hud : un clic, la ligne redit « en bas a droite »');

  say(failures ? 'ECHECS : ' + failures : 'TOUT PASSE');
  if (process.argv[2]) fs.writeFileSync(process.argv[2], lines.join('\n') + '\n');
  if (!process.env.GARDER) { con('cf stop'); await sleep(1500); }
  process.exit(failures ? 1 : 0);
})();
