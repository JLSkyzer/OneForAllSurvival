# Traçabilité du lot C2 du casino

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 114, sections 3, 7 lot C2 et 8).
Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c2.md`. Bilan : `docs/verifications/lot-casino-c2.md`.

Preuves : **J** = JUnit, **G** = GameTest (espace `casino`, classe `RouletteGameTests`), **E** = étape E2E `E2eCasino`, **B** = banc à deux clients `duo-casino`.
Les noms d'essais sont recopiés des sources. Ce qui ne dépend pas de C2 (animation, bille, modèle Blender) est au lot C3.

| # | Exigence du cahier | Tâche | Preuve | Wiki | À tester |
|---|---|---|---|---|---|
| 1 | 114 : une grande table d'environ 3 x 2 blocs (bloc principal et collisions invisibles), plusieurs joueurs en même temps | 2 | G `uneTablePoseeParUnGerantEstReliee`, `laTableExigeSonEmplacement` | article `table-de-roulette` | à jouer |
| 2 | 114 : ne se fabrique pas ; reliée à un coffre à la pose (statut = son coffre ; équipe = coffre retenu ; sinon refus) | 2 | G `laPoseDeLaTableSuitLesReglesDeLiaison` | articles `table-de-roulette`, `le-casino` | à jouer |
| 3 | 114 : seule l'équipe la casse ; casser rend les mises | 2 | G `seuleLEquipeCasseLaTableEtLesMisesSontRendues` | article `table-de-roulette` | à jouer |
| 4 | 114 : le joueur ouvre le tapis et pose des jetons sur les cases ; les jetons quittent l'inventaire tout de suite | 3, 4 | G `leTapisSOuvreEtLesPaquetsMisent`, `chaqueTypeDeMisePaieLeBonMultiple` ; E `E2eCasino` (vrais clics sur le tapis) | article `table-de-roulette` | à jouer |
| 5 | 114 : plein 35, cheval 17, transversale 11, carré 8, douzaine et colonne 2, simples 1 contre 1 | 1 | J `RouletteBetTest`, `RouletteTableTest.chaqueTypeDeMisePaieSonMultiple` ; G `chaqueTypeDeMisePaieLeBonMultiple` | article `table-de-roulette` | à jouer |
| 6 | 114 : sur le 0, les mises simples sont perdues | 1 | J `RouletteTableTest` ; G `leZeroFaitPerdreLesMisesSimples` ; E (lancer sur le 0) | article `table-de-roulette` | à jouer |
| 7 | 114 : le lancer est automatique : compte à rebours à la première mise (30 s, réglable), mises fermées, résultat puis gains | 2 | J `RouletteTableTest` ; G `lesMisesSontFermeesAuLancer` ; E (vrai compte à rebours de 30 s) | article `table-de-roulette` | à jouer |
| 8 | 114 : gains versés en jetons ; inventaire plein = au sol ; un joueur parti les retrouve à sa connexion | 2 | G `unJoueurParti_RetrouveSesGainsALaConnexion` ; E (gains en jetons à l'inventaire) | article `table-de-roulette` | à jouer |
| 9 | 114 : mises min et max réglées par un joueur au statut casino, dans des bornes fixées par l'équipe | 2, 4 | G `seulUnGerantReglesLesBornesDansCellesDeLEquipe` ; B `duo-casino` (bornes réglées par la gérante) | article `table-de-roulette` | à jouer |
| 10 | 114 : une mise refusée (hors bornes, mises fermées) rend les jetons | 1, 3 | G `uneMiseHorsBornesEstRefuseeEtRendue`, `lesMisesSontFermeesAuLancer`, `onNeMisePasDesJetonsQueLOnNaPas` ; E (mise hors bornes) | article `table-de-roulette` | à jouer |
| 11 | 114 : reprendre ses mises avant le lancer (décision C2) | 2, 4 | G `reprendreSaMiseRendLesJetons` | article `table-de-roulette` | à jouer |
| 12 | Section 3 : résultat tiré par le serveur avec un générateur aléatoire sûr, au lancer ; le client ne reçoit que de quoi dessiner | 1, 2, 3 | J `RouletteDrawTest` ; G `leTirageDeProductionDonneUnNumeroDeLaRoue`, `leTapisSOuvreEtLesPaquetsMisent` (état sans numéro avant le tirage) | article `table-de-roulette` (staff) | à jouer |
| 13 | Section 3 : les gains sont payés selon le numéro tiré, jamais selon ce qu'un joueur a vu ; un paquet menteur ne gagne rien | 3 | G `unClientQuiMentNeMisePas` | article `table-de-roulette` (staff) | sans objet (invisible) |
| 14 | Section 8 : sur 100 000 lancers simulés, chaque numéro sort environ une fois sur 37 | 1 | J `RouletteDrawTest` | article `table-de-roulette` (staff) | sans objet |
| 15 | 117 : chaque lancer est noté (table, numéro, misé, payé) et les totaux du casino suivent ; circulation comparée au coffre | 5 | G `chaqueLancerEstNoteEtLesComptesTombentJuste` ; E (registre et totaux après les lancers) | articles `table-de-roulette`, `registre-du-casino` | à jouer |
| 16 | 121 : un gain qui fait dépasser les jetons en circulation du coffre prévient les responsables | 5 | G `unGrosGainAuDessusDuCoffrePrevientLesGerants` ; E (alerte au registre) ; B (alerte lue par la gérante) | articles `table-de-roulette`, `alerte-de-tresorerie` | à jouer |
| 17 | Le circuit de l'argent reste fermé : aucune pièce créée par la roulette (jetons gagnés ou perdus, jamais de pièces) | 5 | G `chaqueLancerEstNoteEtLesComptesTombentJuste` ; E (coffre inchangé par les lancers) | article `le-casino` | à jouer |
| 18 | Les mises survivent à une relance du serveur | 2 | G `lesMisesSurviventALaSauvegarde` ; E `relance()` (mise relue du disque, revue à l'écran, payée) | article `table-de-roulette` (staff) | à jouer |
| 19 | Section 8 : un bloc posé par un statut casino est relié à son coffre ; un opérateur sans statut doit d'abord sélectionner un coffre ; sans coffre, la pose est refusée | 2 | G `laPoseDeLaTableSuitLesReglesDeLiaison` | article `le-casino` | à jouer |
| 20 | Protocole réseau 35 vers 36 : un client ou un serveur plus ancien est refusé | 3 | G `TelephoneReseauGameTests` (liste des protocoles refusés), `PoliceReseauGameTests`, `AbonnementVuesGameTests` ; E (version lue) |  | sans objet |
| 21 | Dette de C1 : le texte de résultat de l'écran des PNJ ne se dessine plus sur les boutons | 6 | capture avant/après regardée (wiki `racheteur-ecran`, `refus-ecran`) | articles `vendeur-de-jetons`, `racheteur-de-jetons` | à jouer |
| 22 | Scénario d'acceptation, volet roulette : deux joueurs misent, l'un gagne, les comptes tombent juste | 7 | B `duo-casino` étendu (a mise et gagne, b lit le registre et l'alerte) |  | à jouer |
