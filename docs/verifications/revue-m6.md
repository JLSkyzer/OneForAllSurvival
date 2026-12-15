# Revue critique du lot M6 (lit et pharmacie) : tâche 12, 13/12/2026

Méthode : les images des essais de la salle et de la pharmacie regardées une par une aux deux tailles (1280x720 et
320x240, français et anglais), puis le parcours complet rejoué à un vrai client (`SejourVisuels`), à deux vrais clients
(`duo-sejour`) et sur serveur dédié avec le pack (`E2ePharmacie`). Chaque défaut corrigé a son essai.

## Défauts trouvés et corrigés

| Défaut | Ce qui se passait | Correction | Essai |
|---|---|---|---|
| Voyants en cubes flottants | Les voyants de la salle étaient de petits cubes suspendus à côté des perches et des moniteurs | Des LED sur la façade de chaque appareil (verte en marche, rouge sans courant), une LED bleue sur la pompe qui perfuse, un tracé cardiaque sur l'écran du moniteur quand un patient est branché | `StationLightsTest` (6), `SejourVisuels` |
| Aucune pilule à choisir (bloquant) | Sur serveur dédié, la machine à gélules affichait « Aucune substance » avec sa substance : les flèches restaient grises, la chaîne ne pouvait pas finir. La famille des pilules envoyée au client ne servait qu'aux infobulles | La liste reçue alimente `PillFamilies` chez le client | `laListeRecueDitAuClientLaFamilleDeChaquePilule`, banc `duo-sejour` |
| Pilule produite sans nom | La substance partie, la machine à gélules disait « Aucune substance » à côté des pilules terminées | La machine nomme la pilule du lot | `uneSubstanceDonneHuitPilulesChoisies`, images |
| Vue du milieu du lit | En première personne le patient regardait depuis le milieu du lit, pas depuis l'oreiller | La caméra part de l'oreiller (arrêtée par les murs) | `laVueDuPatientPartDeLOreiller`, `SejourVisuels` (caméra à 0,85 bloc vers la tête) |
| Composition coupée | L'infobulle des compositions coupait « Sel ×1 » et laissait « ×1 » seul sur une ligne | La ligne ne se coupe qu'entre deux ingrédients | `lesCompositionsNeSeCoupentQuEntreDeuxIngredients` |
| Statut ambigu | « Pilules et flacon vide » se lisait « les pilules et le flacon sont vides » | « Posez pilules et flacon » | images |
| Versement muet | Verser un flacon ne disait rien | « Pilules versées : 16 × Paracétamol. » | `SejourVisuels` |
| Comment se relever | « Vous vous reposez » remplaçait aussitôt « Accroupissez-vous pour vous relever » | Le message du repos le dit aussi | `leMessageDuReposDitCommentSeRelever` |
| Au lit, ni repas ni médicament | Le patient allongé ne pouvait ni manger, ni boire, ni avaler une pilule : il devait se lever pour se soigner | Au lit (pas sur la table d'opération, pas sous anesthésie) on mange, on boit, on avale ses pilules ; tout autre geste reste refusé | `auLitOnMangeEtOnAvaleSesPilules`, banc `duo-sejour` |
| Manger en regardant son lit | Un appareil visé (le lit, le moniteur) prenait le clic : au lit, on n'avalait rien sans viser le vide | Le clic avec de la nourriture, d'un joueur allongé, n'est pas pour l'appareil | `auLitOnMangeEtOnAvaleSesPilules` |
| Objets sans mode d'emploi | La préparation, la substance et le flacon vide ne disaient pas où aller ensuite | Une ligne d'infobulle : « Suite : isolateur de préparation », « Suite : machine à gélules », « Se remplit à l'embouteilleuse » | `lesIntermediairesDisentOuIlsVont` |

## Choix qui peuvent être contestés (Killian)

- **Manger et avaler au lit** : la règle « allongé, aucun geste » venait de la table d'opération (M5) et s'appliquait au
  lit ; le cahier ne la demande pas pour le repos. Pour revenir en arrière : `LyingService.mayConsume`.

## Vérifié sans défaut

- Le bip du moniteur : son émis par le serveur et reçu par le client (3 à 4 bips en 3,5 s), plus rien sans courant.
- Les écrans à 320 x 240, français et anglais : aucun texte coupé ; chat plein : HUD de santé et icônes lisibles.
- Recevoir une pilule au lit : jetée de deux blocs par un autre joueur, le patient la ramasse (`duo-sejour`,
  `lePatientAliteRamasseCeQuOnLuiJette`).
