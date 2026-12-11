# Lot maire M3 : preuves préalables (tâche 0)

Lues le 11/12 sur `724146d`, Forge 47.4.28.

## F1. Aucun champ existant ne peut porter le motif : établi

`PowerActionPacket.text` est borné à 64 caractères (`MAX_WIRE_TEXT`), `OperatorActionPacket.arg` à 36 (`MAX_ARG`).
Un champ `reason` à part est nécessaire.

- `PowerActionPacket` : aucun appelant hors de la classe ne le reconstruit champ par champ (fabriques seulement).
- `OperatorActionPacket` : **si**. `new OperatorActionPacket(session, action, arg, value)` est appelé par
  `AntennaBridgeMessages`, `PhoneWebScreen`, `OperatorPanelScreen`, deux essais JUnit, `AppliAntenneGameTests` et
  `PanneauOperateurGameTests`. Le constructeur court à quatre arguments prévu par le plan est donc indispensable, et les
  écrans qui agissent au nom de la ville doivent passer par le constructeur long.

## F2. Un écouteur `LOWEST` de `BlockEvent.BreakEvent` : établi

`ForgeHooks.onBlockBreakEvent` (lu dans le jar de sources) poste l'événement dans tous les modes, créatif compris, et
`ServerPlayerGameMode.destroyBlock` s'arrête s'il est annulé. Sonde jetable (GameTest, jamais commitée), en survie puis
en créatif : bris annulé par un écouteur `LOW`, le témoin `LOWEST` (sans `receiveCanceled`) ne reçoit rien et le bloc
reste ; bris libre, il le reçoit une fois et le bloc part.

Réserve : `Item.onBlockStartBreak` peut encore retenir le bloc **après** l'événement (objet d'un autre mod). Aucun objet
du pack n'a été vérifié sur ce point.

## F3. Qui pilote les deux panneaux : liste

| Pilote | Panneau | Au nom de la ville ? |
|---|---|---|
| `MaireElectriciteGameTests` (prix posé par le maire) | électricité | **oui** (tâche 2/5 : motif) |
| `PanneauOperateurGameTests` (tarif réglé par le maire, cartes refusées au maire) | antenne | **oui** pour le tarif (tâche 2/5) |
| `PosteGameTests` (caisse), `RaccordementGameTests` | électricité | non (fondateur ; le maire n'y agit que sur les blocs) |
| `AppliAntenneGameTests`, JUnit `AntennaBridgeMessagesTest`, `OperatorViewTest`, `OperatorPanelLayoutTest` | antenne | non |
| `E2eElectricite`, `E2eTelephone`, `TelephoneShots`, `FilmEconomie`, `DemoVisuels` | les deux | non (le fondateur chez lui) |
| `wiki/ScenesEconomie`, `wiki/ScenesTelephone` | les deux | non (fondateur) |

Méthode : recherche des quatre noms (écrans et paquets) dans `src/devcontent` et `src/test`, puis lecture des usages
d'un maire. Rien dans `tools/` ni dans `wiki/tools/`.

## F4. Les chemins du maire sur le réseau d'un autre : **faux**, deux chemins manquaient

La liste annoncée (panneaux de poste et d'antenne, jumelage, bascule, bris) est juste pour ce qu'elle cite, et le
guichet (`AntennaRules.mayTakeTill` : fondateur ou équipe), les cartes SIM (`mayManageCards` : fondateur) et l'antenne
principale lui sont bien fermés ; l'appli Antenne n'ouvre que son propre opérateur (`byFounder`). Mais il peut aussi :

1. **reposer le matériel d'un autre** : l'objet d'un poste ou d'une antenne démonté reprend son réseau
   (`PowerStationBlock.setPlacedBy`, `AntennaBlock.setPlacedBy`, ouverts à `mayManage`) ;
2. **fonder au nom d'un autre** : sur le poste ou l'antenne neufs qu'un joueur vient de poser, le maire qui valide la
   fondation fait naître le réseau au nom du poseur (`PowerStationBlock.found`, `AntennaBlock.found`).

Conséquence (plan corrigé) : quatre gestes ajoutés à la fin de `FieldGesture` (`PLACE_STATION`, `PLACE_ANTENNA`,
`FOUND_SUPPLIER`, `FOUND_OPERATOR`). La pose est un geste de bloc (l'ingénieur n'inscrit rien) ; la fondation se fait au
panneau (le grade de maire prime).

Autre écart : le client connecté n'apprend **rien** d'une bascule ni du jumelage ou du bris d'un disjoncteur (le plan
supposait qu'il recevait déjà l'avis du geste). Il est donc prévenu pour ces gestes-là.

## F5. Protocole réseau : établi

`BenchNetwork.PROTOCOL` vaut `"25"` sur `724146d` et sur `origin/main` au 11/12. Pendant les tâches 0 et 1, le lot police P2 a pris `"26"`. La tâche qui ajoute `reason` prend la
valeur libre suivante au moment de son rebase, et corrige les lectures des bancs (liste de la leçon sur le protocole dans
`tasks/lessons.md`). Les tâches 0 et 1 ne changent aucun paquet.
