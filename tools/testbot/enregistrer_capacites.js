// Enregistre ce que le serveur envoie pendant chaque capacite d'un personnage (entites, affichages, particules), pour
// que l'atelier des animations le rejoue en 3D (tools/atelier_animations.py --scenes). Un robot lance la capacite devant
// un mannequin, un second (« Camera », en spectateur) ecoute les paquets. Le serveur de test doit tourner.
// Avec PACK_CHARGE=1, l'acteur dit avoir charge le pack et recoit les ecrans plein cadre (voiles, cartes) : ils sont
// notes aussi, case par case (['o', t, case, image]).
// Usage : node enregistrer_capacites.js <dossier de sortie> <perso> [<perso>...]   -> <dossier>/<perso>/<capacite>.json
const { sleep, log, con, mk } = require('./partie_lib');
const fs = require('fs');
const [sortie, ...persos] = process.argv.slice(2);
const S = o => JSON.stringify(o, (k, v) => typeof v === 'bigint' ? String(v) : v);
const idDe = it => { const m = it && S(it.components || []).match(/"crossfight:ability":\{"type":"string","value":"([a-z0-9_]+)"/); return m ? m[1] : null; };
// Le deroule d'une capacite : ses moments ([ms depuis le debut, nom, geste]), la duree de la prise, et s'il faut une cible.
// Gestes : 'clic' (clic droit), 'degats N' (N points de degats sur l'acteur), 'frappe N' (N points de degats portes par
// le mannequin : un coup recu d'un adversaire), 'rien'. Sans entree ici : un seul clic droit
// devant un mannequin. Chaque moment est note dans la scene (['c', t, nom]) : la page en fait des boutons.
const DEROULES = {
  netsu_papillons: { pas: [[0, 'Le clone', 'clic'], [4000, 'La mort du clone', 'degats 12'], [8000, 'La réapparition', 'clic']], fin: 13000 },
  netsu_ailes: { pas: [[0, 'Premier dash', 'clic'], [2000, 'Deuxième dash', 'clic'], [4000, 'Troisième dash', 'clic']], fin: 6500 },
  netsu_crawnatus: { pas: [[0, 'Premier changement de mode', 'clic'], [2500, 'Second changement de mode', 'clic']], fin: 5000 },
  netsu_jetee: { cible: true, pas: [[0, 'Le lancer', 'clic']], fin: 5500 },
  yuki_snow: { cible: true, pas: [[0, 'Bleeding Snow', 'clic']], fin: 7800 },
  yuki_insaisissable: { cible: true, pas: [[0, 'Premier dash', 'clic'], [3800, 'Deuxième dash', 'clic'], [4600, 'Troisième dash et réapparition', 'clic']], fin: 8500, disparait: [0, 4600, 'crossfight:yuki_aile', 'crossfight:pose/yuki_', 'crossfight:yuki_flocon', 450] },
  yuki_desesperee: { cible: true, pas: [[0, 'Yuki blessée', 'degats 16'], [1500, 'Le lancement', 'clic']], fin: 7000 },
  yuki_ult: { cible: true, pas: [[0, "Le lancement de l'ultime", 'clic'], [19500, "La fin de l'ultime", 'rien']], fin: 23500 },
  netsu_ult: { cible: true, pas: [[0, "L'ouverture de la Vision", 'clic'], [9000, 'La téléportation sur la cible', 'clic'], [29500, 'La fin de la Vision', 'rien']], fin: 34000 },
  marth_contre: { cible: true, pas: [[0, 'La pose', 'clic'], [1100, 'Le coup reçu et la riposte', 'frappe 4']], fin: 5500 },
  duo_synergie: { pas: [[0, 'Lancement', 'clic']], fin: 5500 },
};
const r3 = v => Math.round(v * 1000) / 1000;
// Le texte d'un composant (NBT) : ses morceaux mis bout a bout.
const texte = n => { if (n == null) return ''; if (typeof n === 'string') return n; if (Array.isArray(n)) return n.map(texte).join('');
  if (typeof n !== 'object') return ''; if ('type' in n && 'value' in n) return texte(n.value);
  return texte(n.text) + texte(n['']) + texte(n.extra); };
const couleur = n => { const m = S(n).match(/"color":\{"type":"string","value":"([#a-z_0-9A-F]+)"/); return m ? m[1] : null; };

(async () => {
  const a = await mk('Acteur'), c = await mk('Camera'); await sleep(3000); con('op Acteur'); con('op Camera'); await sleep(500);
  con('cf stop'); await sleep(1500);
  const entrer = async () => { a.chat('/cf test'); await sleep(3500); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(400); };
  await entrer(); if (a.entity.position.y > 200) await entrer();
  // Une copie : la position du robot change quand le serveur le deplace, et l'origine de la scene ne doit pas suivre.
  const h = a.entity.position.clone(), chezSoi = `${h.x.toFixed(2)} ${h.y.toFixed(2)} ${h.z.toFixed(2)}`;
  con('gamemode spectator Camera'); await sleep(300);
  const reg = c.registry;
  let ev = null, t0 = 0, pos = {}, evA = null, posA = {};      // evA : ce que l'acteur recoit, pour ce que lui seul voit
  const T = () => Math.max(0, Date.now() - t0);
  const rel = (x, y, z) => [r3(x - h.x), r3(y - h.y), r3(z - h.z)];
  const meta = list => { const o = {};
    for (const { key, type, value } of list) {
      if (key === 0 && type === 'byte') o.f = value;                                   // drapeaux : 0x20 invisible, 0x40 lueur
      else if (key === 8 && type === 'int') o.dl = value; else if (key === 9 && type === 'int') o.d = value; else if (key === 10 && type === 'int') o.td = value;
      else if (key === 11 && type === 'vector3') o.tr = [r3(value.x), r3(value.y), r3(value.z)];
      else if (key === 12 && type === 'vector3') o.sc = [r3(value.x), r3(value.y), r3(value.z)];
      else if (key === 13 && type === 'quaternion') o.l = [r3(value.x), r3(value.y), r3(value.z), r3(value.w)];
      else if (key === 14 && type === 'quaternion') o.r = [r3(value.x), r3(value.y), r3(value.z), r3(value.w)];
      else if (key === 15 && type === 'byte') o.bb = value;
      else if (key === 22 && type === 'int') o.gl = value;
      else if (type === 'item_stack' && value) { const m = (value.components || []).find(x => x.type === 'item_model'); const it = reg.items[value.itemId];
        // La teinte du modele (custom_model_data, premiere couleur) : un pantin qui change de couleur.
        const c = (value.components || []).find(x => x.type === 'custom_model_data'), cols = c && c.data && c.data.colors;
        // Un objet de Minecraft marque (custom_model_data, premier texte : la Falchion sur l'epee en fer) : « objet#marque ».
        const marque = !m && c && c.data && c.data.strings && c.data.strings[0];
        o.it = value.itemCount ? (m ? m.data : 'minecraft:' + (it ? it.name : 'air') + (marque ? '#' + marque : '')) : '';
        o.ti = cols && cols.length ? (cols[0] & 0xffffff) : 0xffffff; }
      else if (type === 'block_state') { const b = reg.blocksByStateId[value]; o.bl = b ? b.name : 'stone'; }
      else if (key === 24 && type === 'byte') o.dt = value;                             // objet : le contexte d'affichage
      else if (key === 23 && (type === 'component' || type === 'chat')) { o.tx = texte(value).slice(0, 200); const col = couleur(value); if (col) o.tc = col; }
      else if (key === 25 && type === 'int') o.bg = value; else if (key === 26 && type === 'byte') o.op = value; else if (key === 27 && type === 'byte') o.tf = value;
    }
    return o; };
  const ecoute = (ev, pos) => (d, m) => { if (!ev()) return; { const liste = ev(); ecouter(d, m, liste, pos()); } };
  const ecouter = (d, m, ev, pos) => { try {
  const bouge = (id, p) => { pos[id] = p; ev.push(['p', T(), id, ...rel(p.x, p.y, p.z), r3(p.yaw || 0), r3(p.pitch || 0)]); };
    const n = m.name;
    if (n === 'spawn_entity' || n === 'named_entity_spawn') { const e = reg.entities[d.type]; const p = { x: d.x, y: d.y, z: d.z, yaw: (d.yaw || 0) * 360 / 256, pitch: (d.pitch || 0) * 360 / 256 }; pos[d.entityId] = p;
      ev.push(['s', T(), d.entityId, e ? e.name : 'inconnu', ...rel(p.x, p.y, p.z), r3(p.yaw), r3(p.pitch)]); }
    else if (n === 'entity_metadata') { const o = meta(d.metadata); if (Object.keys(o).length) ev.push(['m', T(), d.entityId, o]); }
    else if (n === 'rel_entity_move' || n === 'entity_move_look') { const p = pos[d.entityId]; if (!p) return; p.x += d.dX / 4096; p.y += d.dY / 4096; p.z += d.dZ / 4096;
      if (n === 'entity_move_look') { p.yaw = d.yaw * 360 / 256; p.pitch = d.pitch * 360 / 256; } bouge(d.entityId, p); }
    else if (n === 'entity_look') { const p = pos[d.entityId]; if (!p) return; p.yaw = d.yaw * 360 / 256; p.pitch = d.pitch * 360 / 256; bouge(d.entityId, p); }
    else if (n === 'sync_entity_position' || n === 'entity_teleport') bouge(d.entityId, { x: d.x, y: d.y, z: d.z, yaw: d.yaw, pitch: d.pitch });
    else if (n === 'entity_destroy') { ev.push(['d', T(), d.entityIds]); for (const i of d.entityIds) delete pos[i]; }
    else if (n === 'world_particles') { const p = d.particle || {}, q = p.data || {};
      const col = q.red != null ? [r3(q.red), r3(q.green), r3(q.blue)] : (q.color != null ? q.color : undefined);
      ev.push(['f', T(), p.type || String(d.particleId), ...rel(d.x, d.y, d.z), r3(d.offsetX), r3(d.offsetY), r3(d.offsetZ), r3(d.velocityOffset), d.amount, col, q.scale != null ? r3(q.scale) : undefined]); }
  } catch (e) { log('!! paquet', m.name, String(e).slice(0, 120)); } };
  c._client.on('packet', ecoute(() => ev, () => pos));
  a._client.on('packet', ecoute(() => evA, () => posA));

  // Les ecrans de l'acteur : l'image portee par chaque case d'armure et la main gauche (composant equippable.cameraOverlay).
  const ecr = {};
  const ecran = (slot, item) => { const m = S(item || {}).match(/"cameraOverlay":"([^"]+)"/), v = m ? m[1] : ''; if ((ecr[slot] || '') !== v) { ecr[slot] = v; if (ev) ev.push(['o', T(), slot, v]); } };
  a._client.on('set_slot', d => { if (d.windowId === 0) ecran(d.slot, d.item); });
  a._client.on('window_items', d => { if (d.windowId === 0) (d.items || []).forEach((it, i) => ecran(i, it)); });

  for (const perso of persos) {
    fs.mkdirSync(`${sortie}/${perso}`, { recursive: true });
    const preparer = async (cible = true) => {
      ev = null; evA = null; con('tp Camera 0 300 0'); a.chat('/cf mannequin clear'); await sleep(300);
      a.chat('/cf change ' + perso); await sleep(2200); if (a.currentWindow) a.closeWindow(a.currentWindow); await sleep(300);
      con(`execute as Acteur at @s run tp @s ${chezSoi} 0 0`); await sleep(500); a.chat('/cf heal'); a.chat('/cf ult 100'); await sleep(300);
      if (cible) { a.chat('/cf mannequin 1'); await sleep(900); }
    };
    await preparer();
    const cases = []; for (let i = 0; i < 9; i++) { const id = idDe(a.inventory.slots[36 + i]); if (id) cases.push(id); }
    log(perso, ':', cases.join(', ') || 'aucune capacite');
    for (const id of cases) {
      if (fs.existsSync(`${sortie}/${perso}/${id}.json`)) continue;
      const der = DEROULES[id] || { cible: true, pas: [[0, 'Lancement', 'clic']], fin: /_ult/.test(id) ? 8000 : 5500 };
      await preparer(!!der.cible);
      const k = [...Array(9).keys()].find(j => idDe(a.inventory.slots[36 + j]) === id); if (k === undefined) { log('  absent', id); continue; }
      a.setQuickBarSlot(k); await sleep(400);
      // La camera arrive : le serveur lui envoie alors tout ce qui est deja la (l'acteur, le mannequin).
      ev = []; pos = {}; evA = []; posA = {}; t0 = Date.now() + 1e9; for (const k in ecr) if (ecr[k]) ev.push(['o', 0, +k, ecr[k]]); con('execute at Acteur run tp Camera ^ ^8 ^-1'); await sleep(1500);
      t0 = Date.now() - 500; await sleep(500);
      for (const [quand, nom, geste] of der.pas) {
        await sleep(Math.max(0, t0 + 500 + quand - Date.now())); ev.push(['c', T(), nom]);
        if (geste === 'clic') { a.activateItem(); await sleep(120); a.deactivateItem(); }
        else if (geste.startsWith('frappe ')) con('execute at Acteur run damage Acteur ' + geste.slice(7) + ' minecraft:mob_attack by @e[type=minecraft:mannequin,limit=1,sort=nearest]');
        else if (geste.startsWith('degats ')) con('damage Acteur ' + geste.slice(7) + ' minecraft:out_of_world');      // ce type passe l'invulnerabilite du mode test
      }
      const duree = der.fin; await sleep(Math.max(0, t0 + 500 + duree - Date.now()));
      const pl = c.players['Acteur'], acteur = pl && pl.entity ? pl.entity.id : null, fini = ev, seul = evA; ev = null; evA = null;
      // Ce que l'acteur est seul a voir (entites que la camera n'a jamais recues) rejoint la scene, a sa place dans le temps.
      // Une entite cachee aux autres apres coup est d'abord envoyee a la camera puis retiree aussitot : elle compte comme privee.
      const ne = {}, ote = {}; for (const e of fini) { if (e[0] === 's') ne[e[2]] = e[1]; else if (e[0] === 'd') for (const i of e[2]) if (ote[i] == null) ote[i] = e[1]; }
      const ephemere = i => ote[i] != null && ote[i] - ne[i] <= 150;
      const prives = new Set(seul.filter(e => e[0] === 's' && (ne[e[2]] == null || ephemere(e[2]))).map(e => e[2]));
      for (let k = fini.length - 1; k >= 0; k--) { const e = fini[k]; if ('smp'.includes(e[0]) && prives.has(e[2])) fini.splice(k, 1); else if (e[0] === 'd') { e[2] = e[2].filter(i => !prives.has(i)); if (!e[2].length) fini.splice(k, 1); } }
      for (const e of seul) { if (e[0] === 'd') { const ids = e[2].filter(i => prives.has(i)); if (ids.length) fini.push(['d', e[1], ids]); } else if ('smp'.includes(e[0]) && prives.has(e[2])) fini.push(e); }
      // Ce que la camera voit mais que l'acteur ne recoit pas (ou qu'on lui retire aussitot) : cache a la premiere personne.
      const neA = {}, oteA = {}; for (const e of seul) { if (e[0] === 's') neA[e[2]] = e[1]; else if (e[0] === 'd') for (const i of e[2]) if (oteA[i] == null) oteA[i] = e[1]; }
      const caches = Object.keys(ne).map(Number).filter(i => !prives.has(i) && i !== acteur && (neA[i] == null || (oteA[i] != null && oteA[i] - neA[i] <= 150 && !ephemere(i))));
      if (caches.length) fini.push(['x', 0, caches]);
      // Une disparition : la camera (spectatrice) n'est l'ennemie de personne et voit toujours l'acteur. La scene montre
      // ce que voient ses ennemis : lui et ce qu'il porte (objets dont le modele commence par le nom donne) sont caches.
      if (der.disparait) { const [de, a2, porte, marque, marquePorte, apres = 0] = der.disparait, ids = new Set([acteur]);
        for (const e of fini) if (e[0] === 'm' && porte && e[3] && typeof e[3].it === 'string' && e[3].it.startsWith(porte)) ids.add(e[2]);
        // Le geste arrive au serveur avec un retard : on le lit sur le premier objet dont le modele porte la marque donnee.
        const vu = fini.find(e => e[0] === 'm' && marque && e[3] && typeof e[3].it === 'string' && e[3].it.startsWith(marque)), retard = vu ? Math.max(0, vu[1] - 500 - de) : 60;
        // Ce qu'il porte peut ne disparaitre qu'un peu apres lui (des ailes gardees le temps d'un elan) : a la seconde marque.
        const vuP = marquePorte && fini.find(e => e[0] === 'm' && e[3] && typeof e[3].it === 'string' && e[3].it.startsWith(marquePorte));
        if (vuP && vuP[1] + apres > 500 + de + retard) fini.push(['h', 500 + de + retard, [acteur]], ['h', vuP[1] + apres, [...ids]]); else fini.push(['h', 500 + de + retard, [...ids]]);
        fini.push(['h', 500 + a2 + retard, []]); }
      fini.sort((x, y) => x[1] - y[1]);
      fs.writeFileSync(`${sortie}/${perso}/${id}.json`, JSON.stringify({ perso, id, acteur, clic: 500, duree: duree + 500, ev: fini }));
      log('  enregistre', id, fini.length, 'evenements');
      await sleep(400);
    }
  }
  a.chat('/cf mannequin clear'); await sleep(500); process.exit(0);
})();
