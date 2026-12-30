#!/usr/bin/env python3
"""Relève l'arène de Regna Ferox du monde de test pour l'atelier des animations.

    python3 tools/atelier_arene.py <dossier region du monde de test> <client.jar> <sortie.json>

Lit les fichiers de région, garde les blocs visibles (ceux qui touchent de l'air) autour du centre, et donne à chacun la
couleur moyenne de sa texture. La sortie reste privée : {"pal": [[nom, r, v, b, forme]], "b": [x, y, z, indice, ...]},
en blocs comptés depuis le point de départ de l'acteur (0.5, 65, 0.5). forme : 0 plein, 1 dalle basse, 2 dalle haute, 3 petit.
"""
import io, json, math, struct, sys, zipfile, zlib
from pathlib import Path

RAYON, BAS, HAUT, SOL = 62, 58, 100, 65


def nbt(buf):
    pos = 0

    def lire(fmt):
        nonlocal pos
        v = struct.unpack_from(fmt, buf, pos); pos += struct.calcsize(fmt); return v[0]

    def chaine():
        nonlocal pos
        n = lire(">H"); s = buf[pos:pos + n].decode("utf-8", "replace"); pos += n; return s

    def valeur(t):
        nonlocal pos
        if t == 1: return lire(">b")
        if t == 2: return lire(">h")
        if t == 3: return lire(">i")
        if t == 4: return lire(">q")
        if t == 5: return lire(">f")
        if t == 6: return lire(">d")
        if t == 7: n = lire(">i"); pos += n; return None
        if t == 8: return chaine()
        if t == 9:
            e = lire(">b"); n = lire(">i"); return [valeur(e) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                k = lire(">b")
                if k == 0: return d
                nom = chaine(); d[nom] = valeur(k)
        if t == 11: n = lire(">i"); pos += 4 * n; return None
        if t == 12:
            n = lire(">i"); v = struct.unpack_from(">%dQ" % n, buf, pos); pos += 8 * n; return v
        raise ValueError(t)

    t = lire(">b"); chaine(); return valeur(t)


def troncons(dossier):
    r = RAYON // 16 + 1
    for f in sorted(Path(dossier).glob("r.*.mca")):
        d = f.read_bytes()
        for i in range(1024):
            o = struct.unpack_from(">I", d, i * 4)[0]
            if not o: continue
            deb = (o >> 8) * 4096; n, comp = struct.unpack_from(">IB", d, deb)
            if comp != 2: continue
            c = nbt(zlib.decompress(d[deb + 5:deb + 4 + n]))
            if abs(c.get("xPos", 99)) <= r + 1 and abs(c.get("zPos", 99)) <= r + 1: yield c


def nom_de(p):
    """(nom sans « minecraft: », type de dalle) d'une entrée de palette, écrite en texte ou en table selon la version."""
    if isinstance(p, dict): return p["Name"].split(":")[-1], (p.get("Properties") or {}).get("type", "")
    nom, _, props = p.partition("["); typ = ""
    for kv in props.rstrip("]").split(","):
        if kv.startswith("type="): typ = kv[5:]
    return nom.split(":")[-1], typ


def main():
    region, jar, sortie = sys.argv[1:4]
    blocs = {}
    for c in troncons(region):
        cx, cz = c["xPos"] * 16, c["zPos"] * 16
        for s in c.get("sections", []):
            y0 = s["Y"] * 16; bs = s.get("block_states")
            if not bs or y0 + 15 < BAS - 1 or y0 > HAUT + 1: continue
            pal = bs["palette"]; data = bs.get("data")
            if not data:
                if nom_de(pal[0])[0] == "air": continue
                idx = lambda i: 0
            else:
                bits = max(4, (len(pal) - 1).bit_length()); par = 64 // bits; masque = (1 << bits) - 1
                idx = lambda i: (data[i // par] >> (i % par * bits)) & masque
            for i in range(4096):
                p = nom_de(pal[idx(i)])
                if p[0] in ("air", "cave_air", "void_air"): continue
                blocs[(cx + (i & 15), y0 + (i >> 8), cz + (i >> 4 & 15))] = p
    MINCES = ("torch", "fire", "bars", "chain", "lantern", "banner", "carpet", "glass", "slab", "stairs", "wall", "fence", "candle", "button", "sign", "trapdoor", "door", "campfire", "light", "barrier", "rod", "head", "pot")
    plein = lambda k: k in blocs and not any(m in blocs[k][0] for m in MINCES)
    z = zipfile.ZipFile(jar)
    noms = set(z.namelist())
    from PIL import Image

    def couleur(nom):
        base = nom
        for fin in ("_stairs", "_slab", "_wall", "_fence", "_wall_banner", "_banner", "_carpet"):
            if base.endswith(fin): base = base[:-len(fin)]
        for n in (nom, nom + "_top", nom + "_side", base, base + "s", base + "_planks", base + "_top", base + "_side", base + "_wool", base.replace("smooth_", ""), nom.replace("waxed_", ""), base.replace("wall_", ""), base + "_0"):
            f = "assets/minecraft/textures/block/%s.png" % n
            if f in noms:
                im = Image.open(io.BytesIO(z.read(f))).convert("RGBA"); d = im.tobytes(); px = [d[i:i + 4] for i in range(0, len(d), 4) if d[i + 3] > 40]
                if px: return [round(sum(p[i] for p in px) / len(px)) for i in range(3)]
        return None

    pal, ind, sortie_b, sans = [], {}, [], set()
    for (x, y, zz), (nom, typ) in sorted(blocs.items()):
        if math.hypot(x, zz) > RAYON or not BAS <= y <= HAUT: continue
        if nom in ("barrier", "light", "structure_void"): continue
        if all(plein(k) for k in ((x + 1, y, zz), (x - 1, y, zz), (x, y + 1, zz), (x, y - 1, zz), (x, y, zz + 1), (x, y, zz - 1))): continue
        forme = 1 if "slab" in nom and typ == "bottom" else 2 if "slab" in nom and typ == "top" else 3 if any(m in nom for m in ("torch", "lantern", "chain", "candle", "button", "rod", "pot")) else 0
        cle = (nom, forme)
        if cle not in ind:
            c = couleur(nom)
            if c is None: sans.add(nom); c = [120, 110, 105]
            if "fire" in nom or "torch" in nom or "lantern" in nom: c = [248, 170, 60]
            ind[cle] = len(pal); pal.append([nom, *c, forme])
        sortie_b += [x, y - SOL, zz, ind[cle]]
    Path(sortie).write_text(json.dumps({"pal": pal, "b": sortie_b}, separators=(",", ":")))
    print(f"{len(sortie_b) // 4} blocs visibles, {len(pal)} sortes, {Path(sortie).stat().st_size // 1024} Kio ; sans texture : {sorted(sans)}")


if __name__ == "__main__":
    main()
