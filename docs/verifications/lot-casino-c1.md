# Vérification du lot C1 du casino (16/12/2026)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` §7. Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c1.md`.
Traçabilité : `docs/verifications/lot-casino-c1-tracabilite.md`. Protocole réseau **34 vers 35** (paquets 130 et 131).

## Ce qui est prouvé, avec les chiffres lus

- **JUnit ciblé** (`test --tests *casino*`, 12:43) : CasinoLedgerTest 5, AlertStateTest 7, CasinoAccountsTest 9, ChipMathTest 6 = **27 essais, 0 échec**.
- **GameTests, espace `casino` seul** (lancés à 08:31) : « All 10 required tests passed » (8 du lot `casino_c1`, 1 `casino_c1_alerte`, 1 `casino_c1_horloge`).
  Ils couvrent : achat au prix exact, achat sans assez de pièces, rachat au prix de vente, droits de pose/casse/ouverture, PNJ sans coffre relié,
  liaison, contenu qui survit à la casse (avec aller-retour de sauvegarde), dépôt par paquet, alerte (maire + gérant hors ligne, avis lu à la connexion),
  dix refus puis rappel groupé puis « rétablie » (horloge injectée).
- **Étape E2E seule `E2E_CASINO_SEULE`** (serveur dédié avec le pack, vrai client Dev citoyen sans droits, monde neuf ; 13:26 à 13:31) :
  **premier passage « TOUT PASSE »** (le clic droit sur le PNJ vendeur et sur le racheteur est un vrai clic, les boutons de l'écran sont pressés par leur vraie fonction) :
  achat de 38 jetons = coffre +380 cuivres exactement, client 1 000 vers 620 cuivres, 38 jetons, une ligne de vente ; rachat refusé (coffre à 100) : 38 jetons et 620 cuivres intacts,
  une ligne « refus » et une ligne « alerte » ; coffre rempli : rachat payé, coffre 620, client 1 000 cuivres, 0 jeton, 0 en circulation. **Relance du serveur** : « TOUT PASSE »,
  casino, coffre, 2 PNJ et 5 lignes de registre relus du disque, le PNJ s'ouvre encore d'un vrai clic, un nouvel achat de 5 jetons ajoute exactement 50 cuivres au coffre.
  Aucune comparaison de valeur globale (ni `/eco stats` ni trésor).
- **Wiki** : `check_wiki.py` à 0 erreur, 0 avertissement (790 images). 7 articles, 17 captures regardées par le sous-agent du wiki (voir ses limites ci-dessous).
- **Relecture indépendante** (sous-agent distinct, code lu sans mes conclusions) : aucun défaut bloquant ; corrigé : le plafond du registre pouvait évincer les traces de gestion
  (retraits, statuts) par un va-et-vient de jetons (désormais les lignes de mouvement tombent d'abord, test JUnit) ; texte du wiki sur le prix de rachat corrigé.

## Banc à deux vrais clients `duo-casino`

Serveur dédié avec le pack, deux vrais clients (14:26 à 14:29, `deux-clients.ps1 -Mode duo-casino -AvecPack`) : a = Robin, citoyen avec 1 000 cuivres ; b = Maëlle, gérante du casino (`/casino statut add`).
**Client a : « TOUT PASSE », 19 pas, 6 images. Client b : « TOUT PASSE », 10 pas, 1 image.** Relevés au serveur : après l'achat de 38 jetons, coffre 380, 38 vendus, client 620 cuivres et 38 jetons ;
après le rachat refusé (coffre mis à 100), rien n'a bougé (38 jetons, 620 cuivres), 1 refus et 1 alerte au registre, et **la gérante lit dans sa discussion** « Casino Etape-Casino : un rachat de 38 jetons demandé par Robin a été refusé, il manque 2 or 8 argent au coffre (coffre : 1 or ; jetons en circulation : 3 or 8 argent). » ;
coffre rempli : rachat payé, coffre 620, client 1 000 cuivres, 0 jeton, 0 en circulation. Images regardées : `c07-b-alerte-lue` (alerte au tchat de la gérante, lisible) et `c05-a-rachat-refuse` (l'écran du racheteur : le texte « Refusé : le casino ne peut pas payer. » est bien dessiné sur la rangée de boutons du bas, défaut déjà noté).
Les six autres images (`c01` à `c06`) ne sont pas toutes regardées.

## Non prouvé ou limité

- **Pas d'essai complet** ni de passe GameTests complète (règle du lot) : seuls l'espace `casino`, l'étape E2E du lot et le banc ont été joués. Les anciens essais qui codent le protocole en dur
  (téléphone, police, abonnements) ont été mis à jour à 35 (« 34 » ajouté aux refusés) mais **non rejoués**.
- Le **clic réel de pose du coffre** n'a pas posé le bloc lors de la capture du wiki (cause non trouvée) ; la pose est prouvée par les GameTests (paquet et règles), pas par un vrai clic de joueur.
- Le wiki : 4 captures finales sur 17 regardées après recadrage ; la capture de l'écran du coffre n'a pas été refaite après le déplacement du repère « total ».
- **Défauts d'affichage connus, non corrigés** : le texte de résultat de l'écran du PNJ (« Fait », « Refusé… ») est dessiné sur la rangée de boutons du bas ; « Tout mettre » déborde un peu de son bouton.
- Relecture, points mineurs non traités : emplacement noté d'un coffre dont le chunk est supprimé hors du jeu (aucune commande pour l'effacer) ; la branche d'alerte préventive ne compte pas pour le rappel groupé ; texte d'alerte du registre résolu côté serveur (langue non vérifiée) ;
  jetons rendus jetés au sol sans réservation si l'inventaire se remplit de la monnaie rendue ; les noms de casino se devinent par la complétion ; ordre sélection/statut différent entre `/casino pnj` (sélection d'abord) et la pose du coffre (statut d'abord) ;
  un joueur en créatif peut tuer un PNJ invulnérable ; pas de test d'un paquet forgé (valeurs négatives ou énormes) : le code les borne, non rejoué.
- Aucun jar exporté, aucun film (règles du lot). Le sujet de l'alerte vers Discord est le lot C7 (point d'extension `CasinoAlerts.addListener`).

## Décisions

Comptabilité propre au casino (rien dans `MoneyTransfer`, `/eco stats` intact) ; contenu dans `CasinoAccounts` (SavedData), pas dans le bloc ; un coffre vivant par casino, posé par l'équipe ; un joueur gère un casino au plus ;
jetons 1/5/25, prix 10 cuivres l'unité (`chipPrice`), rachat au prix du moment, tout ou rien ; alerte immédiate, rappel groupé toutes les 10 minutes si un refus a été supprimé depuis, « rétablie » une fois ;
destinataires : gérants, maire, opérateurs niveau 2 (avis hors ligne remis à la connexion, 20 au plus).
