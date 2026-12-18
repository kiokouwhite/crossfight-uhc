// Les custom HUD, vus par un bot sur le serveur de test : les petits packs empiles, un par custom HUD (demande, adresse,
// empreinte, retrait, l'un qui remplace l'autre), le texte envoye dans la barre d'action selon l'etat du joueur, le
// message partage avec la barre des capacites, le menu de /cf hud et le choix garde a la reconnexion. Le bot ne voit pas d'image : il ecrit chaque texte recu dans un
// fichier que tools/hud_apercu.py dessine comme le client (python3 tools/hud_apercu.py <fichier> <dossier> --fond).
// Il faut le pack complet depose dans plugins/CrossfightUHC/ du serveur de test (le plugin le distribue alors
// lui-meme, avec le pack du HUD), et le serveur lance SANS -Dcrossfight.pack (les reponses du bot comptent).
// Usage : node custom_hud.js [fichier de sortie]
const { sleep, log, con, mk } = require('./partie_lib');
const nbt = require('prismarine-nbt');
const fs = require('fs');
const http = require('http');
const crypto = require('crypto');
const sortie = process.argv[2] || 'custom_hud_lignes.txt';
const HUD_ID = 'f0a3b3d2';      // remplace au premier pack recu qui n'est pas le pack principal

// Les morceaux (police, texte) d'un composant, la police et le gras herites du parent. Un morceau en gras porte
// « +gras » apres sa police : chaque caractere avance alors d'un pixel de plus (tools/hud_apercu.py le sait).
function morceaux(c, police, out, gras) {
  const nom = () => police + (gras ? '+gras' : '');
  if (typeof c === 'string') { if (c) out.push([nom(), c]); return out; }
  if (Array.isArray(c)) { for (const x of c) morceaux(x, police, out, gras); return out; }
  if (!c || typeof c !== 'object') return out;
  police = c.font || police;
  if (c.bold !== undefined) gras = c.bold === true || c.bold === 1 || c.bold === 'true';
  if (typeof c.text === 'string' && c.text) out.push([nom(), c.text]);
  if (typeof c[''] === 'string' && c['']) out.push([nom(), c['']]);       // un texte nu dans une liste de composants
  if (c.extra) for (const x of c.extra) morceaux(x, police, out, gras);
  return out;
}
const hexa = s => Array.from(s).map(ch => ch.codePointAt(0).toString(16)).join(',');
const telecharge = url => new Promise((res, rej) => http.get(url, r => { const b = []; r.on('data', d => b.push(d)); r.on('end', () => res({ code: r.statusCode, corps: Buffer.concat(b) })); }).on('error', rej));

function branche(b, etat) {
  // partie_lib refuse tous les packs : ici le bot les accepte et les dit charges, comme un client qui a dit oui.
  b._client.removeAllListeners('add_resource_pack');
  b._client.on('add_resource_pack', d => {
    etat.packs.push({ uuid: d.uuid, url: d.url, hash: d.hash, force: d.forced });
    if (etat.refuse) { b._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }); return; }
    b._client.write('resource_pack_receive', { uuid: d.uuid, result: 3 });
    setTimeout(() => b._client.write('resource_pack_receive', { uuid: d.uuid, result: 0 }), etat.delai || 400);
  });
  b._client.on('remove_resource_pack', d => etat.retraits.push(d.uuid === undefined ? 'tous' : d.uuid));
  b._client.on('action_bar', d => {
    let c; try { c = nbt.simplify(d.text); } catch (e) { c = d.text; }
    etat.barres.push(morceaux(c, 'minecraft:default', []));
    etat.brut = c;
  });
}
const dernier = etat => etat.barres[etat.barres.length - 1] || [];
const polices = m => [...new Set(m.map(x => x[0].replace('+gras', '')))].join(' + ') || '(vide)';
const lignes = [];
const note = (nom, m) => { lignes.push([nom, ...m.flatMap(([p, t]) => [p, hexa(t)])].join('\t')); log('   ' + nom + ' :', m.length, 'morceau(x),', m.reduce((n, x) => n + Array.from(x[1]).length, 0), 'caracteres, polices', polices(m)); };
let echecs = 0;
const attendu = (ok, texte) => { log((ok ? '  ok  ' : '  !! ECHEC  ') + texte); if (!ok) echecs++; };

const dansMenu = (w, libelle) => w ? w.slots.findIndex((s, i) => s && i < w.inventoryStart && JSON.stringify(s).includes(libelle)) : -1;
async function choisir(b, libelle) {
  if (b.currentWindow) { try { b.closeWindow(b.currentWindow); } catch (e) {} await sleep(300); }
  b.chat('/cf hud');
  // Le menu de /cf hud : la fenetre qui porte la ligne « HUD de base ».
  for (let i = 0; i < 30 && dansMenu(b.currentWindow, 'HUD de base') < 0; i++) await sleep(150);
  const w = b.currentWindow;
  if (dansMenu(w, 'HUD de base') < 0) { log('!! pas de menu de /cf hud', w ? '(fenetre ouverte : ' + JSON.stringify(w.title).slice(0, 80) + ')' : ''); return false; }
  const slot = dansMenu(w, libelle);
  if (slot < 0) { log('!! pas de ligne', libelle, 'dans le menu'); return false; }
  await b.clickWindow(slot, 0, 0).catch(() => {});
  await sleep(700);
  if (b.currentWindow) { try { b.closeWindow(b.currentWindow); } catch (e) {} }
  await sleep(300);
  return true;
}

(async () => {
  let etat = { packs: [], retraits: [], barres: [] };
  let T = await mk('Tester'); branche(T, etat);
  await sleep(1500); con('op Tester'); con('gamemode survival Tester'); await sleep(4500);
  if (T.health <= 0) { T._client.write('client_command', { actionId: 0 }); await sleep(800); }

  log('== 1. connexion : le pack principal seul (HUD de base)');
  attendu(etat.packs.length === 1, 'un seul pack demande a la connexion : ' + etat.packs.map(p => p.url).join(' , '));
  const principal = etat.packs[0] || {};
  attendu(etat.barres.every(m => !polices(m).includes('custom_hud')), 'aucun dessin de HUD dans la barre d\'action');

  log('== 2. choix du custom HUD 1 : le petit pack est demande, puis le dessin arrive');
  await choisir(T, 'Custom HUD 1'); await sleep(2500);
  const hud = etat.packs.find(p => p.uuid !== principal.uuid) || {};
  attendu(!!hud.url && /\/hud-[0-9a-f]{8}\.zip$/.test(hud.url), 'pack du HUD demande : ' + hud.url + ' (uuid ' + hud.uuid + ')');
  if (hud.url) {
    const r = await telecharge(hud.url.replace(/\/\/[^:/]+/, '//127.0.0.1'));
    const sha = crypto.createHash('sha1').update(r.corps).digest('hex');
    attendu(r.code === 200 && sha === hud.hash, 'le plugin sert ce pack : ' + r.code + ', ' + r.corps.length + ' octets, empreinte ' + sha + (sha === hud.hash ? ' = celle annoncee' : ' != ' + hud.hash));
    const jar = fs.readFileSync(__dirname + '/../../src/main/resources/hud_pack.sha1', 'utf8').trim();
    attendu(sha === jar, 'c\'est le pack du depot (hud_pack.sha1)');
  }
  attendu((dernier(etat)[0] || [])[0] === 'crossfight:custom_hud1', 'barre d\'action : le dessin d\'abord, dans la police ' + polices(dernier(etat)));
  attendu(/shadow_color/.test(JSON.stringify(etat.brut)), 'le dessin est envoye sans ombre (shadow_color)');
  note('serveur_hud1_plein', dernier(etat));

  log('== 3. la vie baisse : le dessin change');
  const avant = JSON.stringify(dernier(etat));
  con('damage Tester 9'); await sleep(1200);
  attendu(JSON.stringify(dernier(etat)) !== avant, 'nouveau texte apres 9 points de degats (vie ' + T.health + ')');
  note('serveur_hud1_blesse', dernier(etat));
  const n0 = etat.barres.length; await sleep(3000);
  log('   renvois sans changement en 3 s :', etat.barres.length - n0);

  log('== 4. un message de capacite : il est ecrit avec le dessin, dans la police haussee');
  // Le mode test (la pomme doree en case 43 le signale) : un personnage, donc la barre des capacites.
  const enTest = () => T.inventory.slots[43] && T.inventory.slots[43].name === 'golden_apple';
  if (!enTest()) { T.chat('/cf test'); await sleep(2500); }
  T.chat('/cf change marth'); await sleep(1800); T.chat('/cf heal'); await sleep(500);
  T.setQuickBarSlot(1); await sleep(150); T.activateItem(); await sleep(80); T.deactivateItem(); await sleep(900);
  let avecMessage = etat.barres.slice().reverse().find(m => m.length > 1);
  attendu(!!avecMessage, 'un texte a plusieurs morceaux est arrive : ' + (avecMessage ? polices(avecMessage) : 'aucun'));
  if (avecMessage) {
    attendu(avecMessage.some(x => /custom_hud_(texte|icones)/.test(x[0])), 'le message est dans une police haussee');
    attendu(!avecMessage.some(x => /^(minecraft:default|crossfight:icones)/.test(x[0])), 'plus rien dans les polices basses');
    log('   message :', JSON.stringify(avecMessage.filter(x => !/custom_hud[12]$/.test(x[0])).map(x => x[1]).join('')));
    note('serveur_hud1_message', avecMessage);
  }

  // L'orbe au dragon du coin de l'ecran est une image portee par la case des bottes (case 8).
  const orbe = () => /ult_/.test(JSON.stringify(T.inventory.slots[8] || ''));
  attendu(orbe(), 'custom HUD 1 : l\'orbe au dragon reste dans le coin (case des bottes)');

  log('== 5. choix du custom HUD 2 : son propre petit pack remplace celui du HUD 1');
  const nPacks = etat.packs.length;
  await sleep(2500); await choisir(T, 'Custom HUD 2'); await sleep(2500);
  const hud2 = etat.packs.slice(nPacks).find(p => p.uuid !== principal.uuid && p.uuid !== hud.uuid) || {};
  attendu(!!hud2.url && /\/hud2-[0-9a-f]{8}\.zip$/.test(hud2.url), 'pack du HUD 2 demande : ' + hud2.url + ' (uuid ' + hud2.uuid + ')');
  attendu(etat.retraits.includes(hud.uuid), 'le pack du HUD 1 est retire : ' + JSON.stringify(etat.retraits));
  if (hud2.url) {
    const r = await telecharge(hud2.url.replace(/\/\/[^:/]+/, '//127.0.0.1'));
    const sha = crypto.createHash('sha1').update(r.corps).digest('hex');
    attendu(r.code === 200 && sha === hud2.hash, 'le plugin sert ce pack : ' + r.code + ', ' + r.corps.length + ' octets, empreinte ' + sha + (sha === hud2.hash ? ' = celle annoncee' : ' != ' + hud2.hash));
    const jar = fs.readFileSync(__dirname + '/../../src/main/resources/hud2_pack.sha1', 'utf8').trim();
    attendu(sha === jar, 'c\'est le pack du depot (hud2_pack.sha1)');
  }
  const seul2 = etat.barres.slice().reverse().find(m => m.length === 1) || [];
  attendu(dernier(etat).some(x => x[0] === 'crossfight:custom_hud2'), 'barre d\'action dans la police ' + polices(dernier(etat)));
  await sleep(3500);
  attendu(!orbe(), 'custom HUD 2 : plus d\'orbe au dragon dans le coin (' + JSON.stringify(T.inventory.slots[8] || null).slice(0, 60) + ')');
  note('serveur_hud2', dernier(etat));
  const avec2 = etat.barres.slice().reverse().find(m => m.length > 1 && m[0][0] === 'crossfight:custom_hud2');
  if (avec2) { attendu(avec2.some(x => /^(minecraft:default|crossfight:icones)/.test(x[0])), 'HUD 2 : le message garde ses polices (' + polices(avec2) + ')'); note('serveur_hud2_message', avec2); }

  log('== 6. reconnexion : le choix est garde, les deux packs partent ensemble');
  T.quit(); await sleep(2500);
  etat = { packs: [], retraits: [], barres: [] };
  T = await mk('Tester'); branche(T, etat); await sleep(6500);
  attendu(etat.packs.length === 2 && etat.packs.some(p => p.uuid === hud2.uuid && /\/hud2-/.test(p.url)), 'deux packs demandes, dont celui du HUD 2 : ' + etat.packs.map(p => p.url.replace(/^.*\//, '')).join(' , '));
  attendu(dernier(etat).some(x => x[0] === 'crossfight:custom_hud2'), 'le custom HUD 2 revient tout seul : ' + polices(dernier(etat)));
  note('serveur_hud2_reconnexion', dernier(etat));

  log('== 7. retour au HUD de base : le petit pack est retire, la barre d\'action videe');
  await choisir(T, 'HUD de base'); await sleep(1500);
  attendu(etat.retraits.includes(hud2.uuid), 'retrait du pack du HUD 2 : ' + JSON.stringify(etat.retraits));
  // (Avec un personnage, la barre des capacites reprend aussitot la place, telle quelle.)
  attendu(!polices(dernier(etat)).includes('custom_hud'), 'plus de dessin dans la barre d\'action (' + polices(dernier(etat)) + ')');
  const n1 = etat.barres.length; await sleep(2500);
  attendu(etat.barres.slice(n1).every(m => !polices(m).includes('custom_hud')), 'plus de dessin ensuite');
  attendu(/ult_/.test(JSON.stringify(T.inventory.slots[8] || '')), 'HUD de base : l\'orbe au dragon est revenu');

  log('== 8. pack du HUD refuse : le joueur garde le HUD de base et le serveur le lui dit');
  etat.refuse = true;
  await choisir(T, 'Custom HUD 1'); await sleep(2500);
  attendu(T.has(/custom HUD n'a pas/), 'message de refus recu : ' + (T.msgs.filter(m => /custom HUD/i.test(m)).slice(-1)[0] || 'aucun'));
  attendu(!polices(dernier(etat)).includes('custom_hud'), 'pas de dessin : ' + polices(dernier(etat)));
  etat.refuse = false;
  await choisir(T, 'HUD de base'); await sleep(800);

  fs.writeFileSync(sortie, lignes.join('\n') + '\n');
  log(echecs ? '!! ' + echecs + ' ECHEC(S)' : 'TOUT EST BON', '| textes ecrits dans', sortie);
  T.quit(); await sleep(500); log('FIN'); process.exit(echecs ? 1 : 0);
})();
