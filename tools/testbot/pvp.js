// Mode PvP (/cf pvp) : deux bots, un match en 1v1 de deux manches gagnantes dans la fosse de Ferox (mises a terre par
// /damage), le retour au lobby, puis un match seul contre des mannequins sur la plateforme, un lieu comme map, et la
// fermeture. Chaque ligne dit ce qui est attendu et ce qui est lu.
const { sleep, log, con, mk } = require('./partie_lib');
const where = b => b.game.dimension.replace('minecraft:', '') + ' ' + b.entity.position.floored() + ' ' + b.game.gameMode;
const last = (b, re) => (b.msgs.filter(m => re.test(m)).pop() || '-').slice(0, 150);
let bad = 0; const ok = (what, cond, seen) => { if (!cond) bad++; log((cond ? 'OK   ' : 'ECHEC') + ' ' + what + (seen === undefined ? '' : ' | ' + seen)); };
(async () => {
  const a = await mk('Rouge'); await sleep(3000); const b = await mk('Bleu'); await sleep(3000);
  con('cf stop'); await sleep(2000); con('op Rouge'); await sleep(500);
  a.chat('/cf pvp rejoindre'); await sleep(600); ok('rejoindre refuse quand le mode est ferme', a.has(/n'est pas ouvert/));
  b.chat('/cf pvp ouvrir'); await sleep(600); ok('ouvrir refuse a un joueur sans droits', b.has(/pas la permission/));
  con('cf pvp ouvrir'); await sleep(1500); ok('mode ouvert', a.has(/mode PvP est ouvert/));
  for (const [k, v] of [['format', '1v1'], ['manches', '2'], ['preparation', '2'], ['duree', '60'], ['pommes', '2'], ['armure', 'fer'], ['map-tournante', 'non'], ['mannequins', 'oui']]) con('cf pvp regle ' + k + ' ' + v);
  con('cf pvp map ferox'); await sleep(800);
  a.chat('/cf pvp regle manches 99'); await sleep(500); ok('valeur hors bornes refusee', a.has(/manches : 1 . 10/));
  a.chat('/cf pvp rejoindre rouge'); b.chat('/cf pvp rejoindre bleu'); await sleep(800);
  ok('equipes', a.has(/Rouge rejoint/) && b.has(/Bleu rejoint/));
  a.chat('/cf pvp perso marth'); b.chat('/cf pvp perso corrin'); await sleep(600); ok('personnages', a.has(/Tu joueras Marth/) && b.has(/Tu joueras Corrin/), last(b, /Tu joueras/));
  a.chat('/cf start'); await sleep(500); ok('/cf start refuse', a.has(/mode PvP est ouvert : ferme/));
  a.chat('/cf test'); await sleep(500); ok('/cf test refuse', a.msgs.filter(m => /mode PvP est ouvert : ferme/.test(m)).length >= 2);
  a.chat('/cf pvp lancer'); await sleep(1500);
  ok('manche 1 : dans la fosse, en survie', /survival/.test(where(a)) && /survival/.test(where(b)), where(a) + ' / ' + where(b));
  ok('kit : arme, capacites, pommes, armure de fer', /golden_applex2/.test(a.inv()) && /iron_helmet/.test(a.armor()), a.inv().slice(0, 120) + ' | ' + a.armor());
  a.chat('/damage Bleu 200 minecraft:player_attack by Rouge'); await sleep(700);
  ok('pas de degats pendant la preparation', b.game.gameMode === 'survival', 'vie ' + b.health);
  await sleep(2500);
  a.chat('/damage Bleu 5 minecraft:player_attack by Rouge'); await sleep(700); ok('degats en combat', b.health < 20, 'vie ' + b.health);
  a.chat('/damage Bleu 200 minecraft:player_attack by Rouge'); await sleep(1000);
  ok('Bleu a terre, spectateur, sans mourir', b.game.gameMode === 'spectator' && b.has(/Bleu est . terre \(par Rouge\)/), last(a, /terre/));
  ok('manche pour les rouges', a.has(/Manche pour les rouges/), last(a, /Score/));
  await sleep(8500);
  ok('manche 2 : Bleu de retour en survie, tout neuf', b.game.gameMode === 'survival' && b.health === 20, where(b) + ' vie ' + b.health);
  con('kill Bleu'); await sleep(8500);
  ok('/kill pendant la manche vaut une mise a terre', a.has(/Victoire des rouges 2 . 0/), last(a, /Victoire|Score/));
  ok('retour au lobby, en aventure, inventaire vide', a.game.gameMode === 'adventure' && b.game.gameMode === 'adventure' && a.inv() === '', where(a) + ' / ' + where(b) + ' | ' + a.inv());
  ok('mises a terre comptees', a.has(/Rouge : 1 mise/) || a.has(/Rouge : 2 mise/), last(a, /mise\(s\)/));
  // L'hote compose : equipe, licence et personnage de chacun.
  b.chat('/cf pvp equipe Rouge bleu'); await sleep(500); ok('composer les equipes refuse sans droits', b.msgs.filter(m => /pas la permission/.test(m)).length >= 2);
  a.chat('/cf pvp equipe Bleu aucune'); await sleep(600); ok('hote : retirer Bleu de son equipe', a.has(/Bleu n'est plus dans une/), last(a, /Bleu/));
  a.chat('/cf pvp equipe Bleu rouge'); await sleep(600); ok('hote : equipe pleine refusee (1v1)', a.has(/quipe rouge est compl/), last(a, /compl/));
  a.chat('/cf pvp equipe Bleu bleu'); await sleep(600); ok('hote : Bleu remis chez les bleus', b.has(/Bleu rejoint l'.quipe bleu \(plac. par Rouge\)/), last(b, /rejoint/));
  a.chat('/cf pvp licence Bleu valorant'); await sleep(600); ok('hote : licence attribuee', b.has(/t'attribue la licence VALORANT/i), last(b, /licence/));
  b.chat('/cf pvp perso marth'); await sleep(600); ok('personnage hors licence refuse', b.has(/Ta licence est/), last(b, /licence/));
  a.chat('/cf pvp attribuer Bleu corrin'); await sleep(600); ok('hote : personnage attribue', b.has(/t'attribue Corrin/), last(b, /attribue/));
  a.chat('/cf pvp licence Bleu libre'); await sleep(600); ok('hote : licence libre', b.has(/librement ton personnage/));
  // Seul contre des mannequins, sur la plateforme.
  b.chat('/cf pvp quitter'); await sleep(600); con('cf pvp map plateforme'); con('cf pvp regle manches 1'); await sleep(500);
  a.chat('/cf pvp lancer'); await sleep(4500);
  ok('seul contre un mannequin, sur la plateforme', /survival/.test(where(a)) && a.has(/Plateforme/), where(a));
  const z = Object.values(a.entities).filter(e => e.name === 'zombie');
  ok('un mannequin en face', z.length === 1, z.length + ' zombie(s)');
  con('execute as @e[tag=cf_pvp] run damage @s 500 minecraft:player_attack by Rouge'); await sleep(7500);
  ok('mannequin a terre : victoire', a.has(/Un mannequin est . terre/) && a.msgs.filter(m => /Victoire des rouges/.test(m)).length >= 2, last(a, /mannequin|Victoire/));
  await sleep(1000);
  // Un lieu comme map.
  a.chat('/cf pvp map'); await sleep(300); con('cf pvp map'); await sleep(600);
  con('cf pvp map hades'); await sleep(800); a.chat('/cf pvp lancer'); await sleep(6000);
  ok('un lieu comme map (hades)', /survival/.test(where(a)) && !/Plateforme/.test(last(a, /Le match commence/)), last(a, /Le match commence|ne peut pas servir/) + ' | ' + where(a));
  a.chat('/cf pvp arreter'); await sleep(1500); ok('match arrete, retour au lobby', a.game.gameMode === 'adventure' && a.has(/Le match est arr/), where(a));
  con('cf pvp fermer'); await sleep(1500); ok('mode ferme', a.has(/mode PvP est ferm/));
  a.chat('/cf status'); await sleep(600); log('   etat :', last(a, /Etat|etat|Lobby|lobby/));
  log(bad ? '== ' + bad + ' ECHEC(S)' : '== tout est bon');
  a.quit(); b.quit(); await sleep(500); process.exit(bad ? 1 : 0);
})();
