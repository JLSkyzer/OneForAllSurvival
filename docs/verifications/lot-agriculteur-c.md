# Lot C de l'agriculteur : vérifications (fermentation et affinage, 16/12)

Cahier : `docs/superpowers/specs/archive/2026-11-08-metier-agriculteur-design.md`, feature 29. Plan :
`docs/superpowers/plans/archive/2026-12-16-lot-agriculteur-c.md`. Tableau de traçabilité :
`docs/verifications/lot-agriculteur-c-tracabilite.md`. Aucun film, aucun jar (cahier du lot).

## Preuves préalables (Task 0)

| # | Verdict | Preuve |
|---|---|---|
| F1 | vrai | les recettes `cellar/vinegar`, `cellar/sauerkraut` et `cellar/curd_bottle` (Farmer's Delight) se chargent et vont jusqu'au produit avec le pack : `CaveGameTests.toutesLesRecettesDeDepartVontJusquAuProduit` (7 recettes) ; les conditions `forge:mod_loaded` sont donc honorées sur ce type de recette |
| F2 | vrai | le couteau de Farmer's Delight coupe la meule : `MeuleGameTests.laMeuleSeDecoupeAuCouteauParToutLeMonde`, E2E et banc réels |
| F3 | non vérifié séparément | le contenu exact du tag `forge:vegetables` n'a pas été listé ; seule la recette « légumes en saumure » du jeu d'essai est prouvée avec un légume précis |
| F4 | vrai | un entonnoir dépose les ingrédients et reprend le vin du tonneau par la capacité d'objets : `CaveGameTests.laTremieDeposeEtRetire` |

## Essais automatiques

- JUnit `CellarRulesTest` : **10 sur 10** (mini PC, 16/12).
- GameTests ciblés `runGameTestServer -PwithPack -PgtNs=agric` : **20 sur 20** (« All 20 required tests passed »), après correction de
  trois défauts trouvés par eux (date absente `-1` confondue avec une date négative, joueur d'équipe d'essai, espace de noms du filtre).
  Aucune passe complète des GameTests ni de l'E2E global (règle des lots).
- **Étape E2E « cave » seule (client réel, serveur dédié, pack)** : premier passage **tout passe** (citoyen refusé dans l'écran,
  fermentation lancée, réouverture sans interruption, +48 000 ticks : 4 vins, caillé, presse, meule posée et vieillie à 30 023 ticks,
  3 portions coupées) ; **relance tout passe** : le vin continue (reste 16 836 ticks, contre 17 964 avant l'arrêt : l'arrêt du serveur
  ne compte pas), la meule garde ses 3 portions et son âge (31 442, contre 30 314), la quatrième portion supprime le bloc, le second
  vin est prêt. Aucune valeur globale (trésor, statistiques) comparée. Un premier passage avait 1 échec, dû à l'étape elle-même
  (objets donnés par une commande qui ne lisait que les recettes d'établi) : corrigé et rejoué.

## Essai réel à deux clients (banc `duo-cave`, 16/12, mini PC, avec le pack)

Robin (citoyen) et Maëlle (agricultrice), serveur dédié : **client a : TOUT PASSE, 6 images, 31 pas ; client b : TOUT PASSE, 4 images,
34 pas**. Le citoyen charge le tonneau, le refus s'affiche dans l'écran ; l'agricultrice ferme le tonneau ; le citoyen voit le travail
(c03), soulève le couvercle et récupère son lot (c04) ; relancé, +48 000 ticks, le citoyen reprend et boit un vin (c05, 3 vins restent
au sac) ; l'agricultrice presse son caillé (c07), prend la meule, la pose, +30 000 ticks (c08, stade affiné, âge 30 162) ; le
citoyen coupe une portion (c09) puis l'agricultrice une autre : bilan final 2 coupes, 1 portion affinée au sac. Deux essais
précédents n'ont rien prouvé : le script du banc était introuvable, puis une erreur de mon script (position du tonneau lue à la
composition, avant d'être connue). Le verrou local du mini PC portait une ligne morte du lot A ; le banc a tourné avec une copie
du script à son propre fichier de verrou (non versionnée).

## Captures du wiki

Atelier `runWikiStudio -PwikiSeul=agriculteur-cave,_export --args=--username=Robin` : 9 images, sans erreur ; export de 1 387 icônes
et 1 404 recettes. Regardées une par une : deux défauts trouvés et corrigés (étiquette « Produit » sur le titre, textes d'aide
tronqués, message « C'est lancé » sous « Produit prêt »), puis recapturées.

## Ce qui n'est PAS prouvé

- Entonnoirs, déployeurs et tuyaux de Create : seule la trémie du jeu de base est essayée.
- Le contenu complet de `forge:vegetables` (voir F3) et les autres mods de sel ou de lait.
- Un monde déjà joué (migration) : le lot ne change aucun format ancien ; non essayé.
- Le message du refus du métier est tronqué dans l'écran (« Réservé au métier d'agricult… ») ; il se lit en entier dans le chat.
- Nombre exact de GameTests prévus au tableau mais non écrits : voir la colonne « Preuve » du tableau, rien n'y est promis sans test réel.

## Décisions de l'agent (à relire par Killian)

D1 le pressage est la « mise en affinage » réservée à l'agriculteur, poser une meule est ouvert à tous. D2 un clic sur un tonneau qui
travaille ouvre l'écran en lecture ; l'interruption demande « Soulever le couvercle » (tout le monde, le lot est rendu). D3 durées :
vin 48 000 ticks, vinaigre, choucroute et saumure 24 000, caillé 6 000, pressage 6 000 ; meule jeune < 24 000, vieille ≥ 96 000
ticks d'affinage effectifs, ×2 dans le sombre. D4 un vin oublié 72 000 ticks après la fin devient du vinaigre, même quantité.
D5 sombre = lumière de bloc et de ciel bruts ≤ 7 (le plein air ne l'est jamais). D6 le tonneau n'est pas crédité aux quêtes de
conserve. D7 aucune montée de protocole. D8 un ingrédient avarié est refusé. D9 le tonneau et la presse se cassent à tout outil
et rendent leur contenu.
