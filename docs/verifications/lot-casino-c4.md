# Vérification du lot C4 du casino : le blackjack (fonction 118)

Date : 16/12/2026. Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c4.md`. Traçabilité : `docs/verifications/lot-casino-c4-tracabilite.md`.
Protocole réseau 36 vers 37 (paquets 134 et 135), poussé avec le premier commit ; C6 et C7 ont pris 38 et 39 ensuite.
Aucun jar exporté, aucun film (règle du projet). Le modèle 3D de la table est un **placeholder** (voir « Défauts connus »).

## Ce qui est prouvé

Les chiffres sont lus dans les sorties des essais (heure du mini PC).

- **JUnit ciblé `casino`** : 106 tests, 0 échec (BUILD SUCCESSFUL en 1 min 16 s, vers 22:15). Blackjack : BlackjackRulesTest 9 (0,045 s),
  BlackjackShoeTest 6 (0,107 s), BlackjackTableTest 25 (0,555 s, dont une simulation de 200 000 manches qui borne le rendement entre 0,90 et 1,0),
  ChipExactTest 4 (0,002 s). Le chiffre exact du rendement simulé n'a pas été relevé : seule la borne est vérifiée.
- **GameTests, espace `casino`, avant la fusion** : « All 53 required tests passed » (18:44, build 1 min 25 s), dont les 24 du blackjack
  (lots de tests `casino_c4` et `casino_c4_alerte`). Rejoués après la fusion avec C6 et C7 : voir la dernière section.
- **E2E (partie casino seule, serveur relancé, un vrai client)** : « TOUT PASSE » aux deux passages (20:22 puis 20:24). Prouvé avec de vrais
  clics : table posée et notée, écran ouvert par un vrai clic droit, deux mises de 5 par les vrais boutons, blackjack naturel payé 3 contre 2
  (10 misés, 25 reçus), double par le vrai bouton (jeton exact de 5 pris, 21 contre 17, 20 payés), mise trop haute refusée sans rien prendre,
  « Tout reprendre », et après relance du serveur la table relue qui accepte une mise et paie un blackjack (5 misés, 12 payés).
  Un premier passage avait échoué sur ma propre étape (composition de l'inventaire variable) : corrigée, rejouée.
- **Banc à deux clients `duo-casino`** (vers 22:31-22:34) : « TOUT PASSE » pour a (53 pas, 17 images) et b (42 pas, 10 images).
  b (gérante) voit la table de a, sa carte cachée tant que la manche dure (carte -1) puis révélée au résultat, le registre (2 manches, puis 3
  après le deuxième blackjack) et le texte de l'alerte. Quatre défauts de mon scénario (pas du mod) ont été corrigés pendant le banc ;
  deux défauts d'écran vus sur les images (« Tout reprendre » coupé, « Mise max. » chevauché) ont été corrigés dans l'écran.
- **Captures du wiki** (WikiStudio, scène `casino:blackjack`, `--username=Robin`, deux passages) : huit images regardées une à une. La seconde
  passe a corrigé l'étiquette « Dernière manche » coupée à droite et placé les repères sur le bord des boutons. `check_wiki.py` et
  `check_wiki.py --versions` : 0 erreur, 0 avertissement. Relecture indépendante (sous-agent) : 11 remarques, toutes traitées.

## Non prouvé

- L'animation de glissement et de retournement des cartes : seules des images fixes ont été regardées.
- Le placement de la table par un vrai joueur avec l'objet en main (le banc la pose par commande ; les règles de placement sont couvertes
  par un GameTest).
- La livraison des gains à la réapparition après une mort (le code `CasinoPayouts` est partagé avec la roulette et couvert par GameTest).
- Deux joueurs ou plus qui misent en même temps à de vrais clients (le banc a un joueur à la table et un observateur ; cinq places ne sont
  jouées qu'en GameTest).
- Le banc n'a pas été rejoué après la dernière disposition des boutons (Miser, Tout reprendre) : l'étape de captures du wiki touche les
  mêmes boutons.
- `shoot_wiki.py` (captures des pages) n'a pas été lancé.

## Défauts connus

- Modèle 3D de la table : placeholder (feutre vert, bord de bois, pieds, plaque en laiton). Acceptable à l'œil, pas le modèle final.
- Un trait vertical noir sur `blackjack-barre.webp` est le contour de sélection du bloc de Minecraft ; esthétique, non corrigé.
- Le message du commit de fusion a perdu un accent (passage par ssh) ; l'historique n'est pas réécrit.

## Pour C5 (dés), C8 (triche) et la suite

- **Tirages** : tout tirage de carte passe par `BlackjackTable.drawCard`, le seul point d'accroche de la triche (C8). Le sabot a une prise de
  test `shoe().stack(...)` pour forcer l'ordre. La carte cachée de la banque part vers les clients sous la forme -1 jusqu'à sa révélation.
- **Cartes** : entiers 0 à 51, `rang = c % 13` (0 = as), `couleur = c / 13`. Sabot de 6 jeux, SecureRandom, remélange aux trois quarts.
- **Mauvaise piste de test** : avancer la table à la main avec `tickAt(serveur, pos, table.deadline())` place les instants des cartes dans le
  futur ; leur âge côté client est négatif et elles ne sont pas dessinées (l'écran n'en montre aucune). Pour des captures, laisser tourner le
  temps réel (distribution 1,5 s, tour du joueur 15 s, banque 1 s, résultat 5 s, paiement automatique ensuite).
- **Communs réutilisables** : `CasinoPayouts` (créditer, livrer, en attente), `ChipMath.exact` (jetons de valeur exacte, pour les gestes qui
  exigent un montant précis), `CasinoAlerts.evaluate` à rappeler après chaque paiement. Les identifiants de paquets 134 et 135 sont pris.
- **GameTests** : `@GameTestHolder("casino")` avec `@PrefixGameTestTemplate(false)`, gabarit `test/plancher`, lancés par `-PgtNs=casino`.
- **Protocole** : un lot qui ajoute un paquet prend le numéro suivant (aujourd'hui 39 sur origin/main, donc 40) et le reporte dans les
  six essais de `devcontent` qui le codent en dur (AbonnementVuesGameTests, E2eTelephone, E2eTelephoneServeur, PoliceReseauGameTests,
  TelephoneReseauGameTests, TelephoneShots).

## Décisions prises (absentes du cahier)

- Pas d'assurance (le cahier le dit). La banque s'arrête sur tous les 17, y compris les 17 « mous ». Elle regarde sa carte cachée si sa
  carte visible est un as ou une figure ; blackjack = deux cartes à la distribution seulement, payé mise plus mise x 3/2 (division entière).
- Paire = même rang. Une seule séparation par joueur ; les as séparés ne reçoivent qu'une carte chacun ; double permis après séparation.
- Double et séparation payés avec des jetons de valeur exacte (`ChipMath.exact`) ; sinon refus NO_CHIPS et bouton grisé.
- Mises bornées par la table (1 à 100 par défaut) et par l'équipe (plancher 1, plafond 1 000). Cinq places. Phases : mises 20 s, tour 15 s,
  résultat 5 s. Les joueurs avec un blackjack sont payés au paiement de la manche (le plan disait « d'entrée »).
- Les gains d'un joueur parti ou mort l'attendent ; une table retirée pendant la manche paie ce qu'elle doit.
- L'alerte de trésorerie suit la même machine d'états qu'ailleurs : première alerte au passage en pénurie, RECOVERED au retour.

## Après la fusion avec origin/main (C6 et C7)

La fusion de origin/main (machine à sous C6, Discord C7) a cassé la compilation de `devcontent` (blocs de conflit mal recousus dans E2eCasinoServeur, TelephoneShots et ScenesCasino : accolades manquantes), corrigé avant poussée. Essais rejoués sur la fusion le 16/12 à 23:20 : JUnit `casino.*` BUILD SUCCESSFUL en 56 s, GameTests de l'espace `casino` « All 78 required tests passed » (BUILD SUCCESSFUL en 1 min 11 s), soit le blackjack avec la roulette, la machine à sous et Discord. L'étape E2E et le banc duo n'ont pas été rejoués sur la fusion (ils l'ont été avant, sur le code du blackjack seul ; les fichiers d'essai fusionnés sont compilés mais leur déroulé combiné blackjack + machine n'est pas joué).
