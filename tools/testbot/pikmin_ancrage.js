// Forest of Hope est un Ancrage : la quete finie par un joueur donne le sifflet a chaque membre de son equipe, et a
// personne d'autre. Trois bots en vraie partie : Tester et Vic en duo, Autre en solitaire. Il faut que le lieu soit pose
// sur la map du serveur de test (node pikmin_lieu.js). Usage : node pikmin_ancrage.js
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const srv = '/home/user/testserver/server.out';
let seen = fs.readFileSync(srv, 'utf8').length;
function srvErrors(tag) {
  const s = fs.readFileSync(srv, 'utf8'); const part = s.slice(seen); seen = s.length;
  const bad = part.split('\n').filter(l => /ERROR|Exception|WARN|Could not pass|\tat com\.kiokouwhite/.test(l) && !/authlib|minecraftservices|Failed to connect|Services are unavailable|moved too quickly|moved wrongly|ViaVersion/.test(l));
  if (bad.length) log('## JOURNAL SERVEUR (' + tag + ') :\n' + bad.slice(0, 25).join('\n'));
}
const step = async (tag, f) => { log('=== ' + tag); try { await f(); } catch (e) { log('!! ECHEC ETAPE', tag, e.stack.split('\n').slice(0, 3).join(' / ')); } srvErrors(tag); };
const whistle = b => b.inventory.items().some(i => i.name === 'disc_fragment_5') ? 'oui' : 'non';

(async () => {
  const T = await mk('Tester'); await sleep(500); const V = await mk('Vic'); await sleep(500); const A = await mk('Autre'); await sleep(1500);
  con('op Tester'); await sleep(1000);
  const since = {}; const news = b => { const m = b.msgs.slice(since[b.username] || 0); since[b.username] = b.msgs.length; return m.join(' | ').slice(0, 700); };

  await step('une equipe de deux, une de un, et la partie', async () => {
    T.chat('/cf stop'); await sleep(4000); for (const b of [T, V, A]) { news(b); b.msgs.length = 0; since[b.username] = 0; }
    T.chat('/cf team create duo'); await sleep(900);
    const id = (T.msgs.join(' ').match(/\/cf team join (\d+)/) || [])[1];
    log('   equipe de Tester :', id || '?? ' + news(T));
    V.chat('/cf team join ' + id); await sleep(700); A.chat('/cf team create solo'); await sleep(800);
    log('   Vic :', news(V).slice(-120), '| Autre :', news(A).slice(-120));
    T.chat('/cf start'); await sleep(2000);
    T.chat('/cf perso yuki'); V.chat('/cf perso shoja'); A.chat('/cf perso yuki'); await sleep(800);
    for (let i = 0; i < 150 && !T.has(/La partie commence/); i++) await sleep(1000);
    log('   commence :', T.has(/La partie commence/));
    await sleep(3000); for (const b of [T, V, A]) { if (b.currentWindow) b.closeWindow(b.currentWindow); news(b); }
  });
  if (!T.has(/La partie commence/)) { log('!! la partie n\'a pas commence'); T.chat('/cf stop'); await sleep(1000); process.exit(1); }

  await step('Tester finit la quete : un sifflet pour lui et pour Vic, rien pour Autre', async () => {
    log('   avant : sifflet de Tester', whistle(T), '| de Vic', whistle(V), '| d\'Autre', whistle(A));
    T.chat('/cf structure liste'); await sleep(800); log('   lieu :', (news(T).match(/\[(Ancrage|Echo|Écho)\] forest_of_hope/i) || ['?'])[0]);
    T.chat('/cf quete lancer forest_of_hope'); await sleep(2000); T.chat('/cf quete finir forest_of_hope'); await sleep(4000);
    log('   Tester lit :', news(T).slice(-420));
    log('   Vic lit :', news(V).slice(-420));
    log('   Autre lit :', news(A).slice(-200) || '-');
    log('   apres : sifflet de Tester', whistle(T), '| de Vic', whistle(V), '| d\'Autre', whistle(A));
  });

  T.chat('/cf stop'); await sleep(3000);
  log('   partie arretee : sifflet de Tester', whistle(T), '| de Vic', whistle(V));
  for (const b of [T, V, A]) b.quit(); await sleep(500);
  log('FIN'); process.exit(0);
})();
