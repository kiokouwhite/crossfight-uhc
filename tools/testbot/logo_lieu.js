// Le logo anime d'un lieu, vu par un bot : combien d'images le plugin envoie (un titre par tick, dans la police du
// logo), en combien de temps, et quels sons a quelle image. Le bot ne voit pas l'image : c'est le deroule qu'on verifie
// (le calendrier de logos.txt et l'ordre des sons du style), pas le dessin.
// Il faut le lieu installe sur le serveur de test (/cf structure liste), le pack complet declare (resource-pack.sha1
// different du pack public) et le serveur lance avec -Dcrossfight.pack=true (le pack est tenu pour charge).
// Usage : node logo_lieu.js <lieu>
const { sleep, log, con, mk } = require('./partie_lib');
const mcData = require('minecraft-data')('1.21.10');
const fs = require('fs');
const lieu = process.argv[2] || 'shiganshina';
const prevu = (fs.readFileSync(__dirname + '/../../src/main/resources/logos.txt', 'utf8').split('\n').find(l => l.startsWith(lieu + ' ')) || '').split(' ');

(async () => {
  const T = await mk('Tester'); await sleep(1500); con('op Tester'); await sleep(1000);
  T.on('windowOpen', w => setTimeout(() => { try { T.closeWindow(w); } catch (e) {} }, 150));
  // Un son d'une image part juste avant son titre : son image est le nombre de titres deja recus.
  const images = [], sons = []; let t0 = 0, ecoute = false;
  T._client.on('set_title_text', d => { if (!JSON.stringify(d).includes('logo_' + lieu)) return; if (!t0) t0 = Date.now(); images.push(Date.now() - t0); });
  T._client.on('packet', (d, m) => {
    if (!/sound_effect/.test(m.name) || !ecoute) return;
    const s = d.sound || d; const id = s.soundId !== undefined ? s.soundId : d.soundId;
    const nom = (mcData.sounds[id + 1] || {}).name || JSON.stringify(s).slice(0, 80);      // minecraft-data compte a partir de 1
    sons.push({ image: images.length, nom, hauteur: Math.round(d.pitch * 100) / 100, volume: Math.round(d.volume * 100) / 100 });
  });
  ecoute = true;
  T.chat('/cf test ' + lieu);
  for (let i = 0; i < 120 && !t0; i++) await sleep(500);
  if (!t0) { log('!! aucun logo en 60 s :', T.msgs.slice(-4).join(' | ')); T.chat('/cf test'); await sleep(1500); T.quit(); process.exit(1); }
  await sleep(7000);
  log('style prevu :', prevu[1], '| images prevues', prevu[4], '| sons prevus aux images', prevu.slice(7).join(' '));
  log('images recues :', images.length, 'en', images[images.length - 1], 'ms');
  const pendant = sons.filter(s => t0 && s.image < images.length);      // ceux d'apres la derniere image ne sont pas du logo
  for (const s of pendant) log('   image', String(s.image).padStart(2), s.nom, '| hauteur', s.hauteur, '| volume', s.volume);
  // Le monde d'essai a ses propres bruits : on verifie que chaque image prevue a son son, et on nomme les autres.
  const aux = new Set(pendant.map(s => s.image)), attendues = prevu.slice(7).map(Number);
  const manque = attendues.filter(i => !aux.has(i)), enPlus = [...aux].filter(i => !attendues.includes(i));
  log('sons :', pendant.length, '|', manque.length ? 'IMAGES SANS SON : ' + manque.join(' ') : 'chaque image prevue a son son',
    '| ailleurs :', enPlus.length ? enPlus.map(i => i + ' (' + pendant.filter(s => s.image === i).map(s => s.nom).join(', ') + ')').join(' ') : 'rien');
  T.chat('/cf test'); await sleep(1500); T.quit(); await sleep(500); log('FIN'); process.exit(0);
})();
