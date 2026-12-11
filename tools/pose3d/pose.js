// Pose et rendu d'un modele 3D (glTF, GLB, FBX, OBJ) dans Chromium, sans Blender.
//
//   node pose.js <modele> <sortie.png> [cle=valeur ...]
//
//   pose=<fichier.json>   rotations par noeud, en degres, dans les axes de la VUE :
//                         { "NomDuNoeud": { "z": 60, "x": 0, "y": 0 } }
//                         z = tourne dans le plan de l'image (sens inverse des aiguilles),
//                         x = bascule vers l'avant ou l'arriere, y = pivote sur l'axe vertical
//   clip=<nom|numero> t=<secondes>   part d'une image d'une animation du modele
//   lacet=<deg> tangage=<deg>        d'ou la camera regarde (0, 0 = de face)
//   lacet_pose=<deg>                 la vue pour laquelle la pose est ecrite (par defaut : lacet)
//   largeur=<px> marge=<0..1>        taille de l'image, marge autour du modele
//   rx=<deg> ry=<deg> rz=<deg>       redresse le modele avant tout (rx=90 pour un modele dont le haut est -Z)
//   couleur=<couleur>                teinte unie eclairee, pour un modele sans texture ;
//   couleur2= axe2=x|y|z signe2=- seuil2=<valeur>   seconde teinte au-dela d'une coordonnee du modele au repos
//   silhouette=<couleur>             aplat d'une seule couleur
//   plat=1                           textures sans eclairage
//   mat=1 opaque=1                   matieres mates (sans brillance ni emission) ; opaque=1 ignore la carte de transparence
//   os=1                             dessine le squelette et le numero de chaque os
//   couleur3= iles3=<n,n>            troisieme teinte pour des iles du maillage (numeros donnes par infos=)
//   infos=<fichier.json>             ecrit la liste des noeuds, maillages et animations
//
// Le modele n'est que lu : il est servi a la page depuis son dossier, et la page n'a
// acces a rien d'autre (toute autre requete est refusee).
const fs = require('fs');
const path = require('path');
const { chromium } = require('playwright');

const [modele, sortie, ...reste] = process.argv.slice(2);
if (!modele || !sortie) {
  console.error('usage : node pose.js <modele> <sortie.png> [cle=valeur ...]');
  process.exit(2);
}
const opt = {};
for (const r of reste) {
  const i = r.indexOf('=');
  if (i < 0) { console.error('option illisible : ' + r); process.exit(2); }
  opt[r.slice(0, i)] = r.slice(i + 1);
}
const THREE_DIR = path.join(__dirname, 'node_modules', 'three');
const MODELE = path.resolve(modele);
const MODELE_DIR = path.dirname(MODELE);
const TYPES = {
  '.js': 'text/javascript', '.json': 'application/json', '.wasm': 'application/wasm',
  '.gltf': 'model/gltf+json', '.glb': 'model/gltf-binary', '.bin': 'application/octet-stream',
  '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg', '.webp': 'image/webp',
  '.fbx': 'application/octet-stream', '.obj': 'text/plain', '.mtl': 'text/plain',
};

const PAGE = `<!doctype html><meta charset="utf-8">
<script type="importmap">{"imports":{"three":"/three/build/three.module.js","three/addons/":"/three/examples/jsm/"}}</script>
<body style="margin:0;background:transparent">
<script type="module">
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { DRACOLoader } from 'three/addons/loaders/DRACOLoader.js';
import { MeshoptDecoder } from 'three/addons/libs/meshopt_decoder.module.js';
import { FBXLoader } from 'three/addons/loaders/FBXLoader.js';
import { OBJLoader } from 'three/addons/loaders/OBJLoader.js';

const rad = d => d * Math.PI / 180;
const arr = (v, n = 4) => +v.toFixed(n);

async function charger(url) {
  const ext = url.split('.').pop().toLowerCase();
  if (ext === 'gltf' || ext === 'glb') {
    const l = new GLTFLoader();
    l.setDRACOLoader(new DRACOLoader().setDecoderPath('/three/examples/jsm/libs/draco/gltf/'));
    l.setMeshoptDecoder(MeshoptDecoder);
    const g = await l.loadAsync(url);
    return { racine: g.scene, animations: g.animations || [] };
  }
  if (ext === 'fbx') {
    // FBXLoader rend la main avant que ses textures soient chargees : on attend le gestionnaire de chargement.
    const gestion = new THREE.LoadingManager();
    const fini = new Promise(ok => { gestion.onLoad = ok; setTimeout(ok, 15000); });
    const o = await new FBXLoader(gestion).loadAsync(url);
    await fini;
    return { racine: o, animations: o.animations || [] };
  }
  if (ext === 'obj') { const o = await new OBJLoader().loadAsync(url); return { racine: o, animations: [] }; }
  throw new Error('format non pris en charge : ' + ext);
}

// Tous les sommets du modele, dans le repere du monde, peau et morphes appliques.
function sommets(racine, chaque) {
  const v = new THREE.Vector3();
  racine.traverse(o => {
    if (!o.isMesh || !o.visible) return;
    const pos = o.geometry.attributes.position;
    for (let i = 0; i < pos.count; i++) {
      o.getVertexPosition(i, v);
      v.applyMatrix4(o.matrixWorld);
      chaque(v, o, i);
    }
  });
}

// Rotations donnees dans les axes de la vue, appliquees des parents vers les enfants.
function poser(racine, pose, qVue) {
  racine.updateMatrixWorld(true);
  const restants = new Set(Object.keys(pose));
  const qParent = new THREE.Quaternion(), qMonde = new THREE.Quaternion();
  const r = new THREE.Quaternion(), e = new THREE.Euler(), qInv = qVue.clone().invert();
  racine.traverse(n => {
    const p = pose[n.name];
    if (!p) return;
    if (n.parent && n.parent.name === n.name) return;   // os dedouble a l'export : seul le parent tourne
    restants.delete(n.name);
    n.parent.getWorldQuaternion(qParent);
    n.getWorldQuaternion(qMonde);
    e.set(rad(p.x || 0), rad(p.y || 0), rad(p.z || 0), p.ordre || 'ZYX');
    r.setFromEuler(e);
    r.premultiply(qVue).multiply(qInv);            // de la vue vers le monde
    qMonde.premultiply(r);
    n.quaternion.copy(qParent.invert().multiply(qMonde));
    n.updateMatrixWorld(true);
  });
  return [...restants];
}

window.rendre = async cfg => {
  const { racine, animations } = await charger(cfg.url);
  const scene = new THREE.Scene();
  const socle = new THREE.Group();            // redresse un modele dont le haut n'est pas +Y
  socle.rotation.set(rad(cfg.rx || 0), rad(cfg.ry || 0), rad(cfg.rz || 0));
  socle.add(racine);
  scene.add(socle);
  racine.traverse(o => { if (o.isMesh) o.frustumCulled = false; });

  if (cfg.clip !== undefined && animations.length) {
    const clip = animations.find(a => a.name === cfg.clip) || animations[+cfg.clip];
    if (!clip) throw new Error('animation introuvable : ' + cfg.clip);
    const mix = new THREE.AnimationMixer(racine);
    mix.clipAction(clip).play();
    mix.setTime(+cfg.t || 0);
  }
  scene.updateMatrixWorld(true);

  // La vue : lacet 0 et tangage 0 regardent le modele de face (son avant est +Z en glTF).
  const cam = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.01, 1000);
  const dir = new THREE.Vector3(0, 0, 1).applyEuler(new THREE.Euler(rad(-(cfg.tangage || 0)), rad(cfg.lacet || 0), 0, 'YXZ'));
  cam.position.copy(dir); cam.up.set(0, 1, 0); cam.lookAt(0, 0, 0); cam.updateMatrixWorld(true);
  const qVue = cam.quaternion.clone();

  // La pose est ecrite pour une vue : lacet_pose= la fige pour regarder ensuite la meme pose sous un autre angle.
  let qPose = qVue;
  if (cfg.lacet_pose !== undefined) {
    const d2 = new THREE.Vector3(0, 0, 1).applyEuler(new THREE.Euler(rad(-(cfg.tangage || 0)), rad(cfg.lacet_pose), 0, 'YXZ'));
    const c2 = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.01, 1000);
    c2.position.copy(d2); c2.up.set(0, 1, 0); c2.lookAt(0, 0, 0); c2.updateMatrixWorld(true);
    qPose = c2.quaternion.clone();
  }
  const manquants = cfg.pose ? poser(racine, cfg.pose, qPose) : [];
  racine.updateMatrixWorld(true);

  // Cadrage exact sur les sommets poses.
  const droite = new THREE.Vector3(1, 0, 0).applyQuaternion(qVue);
  const haut = new THREE.Vector3(0, 1, 0).applyQuaternion(qVue);
  let x0 = Infinity, x1 = -Infinity, y0 = Infinity, y1 = -Infinity, z0 = Infinity, z1 = -Infinity;
  const boite = new THREE.Box3();
  sommets(racine, v => {
    boite.expandByPoint(v);
    const x = v.dot(droite), y = v.dot(haut), z = v.dot(dir);
    if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; if (z < z0) z0 = z; if (z > z1) z1 = z;
  });
  if (!isFinite(x0)) throw new Error('aucun maillage dans le modele');
  const marge = cfg.marge === undefined ? 0.08 : +cfg.marge;
  const lx = (x1 - x0) * (1 + 2 * marge), ly = (y1 - y0) * (1 + 2 * marge);
  const cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, prof = (z1 - z0) + 1;
  const W = +cfg.largeur || 1024, H = Math.max(1, Math.round(W * ly / lx));
  cam.left = -lx / 2; cam.right = lx / 2; cam.top = ly / 2; cam.bottom = -ly / 2;
  cam.near = 0.01; cam.far = prof * 3 + 1;
  cam.position.copy(droite.clone().multiplyScalar(cx)).add(haut.clone().multiplyScalar(cy)).add(dir.clone().multiplyScalar(z1 + prof));
  cam.quaternion.copy(qVue); cam.updateProjectionMatrix(); cam.updateMatrixWorld(true);

  const iles = [];
  if (cfg.couleur) {
    // une seule teinte eclairee, et une seconde au-dessus d'une hauteur donnee du modele au repos (la feuille)
    racine.traverse(o => {
      if (!o.isMesh) return;
      const pos = o.geometry.attributes.position, c = new Float32Array(pos.count * 3);
      const bas = new THREE.Color(cfg.couleur), haut = new THREE.Color(cfg.couleur2 || cfg.couleur);
      const axe = cfg.axe2 || 'y', seuil = cfg.seuil2 === undefined ? Infinity : +cfg.seuil2, signe = cfg.signe2 === '-' ? -1 : 1;
      for (let i = 0; i < pos.count; i++) {
        const v = signe * pos['get' + axe.toUpperCase()](i);
        (v > seuil ? haut : bas).toArray(c, i * 3);
      }
      // les iles : morceaux du maillage qui ne se touchent pas (des yeux poses sur la tete, par exemple)
      const idx = o.geometry.index, nTri = (idx ? idx.count : pos.count) / 3;
      const cle = new Map(), soude = new Int32Array(pos.count), pere = [];
      for (let i = 0; i < pos.count; i++) {
        const k = [pos.getX(i), pos.getY(i), pos.getZ(i)].map(v => Math.round(v * 1e4)).join(',');
        if (!cle.has(k)) { cle.set(k, pere.length); pere.push(pere.length); }
        soude[i] = cle.get(k);
      }
      const chef = i => { while (pere[i] !== i) { pere[i] = pere[pere[i]]; i = pere[i]; } return i; };
      const coin = (t, j) => soude[idx ? idx.getX(t * 3 + j) : t * 3 + j];
      for (let t = 0; t < nTri; t++) { const r = chef(coin(t, 0)); pere[chef(coin(t, 1))] = r; pere[chef(coin(t, 2))] = r; }
      const groupes = new Map();
      for (let i = 0; i < pos.count; i++) {
        const r = chef(soude[i]);
        if (!groupes.has(r)) groupes.set(r, { sommets: 0, b: new THREE.Box3(), membres: [] });
        const g = groupes.get(r); g.sommets++; g.membres.push(i); g.b.expandByPoint(new THREE.Vector3(pos.getX(i), pos.getY(i), pos.getZ(i)));
      }
      const liste = [...groupes.values()].sort((u, v) => v.sommets - u.sommets);
      const choisies = String(cfg.iles3 || '').split(',').filter(Boolean).map(Number), c3 = new THREE.Color(cfg.couleur3 || '#ffffff');
      liste.forEach((g, n) => {
        const ctr = new THREE.Vector3(), tl = new THREE.Vector3(); g.b.getCenter(ctr); g.b.getSize(tl);
        iles.push({ maillage: o.name, n, sommets: g.sommets, centre: [arr(ctr.x), arr(ctr.y), arr(ctr.z)], taille: [arr(tl.x), arr(tl.y), arr(tl.z)] });
        if (choisies.includes(n)) for (const i of g.membres) c3.toArray(c, i * 3);
      });
      o.geometry.setAttribute('color', new THREE.BufferAttribute(c, 3));
      o.material = new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.75, metalness: 0, side: THREE.DoubleSide });
    });
  }
  if (cfg.silhouette) {
    const m = new THREE.MeshBasicMaterial({ color: cfg.silhouette, side: THREE.DoubleSide });
    racine.traverse(o => { if (o.isMesh) o.material = m; });
  } else if (cfg.plat) {
    racine.traverse(o => {
      if (!o.isMesh) return;
      const conv = a => new THREE.MeshBasicMaterial({ map: a.map || null, color: a.color || 0xffffff, transparent: a.transparent, alphaTest: a.alphaTest, side: a.side, vertexColors: a.vertexColors });
      o.material = Array.isArray(o.material) ? o.material.map(conv) : conv(o.material);
    });
  } else {
    if (cfg.mat) {
      // matieres mates, sans brillance ni emission : la texture seule, eclairee (opaque=1 retire aussi la carte de transparence)
      racine.traverse(o => {
        if (!o.isMesh || cfg.couleur) return;
        const conv = a => new THREE.MeshStandardMaterial({
          map: a.map || null, color: a.map ? 0xffffff : (a.color || 0xffffff), roughness: 0.75, metalness: 0, side: THREE.DoubleSide,
          transparent: cfg.opaque ? false : a.transparent, alphaMap: cfg.opaque ? null : (a.alphaMap || null), alphaTest: a.alphaTest, vertexColors: a.vertexColors,
        });
        o.material = Array.isArray(o.material) ? o.material.map(conv) : conv(o.material);
      });
    }
    scene.add(new THREE.HemisphereLight(0xffffff, 0x8a8a8a, 2.2));
    const soleil = new THREE.DirectionalLight(0xffffff, 1.6);
    soleil.position.copy(dir).multiplyScalar(3).add(haut.clone().multiplyScalar(2)).sub(droite.clone().multiplyScalar(1.5));
    scene.add(soleil);
  }

  const rendu = new THREE.WebGLRenderer({ antialias: true, alpha: true, preserveDrawingBuffer: true });
  rendu.setPixelRatio(1); rendu.setSize(W, H, false); rendu.setClearColor(0x000000, 0);
  rendu.render(scene, cam);

  const toile = document.createElement('canvas'); toile.width = W; toile.height = H;
  const c = toile.getContext('2d');
  c.drawImage(rendu.domElement, 0, 0);

  // L'inventaire du modele.
  const noeuds = [], ecran = new Map(), p = new THREE.Vector3();
  let n = 0;
  racine.traverse(o => {
    o.getWorldPosition(p);
    const q = p.clone().project(cam);
    const e = [arr((q.x + 1) / 2 * W, 1), arr((1 - q.y) / 2 * H, 1)];
    ecran.set(o, e);
    const d = { n: n++, nom: o.name, type: o.type, parent: o.parent && o.parent !== scene ? o.parent.name : null, monde: [arr(p.x), arr(p.y), arr(p.z)], ecran: e };
    if (o.isMesh) {
      d.sommets = o.geometry.attributes.position.count;
      d.triangles = (o.geometry.index ? o.geometry.index.count : d.sommets) / 3;
      d.peau = !!o.isSkinnedMesh;
      if (o.isSkinnedMesh) d.os = o.skeleton.bones.length;
      if (o.morphTargetInfluences) d.morphes = o.morphTargetInfluences.length;
      d.matieres = (Array.isArray(o.material) ? o.material : [o.material]).map(m => m.name || m.type);
      d.matieres_detail = (Array.isArray(o.material) ? o.material : [o.material]).map(m => ({
        nom: m.name, type: m.type, couleur: m.color ? '#' + m.color.getHexString() : null,
        emissive: m.emissive ? '#' + m.emissive.getHexString() : null, speculaire: m.specular ? '#' + m.specular.getHexString() : null,
        opacite: m.opacity, transparent: m.transparent, cote: m.side, couleurs_sommets: !!m.vertexColors,
        image: m.map ? { nom: m.map.name, source: String((m.map.image && (m.map.image.currentSrc || m.map.image.src)) || '').slice(-80), l: m.map.image ? m.map.image.width : 0, h: m.map.image ? m.map.image.height : 0 } : null,
      }));
      d.indexe = !!o.geometry.index; d.triangles = (o.geometry.index ? o.geometry.index.count : o.geometry.attributes.position.count) / 3;
      d.attributs = Object.keys(o.geometry.attributes);
    }
    noeuds.push(d);
  });

  if (cfg.os) {
    c.lineWidth = 2; c.font = 'bold 13px sans-serif'; c.textBaseline = 'middle';
    racine.traverse(o => {
      if (!o.isBone) return;
      const a = ecran.get(o);
      if (o.parent && o.parent.isBone) { const b = ecran.get(o.parent); c.strokeStyle = '#00c8ff'; c.beginPath(); c.moveTo(a[0], a[1]); c.lineTo(b[0], b[1]); c.stroke(); }
    });
    for (const d of noeuds) {
      if (d.type !== 'Bone') continue;
      c.fillStyle = '#ffe600'; c.beginPath(); c.arc(d.ecran[0], d.ecran[1], 4, 0, 7); c.fill();
      c.strokeStyle = '#000'; c.lineWidth = 3; c.strokeText(String(d.n), d.ecran[0] + 6, d.ecran[1]);
      c.fillStyle = '#fff'; c.fillText(String(d.n), d.ecran[0] + 6, d.ecran[1]);
    }
  }

  const t = new THREE.Vector3(); boite.getSize(t);
  return {
    png: toile.toDataURL('image/png'),
    infos: {
      image: [W, H], taille: [arr(t.x), arr(t.y), arr(t.z)],
      animations: animations.map((a, i) => ({ n: i, nom: a.name, duree: arr(a.duration, 3), pistes: a.tracks.length })),
      manquants, noeuds, iles,
    },
  };
};
window.pret = true;
</script>`;

(async () => {
  const nav = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await nav.newPage();
  const journal = [];
  page.on('console', m => journal.push(m.type() + ' : ' + m.text()));
  page.on('pageerror', e => journal.push('erreur : ' + e.message));
  await page.route('**', r => r.abort());
  await page.route('http://outil.local/**', async route => {
    const p = decodeURIComponent(new URL(route.request().url()).pathname);
    if (p === '/') return route.fulfill({ contentType: 'text/html', body: PAGE });
    let racine, rel;
    if (p.startsWith('/three/')) { racine = THREE_DIR; rel = p.slice(7); }
    else if (p.startsWith('/modele/')) { racine = MODELE_DIR; rel = p.slice(8); }
    else return route.fulfill({ status: 404, body: '' });
    const f = path.resolve(racine, rel);
    if (!f.startsWith(racine + path.sep) || !fs.existsSync(f) || !fs.statSync(f).isFile()) return route.fulfill({ status: 404, body: '' });
    return route.fulfill({ contentType: TYPES[path.extname(f).toLowerCase()] || 'application/octet-stream', body: fs.readFileSync(f) });
  });
  let code = 0;
  try {
    await page.goto('http://outil.local/');
    await page.waitForFunction('window.pret === true', null, { timeout: 30000 });
    const cfg = { ...opt, url: '/modele/' + encodeURIComponent(path.basename(MODELE)) };
    for (const k of ['lacet', 'lacet_pose', 'tangage', 'largeur', 'marge', 't', 'rx', 'ry', 'rz']) if (cfg[k] !== undefined) cfg[k] = +cfg[k];
    if (cfg.clip !== undefined && /^\d+$/.test(cfg.clip)) cfg.clip = +cfg.clip;
    if (opt.pose) cfg.pose = JSON.parse(fs.readFileSync(opt.pose, 'utf8'));
    const res = await page.evaluate(c => window.rendre(c), cfg);
    fs.writeFileSync(sortie, Buffer.from(res.png.split(',')[1], 'base64'));
    if (opt.infos) fs.writeFileSync(opt.infos, JSON.stringify(res.infos, null, 1));
    const i = res.infos;
    console.log(`image ${i.image.join(' x ')} | modele ${i.taille.join(' x ')} | ${i.noeuds.length} noeuds, ${i.noeuds.filter(d => d.type === 'Bone').length} os, ${i.noeuds.filter(d => d.sommets).length} maillages, ${i.animations.length} animations`);
    if (i.manquants.length) console.log('noeuds de la pose introuvables : ' + i.manquants.join(', '));
  } catch (e) {
    console.error('echec : ' + e.message);
    code = 1;
  }
  if (code || opt.journal) for (const l of journal) console.error(l);
  await nav.close();
  process.exit(code);
})();
