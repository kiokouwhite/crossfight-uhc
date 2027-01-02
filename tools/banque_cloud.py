#!/usr/bin/env python3
"""Les banques de sons et les fichiers prives, gardes pour de bon dans un bucket Backblaze B2 prive.

Le conteneur ou tourne Claude est efface de temps en temps : ce qui n'est que dans prive/ ou resourcepack-prive/ ne
survit pas. Le bucket, si. La cle (keyID et applicationKey, limitee a ce bucket, en lecture et ecriture) est un secret
reseau de l'environnement pour api.backblazeb2.com : le proxy l'ajoute lui-meme a la demande d'autorisation. Elle n'est
jamais dans le code, la ligne de commande ou un fichier. L'autorisation rend un jeton de 24 h, garde en memoire
seulement.

Dans le bucket :
  banques/<banque>/<pack>/<chemin d'origine>   les enregistrements tels qu'ils sont arrives, octet pour octet
  banques/<banque>/inventaire.json             une ligne par son : ou il est, sa duree, son format, ses passages
  prive/...  resourcepack-prive/...            le miroir des deux dossiers prives, fichier par fichier
  instantanes/prive.tar                        les memes en une seule archive, pour tout restaurer d'un coup

Les montages lisent un son par son chemin court (<banque>/<pack>/<nom>.flac, comme avant) : fichier_banque() le
cherche dans l'inventaire et le telecharge dans prive/banques_cache/ la premiere fois.

Usage : python3 tools/banque_cloud.py <commande>
  etat                          le bucket, le nombre de fichiers et la place prise
  liste [prefixe]               les fichiers du bucket
  envoyer <local> <distant>     un fichier ou un dossier (seuls les fichiers nouveaux ou changes partent)
  recuperer <distant> <local>   un fichier, ou tout ce qui commence par <distant>/ dans le dossier <local>
  sauver                        le miroir de prive/ et resourcepack-prive/ (sans le cache des banques ni le pack bati),
                                puis l'archive instantanes/prive.tar si quelque chose a change
  restaurer [--ecraser]         ce qui manque ici est retelecharge (avec --ecraser, ce qui differe aussi) ; quand il
                                manque beaucoup de fichiers (un conteneur neuf), l'archive d'abord
  cache [Go]                    la place du cache des banques ; avec un nombre, vide les plus anciens au-dela
"""
import hashlib
import json
import os
import sys
import tarfile
import tempfile
import threading
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API = os.environ.get("CROSSFIGHT_B2_API", "https://api.backblazeb2.com") + "/b2api/v3/"
BANQUES = ROOT / "prive" / "banques"
CACHE = ROOT / "prive" / "banques_cache"
MIROIRS = ("prive", "resourcepack-prive")
EXCLUS = ("prive/banques/", "prive/banques_cache/", "prive/CrossfightPackComplet.zip", "prive/CrossfightPackAuto.zip")
GROS = 200_000_000                 # au-dela, l'envoi se fait en parties
REESSAIS = (401, 408, 429, 500, 502, 503, 504)
INSTANTANE = "instantanes/prive.tar"


class Erreur(Exception):
    pass


def sha1_fichier(chemin):
    h = hashlib.sha1()
    with open(chemin, "rb") as f:
        for bloc in iter(lambda: f.read(1 << 20), b""):
            h.update(bloc)
    return h.hexdigest()


def sha1_distant(f):
    """Le sha1 d'un fichier du bucket : contentSha1, ou celui qu'on a range dans fileInfo pour un envoi en parties."""
    s = (f.get("contentSha1") or "").removeprefix("unverified:")
    if not s or s == "none":
        s = (f.get("fileInfo") or {}).get("large_file_sha1", "")
    return s


def nom_url(nom):
    return urllib.parse.quote(nom, safe="/")


def message(e):
    try:
        d = json.loads(e.read().decode("utf-8", "replace"))
        return f"{d.get('code')} : {d.get('message')}"
    except (ValueError, OSError):
        return str(e)


def attendre(essai):
    time.sleep(min(30, 2 ** essai))


class B2:
    def __init__(self):
        self._fil = threading.local()     # chaque fil garde son URL d'envoi tant qu'elle marche
        self.autoriser()

    def autoriser(self):
        try:
            with urllib.request.urlopen(urllib.request.Request(API + "b2_authorize_account"), timeout=60) as r:
                d = json.load(r)
        except urllib.error.HTTPError as e:
            if e.code == 401:
                raise Erreur("Backblaze refuse l'autorisation : la cle n'est pas (encore) dans les secrets reseau de "
                             "l'environnement pour api.backblazeb2.com, ou elle est fausse. " + message(e))
            raise Erreur(f"autorisation : HTTP {e.code} {message(e)}")
        info = (d.get("apiInfo") or {}).get("storageApi") or d
        self.jeton = d["authorizationToken"]
        self.compte = d.get("accountId")
        self.api = info["apiUrl"]
        self.telechargement = info["downloadUrl"]
        self.partie = max(info.get("absoluteMinimumPartSize", 5_000_000),
                          min(info.get("recommendedPartSize", 100_000_000), GROS // 2))
        permis = info.get("allowed") or d.get("allowed") or {}
        seaux = [b for b in (permis.get("buckets") or []) if b and b.get("id")]
        if not seaux and permis.get("bucketId"):
            seaux = [{"id": permis["bucketId"], "name": permis.get("bucketName")}]
        if not seaux:
            seaux = [{"id": b["bucketId"], "name": b["bucketName"]}
                     for b in self.appel("b2_list_buckets", {"accountId": self.compte})["buckets"]]
        voulu = os.environ.get("CROSSFIGHT_B2_BUCKET")
        if voulu:
            seaux = [b for b in seaux if b.get("name") == voulu]
        if len(seaux) != 1:
            raise Erreur("la cle donne acces a %d buckets : limite-la a un seul, ou mets son nom dans la variable "
                         "CROSSFIGHT_B2_BUCKET" % len(seaux))
        self.seau_id, self.seau = seaux[0]["id"], seaux[0]["name"]
        if not self.seau:
            self.seau = next(b["bucketName"] for b in self.appel("b2_list_buckets", {
                "accountId": self.compte, "bucketId": self.seau_id})["buckets"])

    def appel(self, nom, corps):
        for essai in range(6):
            req = urllib.request.Request(f"{self.api}/b2api/v3/{nom}", data=json.dumps(corps).encode(), method="POST",
                                         headers={"Authorization": self.jeton, "Content-Type": "application/json"})
            try:
                with urllib.request.urlopen(req, timeout=120) as r:
                    return json.load(r)
            except urllib.error.HTTPError as e:
                if e.code == 401 and essai < 5:
                    self.autoriser()            # jeton expire
                    continue
                if e.code in REESSAIS and essai < 5:
                    attendre(essai)
                    continue
                raise Erreur(f"{nom} : HTTP {e.code} {message(e)}")
            except (urllib.error.URLError, ConnectionError, TimeoutError):
                if essai == 5:
                    raise
                attendre(essai)

    def liste(self, prefixe=""):
        debut = None
        while True:
            corps = {"bucketId": self.seau_id, "prefix": prefixe, "maxFileCount": 10000}
            if debut:
                corps["startFileName"] = debut
            d = self.appel("b2_list_file_names", corps)
            yield from (f for f in d["files"] if f.get("action", "upload") == "upload")
            debut = d.get("nextFileName")
            if not debut:
                return

    def _poster(self, cible, donnees, entetes):
        """Un envoi vers une URL d'envoi ; cible() en donne une nouvelle a chaque essai, comme Backblaze le demande."""
        for essai in range(6):
            url, jeton = cible(essai)
            h = dict(entetes, Authorization=jeton)
            corps = donnees() if callable(donnees) else donnees
            try:
                with urllib.request.urlopen(urllib.request.Request(url, data=corps, method="POST", headers=h),
                                            timeout=900) as r:
                    return json.load(r)
            except urllib.error.HTTPError as e:
                if e.code in REESSAIS and essai < 5:
                    attendre(essai)
                    continue
                raise Erreur(f"envoi : HTTP {e.code} {message(e)}")
            except (urllib.error.URLError, ConnectionError, TimeoutError):
                if essai == 5:
                    raise
                attendre(essai)
            finally:
                if hasattr(corps, "close"):
                    corps.close()

    def envoyer_fichier(self, chemin, nom, sha1=None, info=None):
        chemin = Path(chemin)
        sha1 = sha1 or sha1_fichier(chemin)
        taille = chemin.stat().st_size
        info = dict(info or {}, src_last_modified_millis=str(int(chemin.stat().st_mtime * 1000)))
        if taille < GROS:
            def cible(essai):
                if essai or getattr(self._fil, "url", None) is None:      # apres un echec, une URL neuve
                    u = self.appel("b2_get_upload_url", {"bucketId": self.seau_id})
                    self._fil.url = (u["uploadUrl"], u["authorizationToken"])
                return self._fil.url
            entetes = {"X-Bz-File-Name": nom_url(nom), "Content-Type": "b2/x-auto", "Content-Length": str(taille),
                       "X-Bz-Content-Sha1": sha1}
            entetes.update({f"X-Bz-Info-{k}": v for k, v in info.items()})
            return self._poster(cible, lambda: open(chemin, "rb"), entetes)
        debut = self.appel("b2_start_large_file", {"bucketId": self.seau_id, "fileName": nom,
                                                   "contentType": "b2/x-auto",
                                                   "fileInfo": dict(info, large_file_sha1=sha1)})
        fid, sommes = debut["fileId"], []

        def cible(essai):
            u = self.appel("b2_get_upload_part_url", {"fileId": fid})
            return u["uploadUrl"], u["authorizationToken"]
        with open(chemin, "rb") as f:
            for n, bloc in enumerate(iter(lambda: f.read(self.partie), b""), 1):
                s = hashlib.sha1(bloc).hexdigest()
                self._poster(cible, bloc, {"X-Bz-Part-Number": str(n), "Content-Length": str(len(bloc)),
                                           "X-Bz-Content-Sha1": s})
                sommes.append(s)
        return self.appel("b2_finish_large_file", {"fileId": fid, "partSha1Array": sommes})

    def recuperer_fichier(self, nom, dest):
        dest = Path(dest)
        dest.parent.mkdir(parents=True, exist_ok=True)
        tmp = dest.with_name(dest.name + ".part")
        url = f"{self.telechargement}/file/{nom_url(self.seau)}/{nom_url(nom)}"
        for essai in range(6):
            try:
                req = urllib.request.Request(url, headers={"Authorization": self.jeton})
                with urllib.request.urlopen(req, timeout=900) as r, open(tmp, "wb") as sortie:
                    attendu = (r.headers.get("X-Bz-Content-Sha1") or "").removeprefix("unverified:")
                    if not attendu or attendu == "none":
                        attendu = r.headers.get("X-Bz-Info-large_file_sha1", "")
                    h = hashlib.sha1()
                    for bloc in iter(lambda: r.read(1 << 20), b""):
                        h.update(bloc)
                        sortie.write(bloc)
                if attendu and h.hexdigest() != attendu:
                    raise Erreur(f"{nom} : telechargement abime (sha1 {h.hexdigest()} au lieu de {attendu})")
                tmp.replace(dest)
                return dest
            except urllib.error.HTTPError as e:
                if e.code == 401 and essai < 5:
                    self.autoriser()
                    continue
                if e.code in REESSAIS and essai < 5:
                    attendre(essai)
                    continue
                raise Erreur(f"{nom} : HTTP {e.code} {message(e)}")
            except (urllib.error.URLError, ConnectionError, TimeoutError):
                if essai == 5:
                    raise
                attendre(essai)
            finally:
                tmp.unlink(missing_ok=True)

    def anciennes_versions(self, nom):
        """Efface les versions plus anciennes d'un fichier (l'archive est remplacee a chaque sauvegarde)."""
        d = self.appel("b2_list_file_versions", {"bucketId": self.seau_id, "startFileName": nom, "prefix": nom,
                                                 "maxFileCount": 1000})
        versions = sorted((v for v in d["files"] if v["fileName"] == nom), key=lambda v: v["uploadTimestamp"])
        for v in versions[:-1]:
            self.appel("b2_delete_file_version", {"fileName": nom, "fileId": v["fileId"]})
        return max(0, len(versions) - 1)

    def recuperer_plusieurs(self, paires, dire=print, fils=16):
        """Telecharge les (nom distant, chemin local), plusieurs a la fois."""
        paires = list(paires)
        if not paires:
            return 0
        debut, pas = time.time(), max(1, len(paires) // 10)
        with ThreadPoolExecutor(fils) as ex:
            travaux = [ex.submit(self.recuperer_fichier, n, d) for n, d in paires]
            for i, t in enumerate(as_completed(travaux), 1):
                t.result()
                if i % pas == 0 or i == len(travaux):
                    dire(f"  {i}/{len(travaux)} recupere(s), {time.time() - debut:.0f} s")
        return len(paires)

    def synchroniser(self, paires, distants=None, dire=print, fils=24):
        """Envoie les (chemin local, nom distant) nouveaux ou changes, plusieurs a la fois. Rend (envoyes, deja la)."""
        a_envoyer, deja = [], 0
        for chemin, nom in paires:
            s = sha1_fichier(chemin)
            if distants is not None and distants.get(nom) == s:
                deja += 1
            else:
                a_envoyer.append((chemin, nom, s))
        if not a_envoyer:
            return 0, deja
        octets = sum(c.stat().st_size for c, _, _ in a_envoyer)
        dire(f"  {len(a_envoyer)} fichier(s) a envoyer ({octets / 1e6:.0f} Mo)")
        debut, pas = time.time(), max(1, len(a_envoyer) // 20)
        with ThreadPoolExecutor(fils) as ex:
            travaux = [ex.submit(self.envoyer_fichier, c, n, s) for c, n, s in a_envoyer]
            for i, t in enumerate(as_completed(travaux), 1):
                t.result()
                if i % pas == 0 or i == len(travaux):
                    dire(f"  {i}/{len(travaux)} envoye(s), {time.time() - debut:.0f} s")
        return len(a_envoyer), deja


_b2 = None


def b2():
    global _b2
    if _b2 is None:
        _b2 = B2()
    return _b2


def inventaire(banque):
    """L'inventaire d'une banque : la copie locale, sinon celle du bucket (rapatriee)."""
    local = BANQUES / banque / "inventaire.json"
    if not local.exists():
        b2().recuperer_fichier(f"banques/{banque}/inventaire.json", local)
    return json.loads(local.read_text(encoding="utf-8"))


def fichier_banque(chemin):
    """Le fichier d'un son de banque (<banque>/<pack>/<nom>.flac) : sur place s'il y est, sinon telecharge du bucket
    dans le cache la premiere fois."""
    local = BANQUES / chemin
    if local.exists():
        return local
    banque, cle = chemin.split("/", 1)
    e = inventaire(banque).get(cle)
    if not e or "objet" not in e:
        raise FileNotFoundError(f"{chemin} : absent de l'inventaire de la banque {banque}")
    dest = CACHE / e["objet"]
    if not dest.exists():
        b2().recuperer_fichier(e["objet"], dest)
    os.utime(dest)                       # pour vider le cache par les plus anciens
    return dest


def paires_locales(local, distant):
    local = Path(local)
    if local.is_file():
        yield local, distant
        return
    for p in sorted(local.rglob("*")):
        if p.is_file() and not p.name.endswith(".part"):
            yield p, f"{distant.rstrip('/')}/{p.relative_to(local).as_posix()}"


def fichiers_prives():
    for racine in MIROIRS:
        for p in sorted((ROOT / racine).rglob("*")):
            if not p.is_file() or p.name.endswith(".part"):
                continue
            rel = p.relative_to(ROOT).as_posix()
            if any(rel == e or rel.startswith(e) for e in EXCLUS):
                continue
            yield p, rel
    if BANQUES.is_dir():                 # les inventaires des banques vont avec les banques
        for inv in sorted(BANQUES.glob("*/inventaire.json")):
            yield inv, f"banques/{inv.parent.name}/inventaire.json"


def local_de(nom):
    if nom.startswith("banques/"):
        # Un fichier pose a la racine de banques/ (zips_importes.json, de tools/importer_banque.py, qui le relit
        # lui-meme dans le bucket) n'appartient a aucune banque : il n'a pas de place ici.
        if nom.count("/") < 2:
            return None
        _, banque, reste = nom.split("/", 2)
        return BANQUES / banque / reste if reste == "inventaire.json" else None
    return ROOT / nom


def etat():
    c = b2()
    total, n, par = 0, 0, {}
    for f in c.liste():
        n += 1
        total += f["contentLength"]
        haut = f["fileName"].split("/")[0]
        par[haut] = par.get(haut, 0) + f["contentLength"]
    print(f"bucket {c.seau} : {n} fichier(s), {total / 1e9:.2f} Go")
    for k, v in sorted(par.items()):
        print(f"  {k}/ : {v / 1e9:.2f} Go")


def sauver():
    c = b2()
    distants = {}
    for prefixe in ("prive/", "resourcepack-prive/", "banques/"):
        distants.update({f["fileName"]: sha1_distant(f) for f in c.liste(prefixe)})
    fichiers = list(fichiers_prives())
    envoyes, deja = c.synchroniser(fichiers, distants)
    print(f"sauvegarde : {envoyes} fichier(s) envoye(s), {deja} deja a jour")
    # L'archive : le meme contenu d'un seul tenant, pour qu'un conteneur neuf se restaure en une minute. Son
    # manifeste (chaque chemin et son sha1) dit si elle a change.
    manifeste = hashlib.sha1("\n".join(f"{nom} {sha1_fichier(p)}" for p, nom in fichiers).encode()).hexdigest()
    actuelle = next((f for f in c.liste(INSTANTANE) if f["fileName"] == INSTANTANE), None)
    if actuelle and (actuelle.get("fileInfo") or {}).get("manifeste") == manifeste:
        print("archive : deja a jour")
        return
    with tempfile.TemporaryDirectory() as tmp:
        archive = Path(tmp) / "prive.tar"
        with tarfile.open(archive, "w") as t:
            for p, nom in fichiers:
                t.add(p, arcname=local_de(nom).relative_to(ROOT).as_posix())
        c.envoyer_fichier(archive, INSTANTANE, info={"manifeste": manifeste, "fichiers": str(len(fichiers))})
        print(f"archive : {INSTANTANE} envoyee ({archive.stat().st_size / 1e6:.0f} Mo, {len(fichiers)} fichiers)")
    try:
        retirees = c.anciennes_versions(INSTANTANE)
        if retirees:
            print(f"archive : {retirees} ancienne(s) version(s) effacee(s)")
    except Erreur as e:
        print(f"archive : anciennes versions gardees ({e})")


def restaurer(ecraser=False):
    c = b2()

    def a_faire():
        manque, diff = [], 0
        for prefixe in ("prive/", "resourcepack-prive/", "banques/"):
            for f in c.liste(prefixe):
                dest = local_de(f["fileName"])
                if dest is None:
                    continue
                if dest.exists():
                    if sha1_fichier(dest) == sha1_distant(f):
                        continue
                    if not ecraser:
                        diff += 1
                        continue
                manque.append((f["fileName"], dest))
        return manque, diff

    manque, differents = a_faire()
    if len(manque) > 200 and any(f["fileName"] == INSTANTANE for f in c.liste(INSTANTANE)):
        voulus = {d.relative_to(ROOT).as_posix() for _, d in manque}
        with tempfile.TemporaryDirectory() as tmp:
            archive = Path(tmp) / "prive.tar"
            c.recuperer_fichier(INSTANTANE, archive)
            with tarfile.open(archive) as t:
                membres = [m for m in t.getmembers() if m.isfile() and m.name in voulus]
                t.extractall(ROOT, members=membres, filter="data")
        print(f"archive : {len(membres)} fichier(s) sortis de {INSTANTANE}")
        manque, differents = a_faire()        # ce qui a change depuis l'archive vient fichier par fichier
    venus = c.recuperer_plusieurs(manque)
    print(f"restauration : {venus} fichier(s) recupere(s) un par un"
          + (f", {differents} different(s) laisse(s) tel(s) quel(s) (--ecraser pour les remplacer)" if differents else ""))


def cache(limite_go=None):
    fichiers = sorted((p for p in CACHE.rglob("*") if p.is_file()), key=lambda p: p.stat().st_mtime, reverse=True) \
        if CACHE.is_dir() else []
    total = sum(p.stat().st_size for p in fichiers)
    print(f"cache des banques : {len(fichiers)} fichier(s), {total / 1e9:.2f} Go")
    if limite_go is None:
        return
    garde, retires = 0, 0
    for p in fichiers:
        if garde + p.stat().st_size <= limite_go * 1e9:
            garde += p.stat().st_size
        else:
            p.unlink()
            retires += 1
    print(f"  {retires} fichier(s) retire(s), {garde / 1e9:.2f} Go gardes")


def main(args):
    if not args:
        print(__doc__)
        return 1
    cmd, reste = args[0], args[1:]
    if cmd == "etat":
        etat()
    elif cmd == "liste":
        for f in b2().liste(reste[0] if reste else ""):
            print(f"{f['contentLength'] / 1e6:10.1f} Mo  {f['fileName']}")
    elif cmd == "envoyer" and len(reste) == 2:
        c = b2()
        distants = {f["fileName"]: sha1_distant(f) for f in c.liste(reste[1])}
        envoyes, deja = c.synchroniser(paires_locales(reste[0], reste[1]), distants)
        print(f"{envoyes} fichier(s) envoye(s), {deja} deja la")
    elif cmd == "recuperer" and len(reste) == 2:
        c = b2()
        noms = [f["fileName"] for f in c.liste(reste[0])]
        if reste[0] in noms:
            c.recuperer_fichier(reste[0], reste[1])
            print(f"recupere : {reste[1]}")
        else:
            base = reste[0].rstrip("/") + "/"
            for nom in (n for n in noms if n.startswith(base)):
                c.recuperer_fichier(nom, Path(reste[1]) / nom[len(base):])
            print(f"{sum(n.startswith(base) for n in noms)} fichier(s) recupere(s) dans {reste[1]}")
    elif cmd == "sauver":
        sauver()
    elif cmd == "restaurer":
        restaurer("--ecraser" in reste)
    elif cmd == "cache":
        cache(float(reste[0]) if reste else None)
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main(sys.argv[1:]))
    except Erreur as e:
        sys.exit(f"erreur : {e}")
