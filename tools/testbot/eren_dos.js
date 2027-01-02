// Le dos du Titan Charrette, en mode test, avec deux bots de la meme equipe : node eren_dos.js
// Invite grimpe sur le Titan d'Eren d'un clic droit ; sans le Charrette il ne peut pas ; le Titan mort, il redescend.
const mineflayer = require('mineflayer');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const log = (...a) => console.log(((Date.now() - t0) / 1000).toFixed(2) + 's', ...a);
const nu = x => String(x).normalize('NFD').replace(/[\u0300-\u036f]/g, '');
const flat = c => { if (c == null) return ''; if (typeof c === 'string') return c; if (c.type) return flat(c.value); if (Array.isArray(c)) return c.map(flat).join(''); return flat(c.text ?? '') + flat(c[''] ?? '') + flat(c.extra ?? ''); };
function mk(name) {
  const b = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '1.21.10' });
  b.msgs = []; b.on('messagestr', m => b.msgs.push(nu(m))); b.bars = []; b._client.on('action_bar', p => b.bars.push(nu(flat(p.text ?? p))));
  b.on('kicked', r => log('KICK', name, JSON.stringify(r).slice(0, 200))); b.on('error', e => log('ERR', name, e.message));
  b.monte = false; b.on('mount', () => { b.monte = true; }); b.on('dismount', () => { b.monte = false; });
  return new Promise(res => b.once('spawn', () => res(b)));
}
const fs = require('fs'); const con = c => fs.writeFileSync('/home/user/testserver/console.in', c + '\n');
// Qui est sur le dos du Titan, demande a la console du serveur (le bot ne recoit pas toujours la descente a travers ViaBackwards).
const passagers = async () => { const avant = fs.readFileSync('/home/user/testserver/server.out', 'utf8').length; con('execute as Invite on vehicle run data get entity @s Health'); await sleep(500); return /Tester has the following/.test(fs.readFileSync('/home/user/testserver/server.out', 'utf8').slice(avant)) ? 'Invite' : 'personne'; };
const lastBar = (b, re) => { const x = b.bars.filter(y => re.test(y)).pop(); return x ? x.slice(0, 160) : '-'; };
(async () => {
  const T = await mk('Tester'); await sleep(500); const I = await mk('Invite'); await sleep(1500);
  T.chat('/cf test'); await sleep(2500); T.chat('/cf change eren'); await sleep(2500);
  I.chat('/cf test'); await sleep(2500); I.chat('/cf change armin'); await sleep(2500);
  I.chat('/cf ally Tester'); await sleep(800); I.chat('/tp Invite Tester'); await sleep(1200);
  log('Invite :', I.msgs.slice(-2).join(' // ').slice(0, 200));
  const clic = async () => { const t = I.nearestEntity(e => e.username === 'Tester'); if (!t) { log('   Tester invisible pour Invite'); return; } await I.lookAt(t.position.offset(0, 1.5, 0), true);
    // (a travers ViaBackwards vers un serveur 26.x, seul le premier des deux paquets du clic arrive : on envoie les deux)
    I._client.write('use_entity', { target: t.id, mouse: 2, sneaking: false, hand: 0, x: 0, y: 1.4, z: 0 }); I._client.write('use_entity', { target: t.id, mouse: 0, sneaking: false, hand: 0 }); await sleep(1200); };
  const ult = async () => { const s = T.inventory.slots.slice(36, 45).findIndex(i => i && i.name === 'rotten_flesh'); T.setQuickBarSlot(s); await sleep(200); T.activateItem(); await sleep(6500); };
  await clic(); log('clic droit sur Eren humain : monte', I.monte);
  await ult(); await clic(); log('clic droit sur le Titan sans le Charrette : monte', I.monte);
  T.chat('/cf titan charrette'); await sleep(800);
  await clic(); log('clic droit sur le Titan avec le Charrette : monte', I.monte, '|', lastBar(I, /grimpes/), '| Eren :', lastBar(T, /grimpe/));
  log('   sur le dos du Titan, d apres le serveur :', await passagers());
  I.setControlState('sneak', true); await sleep(800); I.setControlState('sneak', false); await sleep(600); log('Invite s accroupit : sur le dos,', await passagers());
  await clic(); log('il remonte : sur le dos,', await passagers());
  con('kill Tester'); await sleep(2500); log('le Titan meurt : sur le dos,', await passagers(), '|', T.msgs.filter(m => /aucune vie/.test(m)).pop() || '-');
  T.chat('/cf test'); I.chat('/cf test'); await sleep(800); T.quit(); I.quit(); setTimeout(() => process.exit(0), 500);
})();
setTimeout(() => { log('TIMEOUT'); process.exit(1); }, 110000);
