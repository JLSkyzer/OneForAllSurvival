# Lot A de l'agriculteur : vérifications

## Tâche 0 : preuves préalables (13/12)

| # | Verdict | Preuve |
|---|---|---|
| F1 | vrai | `javap` sur Farmer's Delight 1.3.4 : `CabbageBlock`, `OnionBlock`, `RicePaniclesBlock` et `TomatoVineBlock` étendent `CropBlock` ; le pied de riz non |
| F2 | vrai | la propriété `age` se lit par son nom dans l'état du bloc (`HarvestRules`) |
| F3 | partiel | les tags `feasts`, `pies`, `drinks`, `meals`, `snacks`, `sweets` existent ; la liste de table reste un tag écrit à la main |
| F4 | vrai | `SickleItem.onItemUseFirst` passe avant le `use` du bloc ; GameTest `lesBaiesLeCacaoEtLesVerruesSeRecoltent` |
| F5 | vrai | la récolte passe par `ForgeHooks.onBlockBreakEvent` ; GameTest `uneProtectionGardeSaCulture` |
| F6 | vrai | une trémie dépose par la capacité d'objets et n'en tire rien ; GameTest `laTremieDeposeEtNeReprendRien` |

## Essais automatiques

- 15/12, mini PC, sur `ba61841a` : JUnit au vert (`test`, 58 s) ; **2 158 GameTests sur 2 158 sans le pack** (6 min 46 s) puis **avec le pack** (8 min 46 s).
- 15/12, E2E sur serveur dédié avec le pack et MCEF, passage « premier » : 514 PASS puis un échec hors lot (`E2eMairie`, « Écho » : le client d'essai n'avait pas MCEF, défaut de mon script de lancement, corrigé). Le pas du phare de nuit (étape Ville) a échoué une fois sur 515 puis passé au rejeu : aléa hors lot. Passage complet (16:14 puis 16:53, après correctifs des étapes d'essai) : « premier » 794 PASS, 0 FAIL, étape de l'agriculteur comprise (vente payée au coffre-fort, relue à la relance). La relance échoue encore sur deux étapes d'autres lots, non réglées : le ragoût de l'inventaire relu par `E2eVivres` (daté 18000 au lieu de 0 : une pile fondue après l'étape de la protection) et la comparaison de `/eco stats` de `E2eCommerce` (la ligne « Granary purchase » et celle des coffres changent par ma vente, notée après leur état d'avant l'arrêt). Étape monnaie de la relance : corrigée (stats renotées par l'étape de l'agriculteur). **E2E complet + relance : non prouvé en entier.**
- 15/12, mini PC, avec le pack : JUnit, puis **2 158 GameTests sur 2 158** (`test compileDevcontentJava runGameTestServer -PwithPack`).

## Essais réels

- 15/12, mini PC, banc `duo-agri` (serveur dédié avec le pack, Robin citoyen et Maëlle agricultrice) : **tout passe**, 28 et 26 pas,
  coupe-circuit de la souris sans alerte. Faux refusée au citoyen (champ intact), récolte replantée par l'agricultrice, dépôt
  payé 4 argent par la ville, retrait refusé, registre, nomination par pseudo, retrait puis redépôt non payé, établi refusé,
  relevé recopié et lu.
- Le premier passage avait 13 faux échecs (mode absent de la liste des pas attendus) et montrait le refus de retrait caché
  sous l'écran du grenier : les deux sont corrigés (la mention « retrait réservé » passe au rouge 3 s), et le banc a été rejoué.

## Captures regardées

- Les 13 images du banc : textes entiers, messages de refus lisibles, registre et droits justes.
- Les 9 images du wiki et les pages du chapitre à 390 et 1280 px.
- La vidéo du lot (deux points de vue, 78 s), sur planche contact : fin coupée avant l'écran de sortie.

## Relecture indépendante du wiki (15/12)

Sept affirmations corrigées : bouton « Crafter » et stock de l'établi, bonus réservé au métier, droits réglés aussi par le
maire, retrait des agriculteurs dès la pose, prix en cuivres à l'unité, trésor incapable de payer une unité.

## Relecture indépendante du code (13/12)

Aucune duplication trouvée pour un joueur ordinaire. Sept défauts retenus et corrigés : dette contournable en changeant de
forme (botte, caisse, sac), registre effaçable par deux entonnoirs, pile impossible à compléter sans droit de retrait,
`/clone ... move` qui doublait le contenu, échange frais contre rassis sans trace, denrée d'automate non datée, libellé de
métier de plus de 128 caractères qui bloquait les onglets. Essais : `desAutomatesAlternesNEffacentPasLesJoueurs` (JUnit),
`sansDroitOnCompleteQuandMemeUnePile`, `onNEchangePasDuRassisContreDuFrais`,
`laDenreeDUnAutomateEstDateeEtUneCommandeNeDoublePas`, `changerDeFormeNeFaitPasRepayer` (GameTests).

## Limites connues

- Un joueur qui doit moins qu'un bloc entier (botte, caisse, sac) et dépose ce bloc n'est pas payé pour le reliquat.
- Rachat par la ville : le compteur de ce qui est à rendre est par joueur. Deux joueurs complices (l'un retire, l'autre
  dépose) se font payer ; le registre nomme les deux et la ville fixe prix et quantité voulue.
- Un joueur qui retire du blé pour son usage devra rendre la même quantité avant d'être payé à nouveau (sans échéance).
