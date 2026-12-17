# Casino, lot C3 : bille synchronisée (115) et modèles Blender (116)

**Cahier** : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md`. **Base** : `origin/main` 7f50b331.
**Réussite** : la bille tombe sur le numéro tiré, et tous les joueurs voient le même lancer (deux vrais clients).

## Conception

- Le serveur tire le numéro à la fermeture des mises (C2), puis une graine. Il envoie numéro, graine, âge, durée de la
  roue et temps d'affichage (`RouletteSpinPacket`, protocole 41) aux joueurs à moins de 64 blocs, rappelés chaque seconde.
- Chaque jeu calcule le même mouvement (`RouletteWheel`, fonction pure de numéro, graine, durée et âge) : la roue tourne
  et ralentit, la bille court à l'envers, touche un ou deux déflecteurs et finit sur la case tirée.
- La phase de résultat dure `spinSeconds` (12 s) puis `resultSeconds` (6 s) ; le paiement vient ensuite.
- Le tapis ne montre le numéro qu'une fois la bille posée ; le serveur ne l'envoie pas avant.
- Le lancer (départ, graine, durée) est sauvegardé avec la table.
- Modèles : table fixe, roue et bille en OBJ, générés par `tools/casino/roulette_blender.py` (Blender en arrière-plan),
  texture unique `tools/casino/roulette_texture.py`. La roue est à gauche du joueur, le tapis de mise à droite.

## Étapes

1. Mouvement pur et essais JUnit.
2. Paquet, envoi aux proches, durée de phase, tapis muet pendant le roulé, sauvegarde.
3. Modèles et texture, rendu client (bloc-entité, numéro affiché).
4. GameTests, E2E casino, banc `duo-casino` (mêmes âges, même point de vue chez les deux clients).
5. Wiki, traçabilité, bilan, relecture indépendante.
