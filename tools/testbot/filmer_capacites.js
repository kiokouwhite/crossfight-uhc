// Filme chaque capacite d'un personnage dans le vrai client (un temoin en spectateur sur l'ecran virtuel :99), devant un
// mannequin d'entrainement : un clip MP4 par capacite. Le serveur de test et le client (pseudo Temoin) doivent tourner.
// Usage : node filmer_capacites.js <dossier de sortie> <perso> [<perso>...]
const { sleep, log, con, mk } = require('./partie_lib');
const { spawn } = require('child_process');
const fs = require('fs');
const [sortie, ...persos] = process.argv.slice(2);
const idDe = it => { const m = it && JSON.stringify(it.components || [], (k, v) => typeof v === 'bigint' ? String(v) : v).match(/"crossfight:ability":\{"type":"string","value":"([a-z0-9_]+)"/); return m ? m[1] : null; };
const filmer = (fichier, secondes) => new Promise(fin => {
  const f = spawn('ffmpeg', ['-loglevel', 'error', '-y', '-f', 'x11grab', '-video_size', '1920x1080', '-framerate', '15', '-t', String(secondes), '-i', ':99',
    '-vf', 'scale=640:360', '-c:v', 'libx264', '-preset', 'veryfast', '-crf', '27', '-pix_fmt', 'yuv420p', fichier], { env: { ...process.env, DISPLAY: ':99' } });
  f.on('exit', fin);
});
(async () => {
  const a = await mk('Acteur'); await sleep(3000); con('op Acteur'); con('op Temoin'); await sleep(500);
  con('cf stop'); await sleep(1500);
  a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400);
  if (a.entity.position.y > 200) { a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400); }   // il en sortait : on y rentre
  const h = a.entity.position, chezSoi = `${h.x.toFixed(2)} ${h.y.toFixed(2)} ${h.z.toFixed(2)}`;
  con('gamemode spectator Temoin'); con('time set noon'); con('weather clear'); await sleep(300);
  for (const perso of persos) {
    fs.mkdirSync(`${sortie}/${perso}`, { recursive: true });
    const preparer = async () => {
      a.chat('/cf mannequin clear'); await sleep(300);
      a.chat('/cf change ' + perso); await sleep(2200); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(300);
      con(`execute as Acteur at @s run tp @s ${chezSoi} 0 0`);          // « at @s » : on reste dans le monde de test await sleep(500); a.chat('/cf heal'); a.chat('/cf ult 100'); await sleep(300);
      a.chat('/cf mannequin 1'); await sleep(900);
      con('execute at Acteur run tp Temoin ^2.9 ^1.7 ^-3.3 facing ^ ^1.0 ^1.8'); await sleep(700);
    };
    await preparer();
    const cases = []; for (let i = 0; i < 9; i++) { const id = idDe(a.inventory.slots[36 + i]); if (id) cases.push([i, id]); }
    log(perso, ':', cases.map(c => c[1]).join(', ') || 'aucune capacite');
    for (const [i, id] of cases) {
      if (fs.existsSync(`${sortie}/${perso}/${id}.mp4`)) continue;
      await preparer();
      const k = [...Array(9).keys()].find(j => idDe(a.inventory.slots[36 + j]) === id); if (k === undefined) { log('  absent', id); continue; }
      a.setQuickBarSlot(k); await sleep(400);
      const duree = /_ult/.test(id) ? 8 : 5.5;
      const fini = filmer(`${sortie}/${perso}/${id}.mp4`, duree);
      await sleep(900); a.activateItem(); await sleep(120); a.deactivateItem();
      await fini; log('  filme', id);
      await sleep(600);
    }
  }
  a.chat('/cf mannequin clear'); await sleep(500); process.exit(0);
})();
