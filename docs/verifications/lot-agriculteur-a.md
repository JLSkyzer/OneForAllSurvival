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

- 15/12, mini PC, avec le pack : JUnit, puis **2 158 GameTests sur 2 158** (`test compileDevcontentJava runGameTestServer -PwithPack`).

## Essais réels

## Captures regardées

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
