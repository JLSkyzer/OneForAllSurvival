# Étude : téléphone à 60 images par seconde (01/12/2026)

Point de départ : mesure du 01/12 ([essai-30-11.md](essai-30-11.md)) : MCEF 2.1.6 peint au plus 30 images/s ; la page
et le jeu ne sont pas en cause.

## Ce qui a été lu (GitHub, 01/12/2026, pages seulement, pas le code natif)

- MCEF, issue 106 (« Add support to CefBrowserSettings to unlimit the Browser frameRate », ouverte) : le mainteneur
  annonce en 10/2024 que `CefBrowserSettings` sera exposé dans une prochaine mise à jour de leur java-cef. Rien de
  fusionné trouvé. Issue 112 (« 30FPS Framerate cap », ouverte) : même constat.
- Aucune release de MCEF pour Forge 1.20.1 mentionnée par le dépôt principal (branche par défaut 1.21.4, Fabric et
  NeoForge). Pas de version annoncée avec un réglage de cadence.
- CEF lui-même sait aller à 60 (`windowless_frame_rate`, 1 à 60, défaut 30) : c'est JCEF livré qui ne le passe pas.

## Voies

| Voie | Effort estimé | Risque | Remarque |
|---|---|---|---|
| A. Attendre / suivre MCEF | nul | aucun | Rien d'annoncé pour 1.20.1 ; pas de date. |
| B. Recompiler java-cef (CinemaMod, branche 6533) avec `windowless_frame_rate = 60`, l'embarquer et le faire charger par le mod à la place de celle de MCEF | élevé : chaîne de build native Windows/Linux/macOS (CEF, CMake, JDK), plusieurs jours, binaires à héberger | élevé : crash natif possible, trois plateformes à tester, mise à jour de Chromium à suivre, téléchargements hors Gradle (accord requis) | Seule voie qui garde le téléphone en HTML. Non prouvé que 60 passe ensuite (la peinture reste limitée par le processus de rendu). |
| C. Dessiner le téléphone en Java (sans navigateur) | très élevé : `phone.js` 4 010 lignes + `phone.css` 1 907 + `index.html` 543 à réécrire en écrans Minecraft | moyen : régressions fonctionnelles, wiki et captures à refaire | 60 images/s garantis (cadence du jeu). Perd le navigateur intégré du téléphone (le web du jeu passe par MCEF, hors téléphone). |
| D. Alléger côté page (animations en transformations, moins de repeints) | faible | faible | N'élève pas le plafond ; rend les 30 images plus régulières. À mesurer avant de promettre. |

## Recommandation

Faire D (peu coûteux, bénéfice limité mais réel), laisser A en veille, ne lancer B ou C que sur accord explicite :
les deux sont des chantiers de plusieurs jours et B demande des téléchargements hors Gradle.
