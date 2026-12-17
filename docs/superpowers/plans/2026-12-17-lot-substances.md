# Plan : tabac, alcool et drogues (features 129 à 138)

Cahier : [substances](../specs/2026-11-11-substances-design.md), validé par la demande de Killian du 17/12 de le faire
en même temps que la chicha. Ses « choix de l'auteur » (section 9) restent à confirmer.
Traçabilité : [tableau](../../verifications/lot-substances-tracabilite.md).

Code : paquet `dev.oneforallsurvival.substance`, réglages `oneforallsurvival-substances.toml`, chapitre wiki
`substances`. La fumée (cigarette, cigare, pipe, roulé) étend le socle `dev.oneforallsurvival.smoking` du lot chicha.

| Lot | Contenu | Livraison |
|---|---|---|
| S1a | Plants de tabac et d'herbe-songe, graines dans l'herbe, poudre d'os, plants sauvages, séchage, tabac à chicha | poussé en premier (la chicha l'attend) |
| S1b | Champignon des ruines ; cigarette, cigare, pipe, mégot (après le socle de fumée) | |
| S2 | Ivresse, boissons au tonneau, alambic, café | |
| S3 | Herbe-songe (roulé, gâteau), labo clandestin, poussière d'épave | |
| S4 | Éthylotest, test salivaire, procès-verbal, refus au casier, charbon actif | |

Décisions de l'agent (à confirmer par Killian) :
- le champignon des ruines apparaît seul, à l'ombre, autour des mécanismes anciens (lot 7) posés dans les ruines ;
- le tabac sauvage se génère en plaine et en savane, l'herbe-songe sauvage au bord des rivières (nouveaux chunks) ;
- séchage : 30 s au séchoir électrique, 2 min au four ;
- tout ce que le cahier dit « fabriqué par tout le monde » reste à la table de craft (tag `table_only`).
