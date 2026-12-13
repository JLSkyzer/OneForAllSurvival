# Revue critique du lot M5 (médecin) : tâche 12, 13/12/2026

Méthode : les images déjà prises au fil du lot regardées une par une aux deux tailles (1280x720 et 320x240), puis
reprises après correction ; relecture du code sur les six points du « Review Focus » du plan, doublée d'une relecture en
lecture seule par un autre agent. Chaque défaut corrigé a son essai, vu rouge avant.

## Défauts trouvés et corrigés

| Défaut | Ce qui se passait | Correction | Essai |
|---|---|---|---|
| Un clic, deux gestes | Un clic droit sur le patient ou sur la table arrive au serveur deux fois : le bon instrument était jugé, puis rejugé « mauvais » aussitôt (patient blessé, opération marquée sale) | Le même objet présenté dans les 6 ticks ne compte qu'une fois (bouton tenu compris) | `unClicDeSourisNePresenteLInstrumentQuUneFois` |
| Contenu doublé | Coffret qui lâche une station, menu resté ouvert : le contenu tombait ET restait prenable dans le menu | Cases vidées à la chute, menu fermé | `unCoffretPlusProcheReprendLaStationEtSonContenu` |
| Contenu jeté au sol | Une station reprise par un coffret plus proche rendait ses poches au monde | Le contenu passe au nouveau coffret ; il ne tombe que si le bloc ou le dernier coffret disparaît | même essai |
| Centrifugeuse gratuite | Un coffret qui ne pouvait payer que sa veille faisait avancer le traitement un tick sur deux | La charge est déclarée même sans courant | `laCentrifugeuseNAvancePasAvecLaSeuleVeille` |
| Cliché qui se retourne | Après rechargement, le cliché posé au négatoscope regardait toujours au sud | Le côté est enregistré | `leClicheGardeSonCoteApresRechargement` |
| Cliché qui trahit | Le cliché portait le nom de compte, pas le surnom RP | Nom du Tab (vide sous cagoule) | `leClichePorteLeSurnom` |
| Instrument « stérile » sans cycle | Un instrument sale ajouté en fin de cycle en sortait propre | Le cycle repart à zéro | `unInstrumentAjouteEnCoursDeCycleRelanceLeCycle` |
| Stérilisé à l'établi | Le scalpel d'Hospitals s'use (32) : deux scalpels usés et sales combinés dans la grille en donnaient un neuf, donc stérile | Pas de réparation à l'établi dès qu'un instrument est sale (mixin) | `uneReparationALEtabliNeSterilisePas` |
| Endormi sans fin | Un médecin resté à côté sans rien faire gardait son patient endormi indéfiniment | Réveil après 300 s sans geste (`operationIdleSeconds`) | `unPatientEndormiSansGesteFinitParSeReveiller` |
| Allongé fantôme | Un joueur relevé hors de vue restait dessiné couché chez ceux qui l'avaient perdu de vue | La marque « debout » est envoyée au début du suivi | `quiSuitUnJoueurDeboutApprendQuIlNEstPasAllonge` |
| Nom en bannière | Le nom d'un joueur allongé tournait avec le corps : bannière de travers, vue sur les images du lot | La pile de dessin est rendue avant le nom | images reprises |
| Tête qui tourne endormi | La tête du patient suivait sa souris | Tête fixe tant qu'il est couché | images reprises |
| Gestes muets | S'allonger, se relever, poser et reprendre le cliché, proposer l'opération, anesthésie, mauvais geste, réussite, autoclave, centrifugeuse, coupure du coffret : aucun son | Sons du jeu de base sur chacun | `RevueM5SonsGameTests` (6) |
| Titres en anglais | « Centrifuge », « Purifier », « Refridgerated Centrifuge » en titre d'écran et au survol | Noms français des huit appareils | `StationNamesTest` |
| Voyant mal placé | Le cube de couleur flottait à l'intérieur du dessus des appareils et cachait la plaque | Poussé dans l'angle arrière | images reprises |
| Autoclave : essais qui fuient | `AutoclaveGameTests` sans `@AfterBatch` (joueur d'essai et rôle restaient en cas d'échec) | `@AfterBatch` | les essais du lot |
| Serveur du banc orphelin | `deux-clients.ps1` : serveur jamais prêt, verrou rendu mais JVM restée lancée | Les JVM de serveur de CE banc sont arrêtées | `tools/minecraft/essai-banc-processus.ps1` (rouge vu, puis vert) |

## Review Focus

1. **Un bloc qui marche sans courant.** Deux cas trouvés et corrigés : la centrifugeuse sur la seule veille, et
   (indirectement) le coffret repris. Le reste tient : écran refusé sans courant, radiographie refusée et annulée,
   opération suspendue, rayon de 8, coffret cassé, recouvrement de deux coffrets.
2. **Du contenu perdu.** Corrigé : la station qui change de coffret, et son menu ouvert. Bloc cassé, explosion, piston,
   déchargement et déconnexion tiennent (essais des tâches 2 et 9).
3. **Un joueur coincé.** Corrigé : l'endormissement sans fin avec un médecin présent. Accroupi libère hors anesthésie,
   médecin parti ou sans rôle et courant coupé longtemps réveillent, la mort et la déconnexion restent ouvertes.
4. **Un citoyen qui fait un geste de médecin.** Rien trouvé, paquets forgés compris.
5. **Un cliché ou un instrument qui ment.** Corrigés : le nom du cliché, son côté, l'instrument ajouté en cours de cycle.
   Les marques cachées viennent des fractures réelles ; sale et stérile ne s'empilent pas.
6. **L'ordre des instruments.** Corrigé : le double geste d'un seul clic, qui faussait l'ordre à chaque étape.

## Choix faits seul (à confirmer si besoin)

- `operationIdleSeconds` = 300 s : le cahier interdit une situation « sans aucune issue » ; le temps sans courant n'est pas
  compté (il a son propre délai).
- Une station reprise par un autre coffret garde son contenu (le plan, choix C6, disait seulement « un autre reprend »).
- Un instrument ajouté en cours de cycle relance le cycle, plutôt que de verrouiller les cases.
- Sons du jeu de base uniquement : aucun fichier son ajouté.

## Vérifications de fin

| Preuve | Résultat |
|---|---|
| Essais neufs avant correction (`13-010100`) | 14 sur 14 rouges, rien d'autre |
| Essai de l'établi avant correction (`13-015559`) | 1 rouge : « un sale et un propre ne se combinent pas » |
| GameTests sans le pack, puis avec (`13-021513`, `13-022513`) | 2 059 sur 2 059 les deux fois |
| S'allonger à un client (`13-032500`, `run/frames-revue-m5-allonge`) | 14 images, 0 échec. Au premier passage, 7 échecs : le parcours cliquait la table avec un objet en main, refusé depuis la tâche 9 ; le parcours vide désormais la main |
| Salle d'hôpital à un client (`13-025444`, `run/frames-revue-m5-hopital`) | 16 images ; opération complète jouée de vrais clics : « étape 2/5 » après deux instruments, réussite |
| Banc à deux clients `duo-hopital` (`13-024047`) | arrêté par sa garde mémoire à l'avant-dernière étape (690 Mo libres, une autre session tournait) ; 5 images du patient et 6 du médecin, jusqu'à la coupure de courant comprise ; le réveil et la réussite à deux ne sont pas rejoués |

## Ce qui reste, sans correction

- Barre d'action sous le chat plein (« Étape 1/5 faite ») : comportement du jeu de base ; la fiche redit tout.
- Les seringues d'Hospitals se lisent comme un « ! » en petit : texture d'Hospitals, non modifiée.
- Les sons sont prouvés envoyés (paquets reçus par un témoin), jamais entendus.
- Le voyant d'un appareil dont la forme est un bloc plein (négatoscope) flotte au-dessus de la plaque, dans l'angle.
- Aucun élément de HUD nouveau au lot M5 : l'épreuve « chat plein et 20 repères » ne porte que sur les écrans
  d'opération, vérifiés chat plein.

## Inventaire sous anesthésie (question de la revue, tranchée le 13/12)

La revue avait vu que le patient endormi pouvait encore ouvrir son inventaire (touche E) et y ranger ou jeter des objets ;
le cahier n'en dit rien. Killian absent, la recommandation est appliquée : **l'inventaire est fermé tant qu'il dort**.

- Client : ni inventaire, ni écran de conteneur, ni écran du mod (un écran déjà ouvert se referme) ; les touches
  d'inventaire, de jet et d'échange de mains sont avalées. Chat, pause et options restent.
- Serveur : clics d'inventaire et de conteneur, jet et échange de mains refusés ; conteneur ouvert refermé au tic suivant.
- Allongé mais éveillé, l'inventaire reste libre. Le joueur « à terre » n'est pas changé (il ne ferme pas l'inventaire).

Essais : GameTests `AnesthesieGestesGameTests` (3, vrais paquets du client), vus rouges la garde serveur neutralisée
(3 sur 3 : « la touche ne jette rien, reste 3 », « rien ne se prend, curseur 5 diamond », « le coffre est refermé ») ;
JUnit `LyingRulesTest` (règle d'écran) rouge sur souche (1 sur 7) puis vert.

## Wiki (tâche 13)

Les fiches M5 sont encore en « Prévu » ; à reprendre avec : réveil après 300 s sans geste, cycle d'autoclave relancé,
contenu qui suit d'un coffret à l'autre, sons, noms français des appareils,
inventaire fermé sous anesthésie.
