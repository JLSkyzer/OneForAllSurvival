# Vérification des documents de lore (tâches 2 et 3 du plan, révisées le 2026-12-19)

Relevés du 2026-12-19, sur `main`. Plan : [`2026-11-15-documents-de-lore.md`](../superpowers/plans/2026-11-15-documents-de-lore.md).

## Ce qui est livré

- Un bloc et un objet par document (`lore_mat_001` à `lore_com_004`, 22), chacun avec son modèle 3D et sa texture
  (identifiant lisible écrit en police pixel), générés par `python tools/gen_models_lore.py` (relançable : un document
  ajouté au manifeste crée son bloc, son objet, son modèle et ses lignes de langue).
- Clic droit sur le bloc posé : ouvre la page. Objet en main : clic droit dans le vide ou sur un bloc non utilisable =
  lire sans poser ; accroupi + clic droit sur une surface = poser. Onglet créatif « Lore » : les 22, à tout joueur en
  créatif (plus de condition de droits), nom « MAT-001 — titre ».
- `LoreNetwork.openDocument` envoie `ID_LORE_OPEN` (149, protocole « 45 ») ; `LoreClient.open` ouvre `LoreWebScreen`
  (plein écran, molette, Échap) ou, en dernier recours, la page dans le navigateur du système
  (`<dossier du jeu>/lostisland-lecture/<id>.html`, avis une seule fois par session).

## Preuves lues

Voir le compte rendu de la session pour les chemins des journaux ; essai réel `LoreShots` (`-PloreShots=<dossier>`,
devcontent) : monde plat créatif, joueur **sans droits d'opérateur**, 22 documents posés, vrais clics (touche « utiliser »).

| Essai | Résultat lu au journal |
|---|---|
| Client avec MCEF (`-PwithPack -PwithMcef`) | « TOUT PASSE, 42 image(s) » : onglet à 22 documents ; clic droit sur MAT-001, AUD-001, COM-001 (blocs), AUD-003 (objet, dans le vide), COM-001 (objet, sur l'herbe, rien posé) : page affichée, molette, Échap ferme ; accroupi + clic : un bloc posé, aucun écran |
| Client sans MCEF (`-PwithPack`) | « TOUT PASSE, 38 image(s) » : les cinq ouvertures écrivent `lostisland-lecture/<id>.html` ; un seul avis `message.oneforallsurvival.lore.fallback` dans le chat |

## Non vérifié

- Affichage du navigateur du système lui-même (le navigateur s'ouvre bien, la capture du jeu ne le voit pas).
- Joueur neuf sans Chromium (téléchargement par MCEF au premier lancement), antivirus, Mac à puce Apple.
- Barre de défilement native de Chromium : sombre sur une page claire (non forcée en thème clair).
- Serveur dédié et multijoueur (un seul joueur simulé en GameTest, un seul client réel).
