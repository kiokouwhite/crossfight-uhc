#!/usr/bin/env python3
"""Fait d'un .schem (Sponge, WorldEdit depuis la 1.13) un monde que tools/lieu.py sait preparer.

Usage :  python3 tools/schem_monde.py <fichier.schem> <dossier du monde a creer> [--y 64] [--sans-nappe]

Un .schem n'est pas un monde : c'est un bloc de construction (largeur, hauteur, longueur, une palette de blocs et un
numero de palette par bloc). Le plugin, lui, copie ses lieux depuis un monde. Ce script ecrit donc un monde vide ou la
construction est posee, son coin en (0, --y, 0), dans le format des mondes d'aujourd'hui (une palette par section),
avec le numero de version des donnees du fichier : le serveur le met a jour en le lisant s'il est plus ancien que lui.
Ce que portent les blocs (panneaux, coffres...) est garde ; les creatures ne le sont pas. Lit les versions 2 et 3 du
format. --sans-nappe enleve l'eau de la couche la plus basse, quand la construction est posee sur une nappe d'eau
qui ferait un bassin carre une fois le lieu pose sur la map. Ensuite : python3 tools/lieu.py <dossier> <nom> ...   Demande nbtlib et numpy.
"""
import io
import struct
import sys
import time
import zlib
from pathlib import Path

import nbtlib
import numpy as np
from nbtlib import Byte, Compound, Int, List, Long, LongArray, String


def varints(raw: bytes, count: int) -> np.ndarray:
    """Les numeros de palette : des entiers de longueur variable, sept bits par octet."""
    out = np.zeros(count, dtype=np.int32)
    i = n = 0
    while n < count:
        value = shift = 0
        while True:
            b = raw[i]
            i += 1
            value |= (b & 127) << shift
            if b < 128:
                break
            shift += 7
        out[n] = value
        n += 1
    return out


def state(text: str) -> Compound:
    """« minecraft:oak_stairs[facing=east,half=top] » : le bloc et ses proprietes, comme dans une palette de chunk."""
    name, _, props = text.partition("[")
    c = Compound({"Name": String(name)})
    if props:
        c["Properties"] = Compound({k: String(v) for k, v in (p.split("=") for p in props.rstrip("]").split(","))})
    return c


def pack(indices: np.ndarray, size: int) -> LongArray:
    """4096 numeros de palette en entiers de 64 bits : autant de bits qu'il en faut (4 au moins), sans chevaucher deux entiers."""
    bits = max(4, int(size - 1).bit_length())
    per = 64 // bits
    padded = np.zeros(-(-4096 // per) * per, dtype=np.uint64)
    padded[:4096] = indices
    longs = np.zeros(len(padded) // per, dtype=np.uint64)
    for k in range(per):
        longs |= padded[k::per] << np.uint64(k * bits)
    return LongArray(longs.astype(np.int64))


def main() -> int:
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if len(args) != 2:
        print(__doc__)
        return 1
    base = int(sys.argv[sys.argv.index("--y") + 1]) if "--y" in sys.argv else 64
    if base % 16:
        print("--y doit etre un multiple de 16")
        return 1
    src, out = Path(args[0]), Path(args[1])
    s = nbtlib.load(src, gzipped=True)
    s = s.get("Schematic", s)
    W, H, L = int(s["Width"]), int(s["Height"]), int(s["Length"])
    version = int(s["DataVersion"])
    blocks = s.get("Blocks", s)                                   # version 3 : sous « Blocks » ; version 2 : a la racine
    names = {int(v): k for k, v in blocks["Palette"].items()}
    data = np.asarray(blocks["BlockData"] if "BlockData" in blocks else blocks["Data"], dtype=np.uint8).tobytes()
    ids = varints(data, W * H * L).reshape(H, L, W)
    air = next((i for i, n in names.items() if n == "minecraft:air"), None)
    if "--sans-nappe" in sys.argv:
        # La nappe d'eau sur laquelle la construction est posee (sa couche la plus basse) : on l'enleve, avec ce qui y pousse.
        low = next(y for y in range(H) if (ids[y] != air).any())
        wet = [i for i, n in names.items() if n.split("[")[0] in ("minecraft:water", "minecraft:kelp", "minecraft:kelp_plant", "minecraft:seagrass", "minecraft:tall_seagrass")]
        ids[low][np.isin(ids[low], wet)] = air
    tiles = {}
    for t in blocks.get("BlockEntities", []):
        x, y, z = (int(v) for v in t["Pos"])
        e = Compound({k: v for k, v in (t.get("Data") or t).items() if k not in ("Pos", "Id", "Data")})
        e.update({"id": String(str(t["Id"])), "x": Int(x), "y": Int(y + base), "z": Int(z), "keepPacked": Byte(0)})
        tiles.setdefault((x >> 4, z >> 4), []).append(e)

    (out / "region").mkdir(parents=True, exist_ok=True)
    regions, count = {}, 0
    for cz in range((L + 15) // 16):
        for cx in range((W + 15) // 16):
            sections = []
            for sy in range((H + 15) // 16):
                sec = np.full((16, 16, 16), -1, dtype=np.int32)
                part = ids[sy * 16:sy * 16 + 16, cz * 16:cz * 16 + 16, cx * 16:cx * 16 + 16]
                sec[:part.shape[0], :part.shape[1], :part.shape[2]] = part
                used = [int(u) for u in np.unique(sec) if u >= 0 and u != air]
                if not used:
                    continue
                palette = ["minecraft:air"] + [names[u] for u in used]
                remap = np.zeros(max(names) + 2, dtype=np.uint64)          # tout le reste (air, hors du fichier) : 0
                for k, u in enumerate(used):
                    remap[u] = k + 1
                flat = remap[np.where(sec < 0, max(names) + 1, sec)].reshape(-1)
                sections.append(Compound({"Y": Byte(base // 16 + sy),
                                          "block_states": Compound({"palette": List[Compound]([state(n) for n in palette]), "data": pack(flat, len(palette))}),
                                          "biomes": Compound({"palette": List[String]([String("minecraft:plains")])})}))
            if not sections:
                continue
            chunk = Compound({"DataVersion": Int(version), "xPos": Int(cx), "zPos": Int(cz), "yPos": Int(-4), "Status": String("minecraft:full"),
                              "LastUpdate": Long(0), "InhabitedTime": Long(0), "isLightOn": Byte(0), "sections": List[Compound](sections),
                              "block_entities": List[Compound](tiles.get((cx, cz), [])), "block_ticks": List[Compound]([]), "fluid_ticks": List[Compound]([]),
                              "Heightmaps": Compound({}), "structures": Compound({"References": Compound({}), "starts": Compound({})}),
                              "PostProcessing": List[List[nbtlib.Short]]([])})
            buf = io.BytesIO()
            nbtlib.File(chunk).write(buf)
            payload = zlib.compress(buf.getvalue(), 6)
            raw = struct.pack(">IB", len(payload) + 1, 2) + payload
            raw += bytes(-len(raw) % 4096)
            regions.setdefault((cx >> 5, cz >> 5), {})[(cx & 31) + (cz & 31) * 32] = raw
            count += 1
    for (rx, rz), chunks in regions.items():
        head, body = bytearray(8192), bytearray()
        for i, raw in sorted(chunks.items()):
            head[i * 4:i * 4 + 4] = struct.pack(">I", ((2 + len(body) // 4096) << 8) | (len(raw) // 4096))
            body += raw
        (out / "region" / f"r.{rx}.{rz}.mca").write_bytes(bytes(head) + bytes(body))
    info = Compound({"Data": Compound({
        "version": Int(19133), "initialized": Byte(1), "LevelName": String(src.stem), "generatorName": String("flat"), "generatorVersion": Int(0),
        "generatorOptions": String(""), "RandomSeed": Long(0), "MapFeatures": Byte(0), "LastPlayed": Long(int(time.time() * 1000)), "SizeOnDisk": Long(0),
        "allowCommands": Byte(1), "hardcore": Byte(0), "GameType": Int(1), "Difficulty": Byte(2), "Time": Long(0), "DayTime": Long(6000),
        "SpawnX": Int(W // 2), "SpawnY": Int(base + H), "SpawnZ": Int(L // 2), "raining": Byte(0), "rainTime": Int(0), "thundering": Byte(0),
        "thunderTime": Int(0), "clearWeatherTime": Int(0), "GameRules": Compound({})})})
    nbtlib.File(info).save(out / "level.dat", gzipped=True)
    print(f"{src.name} : {W} x {H} x {L} blocs, {len(names)} sortes de blocs, {sum(len(v) for v in tiles.values())} blocs a contenu, donnees {version} -> {count} chunks dans {out}, pose a y = {base}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
