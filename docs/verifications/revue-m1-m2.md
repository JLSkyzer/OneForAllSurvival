# Revue critique des lots Médecin M1 et M2 (09/12/2026)

Consigne de Killian (09/12) : à la fin de chaque lot, regarder le lot en jeu, s'auto-critiquer, trouver les défauts et ce
qui manque, corriger sans demander. Méthode : images des essais réels déjà pris (M1 : `frames-soin`, `frames-bandage`,
`frames-blesse`, `frames-convalescence` ; M2 : `frames-aterre`, `frames-repere`, `frames-defib`, `frames-diagnostic`,
`frames-reel`), regardées une à une aux deux tailles (1280x720, interface 320x240), puis relecture du code des messages
et des sons ; deux clients réels rejoués après correction (`frames-revue-reel`, `frames-revue-repere`). Pas de film :
des séries de captures (le film du lot reste à la charge du film par métier).

## Défauts trouvés et corrigés (un test chacun)

| # | Défaut vu | Correction | Preuve |
|---|---|---|---|
| 1 | Le bandeau « À terre » est dessiné par-dessus le chat et se posait juste au-dessus des barres : dès 3 lignes de chat il les cachait, alors qu'un joueur à terre parle | Bandeau remonté sous la silhouette de First Aid et au-dessus d'un chat plein (`CHAT_CLEAR`, `TOP_CLEAR`) | JUnit `leBandeauLaisseLeChatLibreQuandOnADeLaPlace` (rouge vu sous mutation) ; client `frames-revue-reel/1280x720-a2-a-terre-chat-plein.png` : dix lignes de chat lisibles sous le bandeau ; à 320x240 le chat plein touche le bas du bandeau de quelques pixels (interface trop basse, accepté) |
| 2 | Repère « derrière soi » ou aux pieds posé sur la barre d'objets et la faim, texte caché | `MarkerProjection.place(..., bottomMargin)` : bas réservé de 72 px | JUnit `derriereSoiLIconeResteAuDessusDeLaBarreDObjets`, `uneDiagonaleVersLeBasToucheLeBasReserve` (rouges vus) ; image `frames-revue-repere/1280x720-e-derriere-un-mur.png` |
| 3 | À 20 repères, icônes et noms empilés sur les bords, illisibles | Les 8 plus proches seulement (`MarkerSpacing.MAX_DRAWN`), boîtes écartées (`MarkerSpacing.separate`) | JUnit `MarkerSpacingTest` (3 rouges vus) ; image `frames-revue-repere/fps-20-reperes.png` : plus aucun chevauchement |
| 4 | Aucun son dans tout le métier : ni chute, ni relevage, ni choc du défibrillateur, ni fin de soin | `MedicalSounds` (sons du jeu, joués à l'endroit du patient) | GameTests `SonsMedecinGameTests` (4 tests, un témoin reçoit les paquets de son ; rouges vus sous mutation : « [entity.player.hurt] » seul) |
| 5 | Aucun message quand le monde laisse « blessé » (seule l'icône) ni à la guérison | Messages de chat `wounded.begin` (une fois, avec ce que ça change et « la tête et le torse d'abord ») et `wounded.end` | GameTest `leBlesseEnEstPreveniUneFois` (rouge vu sous mutation) |

## Constats sans défaut du jeu

- Bandeau « 19 s » resté à 4:45 (tâche 8) : artefact du mode d'essai, qui ramène le temps par `DownedState.put` sans
  repasser par le réglage ; en jeu le temps vient de `downedSeconds` à la mise à terre. Non corrigé, sans objet.
- Grandes surfaces blanches de l'image « relevé » à 1280x720 (tâche 8) : non reproduites au rejeu (`frames-revue-reel`),
  aucune entité à moins de 4 blocs au relevé (journal du mode d'essai). Cause non établie ; hypothèse : joueur d'essai sans
  peau chargée vu de très près. Aucun lien avec le mod établi.
- Le message de chute « Vous êtes à terre… » apparaît en triple dans `frames-diagnostic` : les trois captures
  remettent le même joueur à terre, un seul message par mise à terre en jeu.

## Non appliqué ou non traité

- Retour à l'agresseur quand son coup met à terre ou « achève » : le son de chute l'atteint s'il est à portée ; aucun
  message ajouté (la trace est cachée par décision de Killian du 11/11, feature 57 de la police).
- Joueur mis à terre en plein vol d'élytres ou en dormant : non rejoué, non corrigé.
- Convalescence au lit d'hôpital (Q5) : reportée au lot M6 par Killian.
- Garde-fou au délai réel de 5 minutes en client réel : toujours prouvé par GameTest seulement (20 s au client, 5 s à l'E2E).
- Alerte perdue au retrait du rôle : non rejouée en client réel.
- Pas de film : captures seulement.
