const mineflayer = require('mineflayer'); const fs = require('fs');
const sleep = ms => new Promise(r => setTimeout(r, ms));
const t0 = Date.now(); const ts = () => ((Date.now() - t0) / 1000).toFixed(1).padStart(6) + 's';
const out = fs.createWriteStream(process.env.SIMLOG || 'sim.log');
const log = (...a) => { const l = ts() + ' ' + a.join(' '); console.log(l); out.write(l + '\n'); };
const con = c => fs.writeFileSync('/home/user/testserver/console.in', c + '\n');
function mk(name, quiet) {
  const b = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '1.21.10', physicsEnabled: false });
  // PACK_CHARGE=1 : le bot dit avoir charge les packs (accepte, puis charge), pour recevoir ce qui en depend (les ecrans).
  b._client.on('add_resource_pack', d => { if (process.env.PACK_CHARGE) { b._client.write('resource_pack_receive', { uuid: d.uuid, result: 3 }); b._client.write('resource_pack_receive', { uuid: d.uuid, result: 0 }); } else b._client.write('resource_pack_receive', { uuid: d.uuid, result: 1 }); });
  // Le paquet « position » seul est refuse par le serveur a travers ViaBackwards : on envoie toujours position + regard.
  const w = b._client.write.bind(b._client);
  const F = { position: ['x', 'y', 'z'], position_look: ['x', 'y', 'z', 'yaw', 'pitch'], look: ['yaw', 'pitch'], flying: [] };
  let lastPos = '';
  b._client.write = (n, p) => {
    if (!F[n]) return w(n, p);
    const q = { flags: { onGround: !!(p.flags && p.flags.onGround) } }; for (const k of F[n]) q[k] = p[k];
    // Un bot immobile : pas deux fois la meme position seule (le serveur la refuse a travers ViaBackwards).
    if (n === 'position') { const key = q.x + ',' + q.y + ',' + q.z; if (key === lastPos) return w('flying', { flags: q.flags }); lastPos = key; }
    else if (n === 'position_look') lastPos = q.x + ',' + q.y + ',' + q.z;
    return w(n, q);
  };
  b.msgs = []; b.titles = [];
  b.on('messagestr', (m, pos) => { if (pos === 'game_info') return; b.msgs.push(m); out.write(ts() + ' [' + name + '] ' + m + '\n'); });
  b._client.on('set_title_text', d => { try { b.titles.push(JSON.stringify(d).slice(0, 200)); } catch (e) {} });
  b.on('kicked', r => log('!! KICK', name, JSON.stringify(r).slice(0, 300)));
  b.on('error', e => log('!! ERR', name, String(e.message).slice(0, 200)));
  b.on('end', r => log('!! END', name, r));
  b.on('death', () => log('   mort de', name));
  b.has = re => b.msgs.some(m => re.test(m));
  b.inv = () => b.inventory.items().map(i => i.name + (i.count > 1 ? 'x' + i.count : '')).join(' ');
  b.armor = () => [5, 6, 7, 8].map(s => b.inventory.slots[s] ? b.inventory.slots[s].name : '-').join(' ');
  return new Promise(res => b.once('spawn', () => res(b)));
}
module.exports = { sleep, log, con, mk, ts };
