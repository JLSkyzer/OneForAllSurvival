# Lot C1 du casino : coffre, jetons, PNJ vendeur et racheteur, statut, registre, alerte de trésorerie

> Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (fonctions 110, 111, 112, 113, statut casino, 117, 121 en jeu).
> Règles de lot : `OFAS-regles-lots.md`. Traçabilité : `docs/verifications/lot-casino-c1-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c1.md`.
> Hors de ce lot : l'envoi sur Discord (C7), les jeux (C2 à C6), la triche (C8).

## Socle vérifié dans main (origin/main `ec075124`, 16/12/2026)

- Économie E1 à E6 livrée : `Coin`, `CoinMath`, `PlayerCoins`, `CommerceDelivery`, `SafeAccounts` + `SafeBlock` (coffre-fort), `TreasuryAccount` + `TreasuryBlock`.
- Protocole réseau avant le lot : `BenchNetwork.PROTOCOL = "34"`, identifiants de paquet jusqu'à 100.
- Aucun PNJ (entité mobile) dans le mod avant ce lot : seule `CoinDropEntity` existe.
- Le registre global de l'économie (`MoneyTransfer`) alimente `/eco stats` et les comparaisons des étapes E2E d'autres lots.

## Décisions de l'agent (à relire)

1. **Le casino a sa propre comptabilité.** Il n'ajoute aucune valeur à `MoneyTransfer` et ne touche pas `/eco stats` : cela
   fausserait les comparaisons avant/après relance des étapes d'autres lots (`E2eMonnaie`, `E2eElectricite`). Le casino ne
   crée ni ne détruit jamais de pièces ; ses dépôts et retraits sont des transferts joueur vers coffre.
2. **Le contenu vit dans `CasinoAccounts`** (données du monde, une entrée par casino), pas dans le bloc : un PNJ paie même si la
   zone n'est pas chargée, et casser le coffre ne perd rien. Reposer le coffre du même casino retrouve son contenu.
3. **Création par commande** : `/casino creer <nom>` puis `/casino coffre <nom>` donne l'objet qui porte le nom du casino. La
   pose est réservée à l'équipe, un seul coffre vivant par casino.
4. **Un joueur gère au plus un casino** (refus clair au second). Le statut est accordé et retiré par l'équipe.
5. **Valeur des jetons** : 1, 5 et 25 unités ; une unité = le prix d'un jeton de 1 (10 cuivres, réglable `chipPrice`). Le rachat est
   au prix de vente, sans frais, tout ou rien.
6. **Alerte de trésorerie (121)** : première alerte immédiate, puis un rappel groupé toutes les 10 minutes (réglable) seulement
   s'il y a eu au moins un évènement tu depuis le dernier message, puis « Trésorerie rétablie » une seule fois. Déclencheurs : un
   rachat refusé, et la prévention (jetons en circulation, valeur au prix de vente, au-dessus du coffre). Destinataires : gérants
   du casino, maire, équipe (opérateurs niveau 2 et plus) ; en ligne : tchat, barre d'action et carillon si téléphone ; absent : avis
   gardé (20 au plus) rendu à la connexion. `CasinoAlerts.addListener` est le point d'accroche de C7 (Discord).
7. **Jetons en circulation** = vendus - rachetés - misés + payés aux gagnants, par casino. `recordRound` prépare C2 à C6.
8. **Protocole 34 vers 35**, deux nouveaux paquets (130 : action du coffre, 131 : échange au PNJ).
9. **PNJ** : entité propre `casino_npc`, invulnérable, sans IA, apparence villageois ou colporteur (textures du jeu), nom réglable.
   Il ne naît que si le casino a un coffre posé (`/casino pnj vendeur|racheteur [casino]`).

## Tâches

| # | Tâche | Fichiers principaux |
|---|---|---|
| 1 | Jetons (3 objets, textures, modèles, langue) et calculs purs | `ChipValue`, `ChipMath`, `CasinoRegistry` |
| 2 | Compte du casino, registre, config | `CasinoAccounts`, `CasinoLedger`, `CasinoConfig`, `CasinoStore` |
| 3 | Coffre : bloc, objet nommé, menu, paquet, écran, règles de droit | `CasinoVaultBlock`, `...Item`, `...Menu`, `...ActionPacket`, `CasinoRules` |
| 4 | PNJ et échange : entité, menu, paquet, écran, rendu, `CasinoTrade` | `CasinoNpcEntity`, `CasinoShop*`, `CasinoTrade` |
| 5 | Statut, sélection, liaison, commandes | `CasinoCommands`, `CasinoSelection`, `CasinoLinks` |
| 6 | Alerte de trésorerie | `AlertState`, `CasinoAlerts` |
| 7 | Essais : JUnit, GameTests (espace `casino`), étape E2E, banc à deux clients | `src/test/.../casino`, `CasinoGameTests`, `E2eCasino*`, `duo-casino` |
| 8 | Wiki (article et chapitre), à-tester, bilan, traçabilité, relecture indépendante | `wiki/`, `docs/` |
