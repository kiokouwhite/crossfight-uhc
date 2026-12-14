#!/usr/bin/env python3
"""Met le site complet en ligne derrière un lien secret : https://kiokouwhite.github.io/crossfight-uhc/<code>.

Usage :  python3 tools/site_chiffre.py        (il faut le module cryptography : pip install cryptography)

Le dépôt est public : le site complet (prive/site/index.html) n'y va que chiffré, dans site/complet.bin (AES-256-GCM,
la clé tirée du code par PBKDF2-SHA256). Le code est dans prive/site_complet.json (« code »), que git ignore, et dans
le lien, nulle part ailleurs : sans lui, le fichier est illisible, même dans le dépôt. Le script écrit aussi
site/404.html, la page que GitHub Pages sert pour toute adresse qu'il ne connaît pas : si la fin de l'adresse est le
code, elle télécharge site/complet.bin, le déchiffre dans le navigateur et affiche le site complet à sa place ; sinon,
elle dit que la page n'existe pas. Si le site complet n'a pas changé, site/complet.bin reste tel quel.
"""
import gzip
import hashlib
import json
import re
import secrets
import struct
import sys
from pathlib import Path

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

ROOT = Path(__file__).resolve().parent.parent
COMPLET = ROOT / "prive" / "site" / "index.html"
CODE = ROOT / "prive" / "site_complet.json"
BIN = ROOT / "site" / "complet.bin"
PAGE_404 = ROOT / "site" / "404.html"
MAGIC, ITERATIONS = b"CFUC", 200_000
# complet.bin : « CFUC », le nombre d'itérations (4 octets), le sel (16), le nonce (12), puis le site complet compressé
# (gzip) et chiffré, suivi de son étiquette d'authentification (16).
ENTETE = struct.Struct(">4sI16s12s")


def cle(code, sel, iterations):
    return hashlib.pbkdf2_hmac("sha256", code.encode(), sel, iterations, dklen=32)


def dechiffrer(data, code):
    magic, iterations, sel, nonce = ENTETE.unpack_from(data)
    assert magic == MAGIC
    return gzip.decompress(AESGCM(cle(code, sel, iterations)).decrypt(nonce, data[ENTETE.size:], None))


def chiffrer(html, code):
    sel, nonce = secrets.token_bytes(16), secrets.token_bytes(12)
    return ENTETE.pack(MAGIC, ITERATIONS, sel, nonce) + AESGCM(cle(code, sel, ITERATIONS)).encrypt(nonce, gzip.compress(html, mtime=0), None)


def page_404(version):
    """La page des adresses inconnues : rien de secret, ni le code ni le site."""
    return f"""<!doctype html>
<html lang="fr">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="robots" content="noindex">
<title>Crossfight UHC</title>
<style>
:root{{color-scheme:dark}}
body{{margin:0;min-height:100vh;display:grid;place-items:center;background:#0e1118;color:#e8ecf3;font:16px/1.55 system-ui,sans-serif;text-align:center}}
main{{padding:24px max(16px,env(safe-area-inset-left,0px))}}
h1{{margin:0 0 8px;font-size:1.6rem}}
a{{color:#6fb1ff}}
</style>
</head>
<body>
<main id="m"><p>Chargement…</p></main>
<script>
(async () => {{
  // l'adresse : /<dépôt>/<code>
  const parts = location.pathname.split('/').filter(Boolean);
  const base = '/' + (parts.length > 1 ? parts[0] + '/' : '');
  const code = parts.length === 2 ? decodeURIComponent(parts[1]) : '';
  const introuvable = () => {{
    document.getElementById('m').innerHTML = '<h1>Cette page n’existe pas.</h1><p><a href="' + base + '">Aller au guide de Crossfight UHC</a></p>';
  }};
  if (!/^[a-z0-9]{{12,64}}$/.test(code)) return introuvable();
  try {{
    const r = await fetch(base + 'complet.bin?v={version}');
    if (!r.ok) throw new Error('complet.bin');
    const b = new Uint8Array(await r.arrayBuffer());
    if (String.fromCharCode(...b.slice(0, 4)) !== 'CFUC') throw new Error('format');
    const iterations = new DataView(b.buffer).getUint32(4);
    const sel = b.slice(8, 24), nonce = b.slice(24, 36);
    const mot = await crypto.subtle.importKey('raw', new TextEncoder().encode(code), 'PBKDF2', false, ['deriveKey']);
    const cle = await crypto.subtle.deriveKey({{ name: 'PBKDF2', salt: sel, iterations, hash: 'SHA-256' }}, mot,
                                               {{ name: 'AES-GCM', length: 256 }}, false, ['decrypt']);
    const gz = await crypto.subtle.decrypt({{ name: 'AES-GCM', iv: nonce }}, cle, b.slice(36));
    const html = await new Response(new Blob([gz]).stream().pipeThrough(new DecompressionStream('gzip'))).text();
    document.open();
    document.write(html);
    document.close();
  }} catch (e) {{
    introuvable();
  }}
}})();
</script>
</body>
</html>
"""


def main():
    code = json.loads(CODE.read_text(encoding="utf-8"))["code"]
    assert re.fullmatch(r"[a-z0-9]{12,64}", code), "le code : de 12 à 64 lettres minuscules et chiffres"
    html = COMPLET.read_bytes()
    try:
        inchange = dechiffrer(BIN.read_bytes(), code) == html
    except Exception:
        inchange = False
    if not inchange:
        data = chiffrer(html, code)
        assert dechiffrer(data, code) == html
        BIN.write_bytes(data)
    version = hashlib.sha256(BIN.read_bytes()).hexdigest()[:12]
    page = page_404(version)
    assert code not in page and code.encode() not in BIN.read_bytes()
    PAGE_404.write_text(page, encoding="utf-8")
    print(f"site/complet.bin : {'inchangé' if inchange else 'chiffré'}, {BIN.stat().st_size // 1024} Ko ; site/404.html écrit")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
