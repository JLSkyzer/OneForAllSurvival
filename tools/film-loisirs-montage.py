"""Montage du film « tabac, alcool et drogues » (mode de banc duo-film-loisirs, voir FilmLoisirs).

Usage : python film-loisirs-montage.py <dossier a> <dossier b> <sortie.mp4> [--ffmpeg chemin]
Chaque dossier contient les images f00001.jpg... et plans.csv (premiere image ; nom du plan ; nom) d'un client.
Les cartons et les titres sont dessines ici : on les change sans refilmer. Ecrit aussi <sortie>.sequences.txt.
"""
import os
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

L, H, IPS = 1280, 720, 30
OR, CLAIR = (224, 154, 43), (242, 194, 107)

# ("carton", surtitre, titre, sous-titre) ou (client, plan, titre a l'ecran, legende[, secondes max])
MONTAGE = [
    ("carton", "LOST ISLAND", "Tabac, alcool et drogues", "La chicha, puis tout le reste"),
    ("carton", "PREMIÈRE PARTIE", "La chicha", "Un, deux ou quatre tuyaux"),
    ("a", "modeles-travelling", "Trois modèles", "1, 2 et 4 tuyaux"),
    ("a", "modeles-ensemble", "Trois modèles", "1, 2 et 4 tuyaux"),
    ("a", "couleurs", "Les couleurs", "Un colorant sur la chicha teint le verre et le tuyau"),
    ("a", "pose-pov", "La pose", "Un clic pour la poser"),
    ("a", "tabac-pov", "Le tabac", "Deux doses de tabac à chicha"),
    ("a", "charbon-pov", "Le charbon", "Un charbon de bois l'allume"),
    ("a", "braise", "Allumée", "La braise est rouge"),
    ("a", "prise-large", "Les tuyaux", "Chacun prend le sien"),
    ("a", "bouffee-a", "La bouffée", "Clic maintenu pour aspirer, relâché pour souffler"),
    ("a", "bouffee-b", "Chacun son tour", ""),
    ("a", "braise-aspiration", "La braise", "Elle s'avive quand on aspire"),
    ("a", "deux-nuages", "À deux", ""),
    ("a", "visage-a", "De près", ""),
    ("b", "pov-b-voit-a", "Vu par le second joueur", "Il regarde son ami souffler"),
    ("a", "pov-a-voit-b", "Et dans l'autre sens", "Vu par le premier joueur"),
    ("a", "grande-nuit", "La grande, quatre tuyaux", "Le soir, sur la terrasse"),
    ("carton", "DEUXIÈME PARTIE", "Cultiver et préparer", "Plantes, séchage, roulage"),
    ("a", "plantes-sauvages", "Les plantes sauvages", "Tabac, herbe-songe, caféier, champignon des ruines"),
    ("a", "cultures", "Les cultures", "Trois plantes, quatre stades"),
    ("a", "recolte-pov", "La récolte", "Des feuilles et des graines"),
    ("a", "sechoir-pov", "Le séchage", "Les feuilles fraîches vont au séchoir"),
    ("a", "sechoir-marche", "Le séchage", ""),
    ("a", "sechoir-fini", "Le séchage", "Trente secondes plus tard : une feuille séchée"),
    ("a", "rouler-cigarette", "La cigarette", "Tabac séché et papier"),
    ("a", "rouler-cigare", "Le cigare", "Trois feuilles séchées"),
    ("a", "tabac-a-chicha", "Le tabac à chicha", "Tabac séché et sucre"),
    ("carton", "TROISIÈME PARTIE", "Fumer", "Cigarette, cigare, pipe, roulé"),
    ("a", "fumer-cigarette", "La cigarette", "Allumée au briquet"),
    ("a", "fumer-cigare", "Le cigare", ""),
    ("a", "fumer-pipe", "La pipe", "Chargée de tabac séché"),
    ("a", "roule", "Le roulé d'herbe-songe", ""),
    ("a", "gateau-pov", "Le gâteau", "Ou en cuisine"),
    ("a", "songe-pov", "L'herbe-songe", "Les couleurs ondulent, les sons s'étouffent"),
    ("carton", "QUATRIÈME PARTIE", "Alcool et labo", "Tonneau, alambic, laboratoire clandestin"),
    ("a", "tonneau-pov", "Le tonneau", "Bière, cidre, vin, moût de canne"),
    ("a", "alambic-pov", "L'alambic", "Deux moûts de canne donnent du rhum"),
    ("a", "alambic", "L'alambic", "Il lui faut un feu dessous"),
    ("a", "labo-pov", "Le laboratoire clandestin", "Champignons séchés, poudre et sucre"),
    ("a", "labo-fumee", "Le laboratoire au travail", "Une fumée verte"),
    ("a", "labo-de-loin", "Visible de loin", "C'est le risque du chimiste"),
    ("carton", "CINQUIÈME PARTIE", "Les effets", "Ivresse, poussière d'épave, dépistage"),
    ("a", "boire", "Boire", "Un verre à la fois"),
    ("a", "ivresse-2", "Ivresse, palier 2", "La vue se trouble"),
    ("a", "ivresse-3", "Ivresse, palier 3", "La marche dévie"),
    ("a", "ivresse-4", "Ivresse, palier 4", ""),
    ("b", "pov-b-voit-a-tituber", "Et les autres le voient", "Un joueur ivre tangue"),
    ("a", "malaise", "Le verre de trop", "Malaise : écran noir", 6.0),
    ("a", "poussiere-pov", "La poussière d'épave", "D'abord la montée"),
    ("a", "descente-pov", "La descente", "Tout s'assombrit, on ralentit"),
    ("a", "depistage", "Le dépistage", "Le policier sort son éthylotest"),
    ("b", "depistage-demande", "Le dépistage", "Le joueur accepte ou refuse dans le tchat"),
    ("a", "proces-verbal", "Le procès-verbal", "Joint au casier"),
    ("b", "charbon-pov", "Le charbon actif", "Le médecin dégrise d'un geste"),
    ("a", "final", "Lost Island", "Tabac, alcool et drogues"),
]


def police(nom, taille):
    return ImageFont.truetype(os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", nom), taille)


def plans(dossier):
    lignes = []
    with open(os.path.join(dossier, "plans.csv"), encoding="utf-8") as f:
        for ligne in f:
            debut, nom = ligne.strip().split(";")[:2]
            lignes.append((nom, int(debut)))
    total = len([n for n in os.listdir(dossier) if n.endswith(".jpg")])
    bornes = {}
    for i, (nom, debut) in enumerate(lignes):
        fin = lignes[i + 1][1] if i + 1 < len(lignes) else total + 1
        bornes[nom] = (debut, fin)
    return bornes


def carton(surtitre, titre, sous):
    img = Image.new("RGB", (L, H))
    d = ImageDraw.Draw(img)
    for y in range(H):
        k = y / H
        d.line([(0, y), (L, y)], fill=(int(10 + 12 * k), int(16 + 14 * k), int(24 + 16 * k)))
    d.text((L / 2, 285), surtitre, font=police("segoeuib.ttf", 24), fill=OR, anchor="mm")
    d.text((L / 2, 350), titre, font=police("segoeuib.ttf", 58), fill=CLAIR, anchor="mm")
    d.rectangle([L / 2 - 130, 398, L / 2 + 130, 402], fill=OR)
    d.text((L / 2, 446), sous, font=police("segoeui.ttf", 26), fill=(230, 234, 240), anchor="mm")
    return img


def bandeau(titre, legende):
    """Titre en haut a gauche : la barre d'action et la main restent libres."""
    calque = Image.new("RGBA", (L, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(calque)
    ft, fl = police("segoeuib.ttf", 28), police("segoeui.ttf", 20)
    largeur = max(d.textlength(titre, font=ft), d.textlength(legende, font=fl) if legende else 0)
    hauteur = 76 if legende else 50
    d.rounded_rectangle([28, 24, 28 + largeur + 44, 24 + hauteur], radius=8, fill=(8, 12, 18, 185))
    d.rectangle([40, 34, 45, 24 + hauteur - 10], fill=OR + (255,))
    d.text((56, 30), titre, font=ft, fill=CLAIR + (255,))
    if legende:
        d.text((56, 66), legende, font=fl, fill=(255, 255, 255, 255))
    return calque


def main():
    a, b, sortie = sys.argv[1:4]
    ffmpeg = sys.argv[sys.argv.index("--ffmpeg") + 1] if "--ffmpeg" in sys.argv else "ffmpeg"
    dossiers = {"a": a, "b": b}
    bornes = {k: plans(v) for k, v in dossiers.items()}
    enc = subprocess.Popen(
        [ffmpeg, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{L}x{H}",
         "-r", str(IPS), "-i", "-", "-c:v", "libx264", "-preset", "medium", "-crf", "21",
         "-pix_fmt", "yuv420p", "-movflags", "+faststart", sortie], stdin=subprocess.PIPE)
    ecrites = 0
    sequences = []

    def horodatage(n):
        return f"{n // IPS // 60}:{n // IPS % 60:02d}"

    precedent = None
    for seg in MONTAGE:
        debut_film = ecrites
        if seg[0] == "carton":
            img = carton(*seg[1:])
            noir = Image.new("RGB", (L, H))
            n = int(2.2 * IPS)
            for i in range(n):
                k = min(1.0, i / 8, (n - 1 - i) / 8)
                enc.stdin.write(Image.blend(noir, img, max(0.0, k)).tobytes())
                ecrites += 1
            sequences.append(f"{horodatage(debut_film)}  [carton] {seg[2]}")
            precedent = None
            continue
        client, plan, titre, legende = seg[:4]
        if plan not in bornes[client]:
            print(f"PLAN ABSENT : {client} {plan}")
            continue
        debut, fin = bornes[client][plan]
        # Les dernières images d'un plan peuvent déjà montrer la scène suivante (le serveur déplace les joueurs).
        fin = max(debut + 1, fin - 3)
        if len(seg) > 4:
            fin = min(fin, debut + int(seg[4] * IPS))
        calque = bandeau(titre, legende)
        # Le meme titre sur deux plans qui se suivent ne reapparait pas en fondu.
        deja = precedent == (titre, legende)
        precedent = (titre, legende)
        for i, k in enumerate(range(debut, fin)):
            img = Image.open(os.path.join(dossiers[client], f"f{k:05d}.jpg")).convert("RGB")
            alpha = 1.0 if deja else min(1.0, i / 10)
            if alpha < 1.0:
                c = calque.copy()
                c.putalpha(c.getchannel("A").point(lambda v: int(v * alpha)))
            else:
                c = calque
            img.paste(c, (0, 0), c)
            enc.stdin.write(img.tobytes())
            ecrites += 1
        sequences.append(f"{horodatage(debut_film)}  {titre} ({plan}, {(fin - debut) / IPS:.1f} s)")
    enc.stdin.close()
    enc.wait()
    with open(sortie + ".sequences.txt", "w", encoding="utf-8") as f:
        f.write("\n".join(sequences) + f"\nDurée : {horodatage(ecrites)} ({ecrites} images)\n")
    print(f"{ecrites} images, {ecrites / IPS:.1f} s, code ffmpeg {enc.returncode}")


if __name__ == "__main__":
    main()
