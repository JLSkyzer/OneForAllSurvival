#!/usr/bin/env python3
"""Importe les documents de lore de Killian dans le mod.

Lit D:\\LostIsland\\lore (ou le dossier donne en argument), copie octet pour octet chaque page retenue vers
src/main/resources/assets/oneforallsurvival/html/lore/<categorie>/<id en minuscules>.html et ecrit
documents.json (le manifeste). Le HTML de Killian n'est jamais modifie.

Regles (plan docs/superpowers/plans/2026-11-15-documents-de-lore.md, tache 1) :
- seuls 05_MATHIS_DELCOURT -> mathis_delcourt et 06_ENREGISTREMENTS -> enregistrements sont lus ; lore.zip,
  les PDF et tout autre dossier sont ignores ;
- l'identifiant est la reference au debut de <title> (COM-002 pour le fichier "-COM-002.html") ;
- forme et type par defaut : mathis_delcourt, feuille de classe "diary" -> NOTEBOOK/HTML, autres classes
  (fieldreport, report, agreement) -> FOLDER/HTML ; enregistrements (AUD, COM) -> CASSETTE/AUDIO ;
- le script echoue si le nombre de documents differe de ATTENDU.

Usage : python tools/import_lore.py [dossier_source]
"""
import html
import json
import re
import shutil
import sys
from pathlib import Path

# Nombre de documents du dossier relu le 2026-12-19 ; a mettre a jour avec le dossier de Killian.
ATTENDU = 22

SOURCE_PAR_DEFAUT = Path(r"D:\LostIsland\lore")
DEPOT = Path(__file__).resolve().parent.parent
HTML_DIR = DEPOT / "src/main/resources/assets/oneforallsurvival/html"
LORE_DIR = HTML_DIR / "lore"

SOUS_DOSSIERS = {
    "05_MATHIS_DELCOURT": "mathis_delcourt",
    "06_ENREGISTREMENTS": "enregistrements",
}

TITRE = re.compile(r"<title>(.*?)</title>", re.S | re.I)
REFERENCE = re.compile(r"^([A-Z]+-\d+)\b")
CLASSE_FEUILLE = re.compile(r'class="sheet\s+([a-z]+)')


def lire(fichier: Path) -> str:
    return fichier.read_bytes().decode("utf-8")


def document(fichier: Path, categorie: str) -> dict:
    texte = lire(fichier)
    m = TITRE.search(texte)
    if not m:
        raise SystemExit(f"pas de <title> : {fichier}")
    titre = html.unescape(m.group(1)).strip()
    r = REFERENCE.match(titre)
    if not r:
        raise SystemExit(f"titre sans reference ({titre!r}) : {fichier}")
    ident = r.group(1)
    if categorie == "enregistrements":
        forme, genre = "CASSETTE", "AUDIO"
    else:
        c = CLASSE_FEUILLE.search(texte)
        if not c:
            raise SystemExit(f"classe de feuille introuvable : {fichier}")
        forme, genre = ("NOTEBOOK" if c.group(1) == "diary" else "FOLDER"), "HTML"
    return {
        "id": ident,
        "title": titre,
        "category": categorie,
        "path": f"lore/{categorie}/{ident.lower()}.html",
        "shape": forme,
        "kind": genre,
        "_source": fichier,
    }


def main() -> None:
    source = Path(sys.argv[1]) if len(sys.argv) > 1 else SOURCE_PAR_DEFAUT
    documents = []
    for dossier, categorie in SOUS_DOSSIERS.items():
        d = source / dossier
        if not d.is_dir():
            raise SystemExit(f"dossier source absent : {d}")
        for fichier in sorted(d.glob("*.html"), key=lambda f: f.name.lstrip("-").lower()):
            documents.append(document(fichier, categorie))
    ids = [d["id"] for d in documents]
    if len(set(ids)) != len(ids):
        raise SystemExit(f"identifiants en double : {ids}")
    if len(documents) != ATTENDU:
        raise SystemExit(f"{len(documents)} documents trouves, {ATTENDU} attendus (mettre ATTENDU a jour ?)")

    # Pages copiees a l'octet ; les anciennes copies que le dossier n'a plus sont retirees.
    for categorie in SOUS_DOSSIERS.values():
        for ancien in (LORE_DIR / categorie).glob("*.html"):
            ancien.unlink()
    for d in documents:
        cible = HTML_DIR / d["path"]
        cible.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(d.pop("_source"), cible)
    manifeste = json.dumps(documents, ensure_ascii=False, indent=2) + "\n"
    (LORE_DIR / "documents.json").write_bytes(manifeste.encode("utf-8"))
    print(f"{len(documents)} documents")


if __name__ == "__main__":
    main()
