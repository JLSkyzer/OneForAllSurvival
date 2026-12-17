# Cahier des charges : le casino

> **Archivé le 17/12/2026** : lots C1 à C8 livrés. Changements demandés par Killian après l'écriture, qui
> l'emportent sur ce texte : plusieurs joueurs misent ensemble, la roulette et le blackjack partent seuls 60 à
> 80 s après la première mise (et non 30 s), les mises se voient sur les tables. Essais en jeu restants :
> [la liste](../../../a-tester-par-killian.md).

Date : 2026-11-11. Statut : en attente de validation par Killian.

Killian a demandé le 2026-11-11 une grande table de roulette de casino, avec une roue et une bille animées
qui tombent sur le vrai résultat. Il a fixé le fonctionnement de l'argent : des jetons achetés à un PNJ,
un coffre du casino qui garde les pièces, un PNJ qui rachète les jetons, et un statut casino donné par
commande. Le même jour, il a ajouté une table de blackjack, un duel de dés et une machine à sous
(features 118 à 120), la liaison des blocs au coffre par la pose, et une alerte de trésorerie avec
envoi sur Discord (feature 121), puis la triche des jeux et son contrôle par la police (features 122
et 123). Ses réponses sont regroupées en section 9.

L'argent passe par le [cahier de l'économie](2026-11-08-economie-design.md), qui reçoit ici deux
exceptions : le coffre du casino comme rangement de pièces, et les PNJ du casino.

## 1. Pourquoi

Un casino donne à la ville un lieu de sortie, une activité du soir et un commerce pour son exploitant.
La roulette est le jeu le plus lisible : tout le monde voit la bille tourner et tomber.

**Critère de réussite : un joueur achète des jetons, mise à la table, voit la bille tomber sur le numéro
que le serveur a tiré, revend ses jetons, et à aucun moment de l'argent n'est créé ou perdu en dehors du
coffre du casino.**

## 2. Objectifs et limites

### Objectifs
- Une **roulette européenne** jouable à plusieurs, en jetons.
- Une **animation fidèle** : la roue et la bille tombent exactement sur le résultat tiré par le serveur,
  et tous les joueurs voient le même lancer.
- Un circuit d'argent **fermé** : les pièces des jetons vont dans le coffre du casino, et le rachat des
  jetons en sort.

### Hors périmètre
- **Le poker et les autres jeux** : plus tard.
- **La fabrication** des tables : elles ne se fabriquent pas.
- **Les mises en pièces** à la table : on ne mise qu'en jetons.

### Ce qui serait un échec, même si tout fonctionne
- Un résultat que l'on peut prévoir ou influencer depuis le jeu d'un joueur.
- Une animation qui montre un numéro différent du résultat payé.
- Des pièces créées par le casino, ou perdues entre le PNJ et le coffre.
- Des jetons vendus sans que leur prix arrive dans le coffre.

### Règle de conception
Le casino **ne crée jamais de pièces**. Les jetons ne sont pas de l'argent : ils sont une promesse du
casino, payée par le coffre au rachat.

## 3. Contraintes techniques

- **Le résultat** est tiré par le serveur avec un générateur aléatoire sûr, au moment du lancer, avant
  toute animation. Le jeu des joueurs ne reçoit que de quoi la dessiner.
- **L'animation** se calcule à rebours chez chaque joueur à partir de trois valeurs envoyées par le
  serveur : le numéro gagnant, l'heure de départ du lancer et une graine (vitesse de départ, nombre de
  tours). Tous les joueurs voient donc le même lancer, et un joueur qui arrive en cours de lancer le
  reprend au bon moment.
- **Les gains** sont payés par le serveur selon le numéro tiré, jamais selon ce qu'un joueur a vu.
- **Les modèles** viennent de Blender, en OBJ, chargés par le chargeur OBJ de Forge. Le format OBJ ne
  contient pas d'animation : la roue et la bille sont des pièces séparées, animées par le code.
- Les PNJ et le coffre suivent les règles des PNJ et des coffres de l'économie : invulnérables, contenu
  gardé par le serveur, registre plafonné.

## 4. Socle

### Le statut casino
- C'est un **statut bonus** qui s'ajoute au métier, comme celui de maire. Plusieurs joueurs peuvent
  l'avoir, et chacun est rattaché à **un coffre de casino** précis.
- L'équipe du serveur le donne et le retire par commande. Exemple de syntaxe, à confirmer au lot :
  `/casino statut add <joueur> <casino>` et `/casino statut remove <joueur> <casino>`.
- Il donne accès au **coffre** de son casino et le droit de régler les **mises** de ses tables.

### Relier un bloc à son coffre
Chaque bloc de jeu (table de roulette, de blackjack, de dés, machine à sous) travaille avec **un** coffre
de casino. La liaison se fait **à la pose**, sans commande (demande de Killian) :
- **Un joueur au statut casino** pose le bloc : il est relié directement au coffre de son statut.
- **Un membre de l'équipe sans statut** (opérateur, créatif) fait d'abord **accroupi + clic droit sur le
  coffre** : le coffre est retenu (« Coffre sélectionné : Casino du Port »). Le prochain bloc de jeu qu'il
  pose y est relié. La sélection dure jusqu'à la déconnexion ou une nouvelle sélection.
- Sans statut ni coffre sélectionné, la pose est **refusée** avec un message qui explique quoi faire.
- Le bloc affiche le nom de son casino dans son infobulle. Seule l'équipe peut le relier à un autre
  coffre, en le cassant puis en le reposant.
- Les PNJ suivent la même règle : la commande d'apparition prend le coffre sélectionné si aucun casino
  n'est donné.

### Le circuit de l'argent

```
Pièces du joueur → PNJ vendeur → Coffre du casino → PNJ racheteur → Pièces du joueur
                        ↓                                   ↑
                     Jetons → Table de roulette → Jetons gagnés
```

## 5. Features

La numérotation prolonge celle du cahier du maire.

**110. Coffre du casino.**
- C'est un bloc posé par l'**équipe du serveur**. Il est **incassable** pour tout le monde sauf l'équipe.
- Il porte le **nom du casino** (« Casino du Port »), qui sert à y relier les PNJ et les tables. On peut
  avoir plusieurs casinos, chacun avec son coffre.
- Il ne contient **que des pièces**. Il s'ajoute aux rangements autorisés de l'économie (feature 84).
- Seuls les joueurs au **statut casino** de ce casino et l'équipe l'ouvrent. Ils peuvent y déposer ou y
  prendre des pièces, et chaque mouvement s'inscrit à son **registre**.
- Son contenu est gardé par le serveur : les PNJ y paient et y encaissent même si la zone n'est pas
  chargée.

**111. Jeton de casino.**
- C'est un **objet**, qui s'empile par 64. Il ne se fabrique pas : il s'achète au PNJ vendeur (112).
- Son **prix** est de **1 pièce d'argent** (10 cuivres), choix de Killian, réglable en config.
- **Trois valeurs** (choix de Killian du 2026-11-11) : jetons de **1**, **5** et **25**, de couleurs
  différentes, valant 1, 5 et 25 pièces d'argent. Le PNJ vendeur rend la monnaie en jetons, et le PNJ
  racheteur reprend toutes les valeurs. Aux jeux, on mise en mélangeant les valeurs, et les gains sont
  payés avec le moins de jetons possible.
- Ce n'est **pas de l'argent** : on le range partout, dans un coffre ou un sac, et il se vole comme
  tout objet (choix de Killian).
- Un même jeton vaut dans tous les casinos du serveur.

**112. PNJ vendeur de jetons.**
- L'équipe le fait apparaître par commande, en le **reliant à un coffre de casino** dès son apparition.
  Le coffre doit donc être posé avant. Exemple : `/casino pnj vendeur <casino>`.
- Il est invulnérable et immobile. Son nom et son apparence sont réglables.
- Le joueur choisit un nombre de jetons. Le PNJ prend les pièces dans l'inventaire (bourse comprise),
  rend la monnaie, puis **verse le paiement dans le coffre** relié et donne les jetons.
- L'échange est **tout ou rien** : si les pièces manquent, rien n'est pris ; si le versement au coffre
  échoue, l'achat est annulé et rien ne change.
- Chaque vente s'inscrit au registre du coffre.

**113. PNJ racheteur de jetons.**
- Même apparition, reliée au même coffre : `/casino pnj racheteur <casino>`.
- Il rachète les jetons **au prix de vente**. Les pièces sortent du coffre relié et vont dans
  l'inventaire du joueur.
- **Si le coffre ne peut pas payer**, la transaction est **annulée** en entier (choix de Killian) : aucune
  pièce ne sort du coffre et aucun jeton n'est pris. Le joueur lit « Le casino ne peut pas payer pour
  l'instant. », garde ses jetons et pourra revenir plus tard. Une **alerte de trésorerie** part
  (feature 121).
- Pas de rachat partiel : on ne paie pas la moitié des jetons avec ce qui reste dans le coffre.
- Chaque rachat s'inscrit au registre du coffre.

**114. Table de roulette.**
- C'est une **grande table** d'environ 3 × 2 blocs : un bloc principal dont le modèle déborde, entouré de
  blocs de collision invisibles. Le modèle vient de Blender (feature 116).
- Elle **ne se fabrique pas**. L'équipe la donne après un paiement en RP (choix de Killian). Elle est
  **reliée à un coffre de casino à la pose** (voir « Relier un bloc à son coffre »). Seule l'équipe la casse.
- Plusieurs joueurs jouent en même temps à la même table.
- **Mises** : le joueur ouvre le tapis et pose des jetons sur les cases. Les jetons misés quittent son
  inventaire tout de suite. Mises proposées :

  | Mise | Paie |
  |---|---|
  | Un numéro (plein) | 35 contre 1 |
  | Deux numéros voisins (cheval) | 17 contre 1 |
  | Une ligne de trois (transversale) | 11 contre 1 |
  | Quatre numéros (carré) | 8 contre 1 |
  | Une douzaine, une colonne | 2 contre 1 |
  | Rouge ou noir, pair ou impair, 1 à 18 ou 19 à 36 | 1 contre 1 |

  Sur le **0**, les mises simples (rouge, pair, 1 à 18…) sont perdues.
- **Le lancer est automatique** (choix de Killian) : quand au moins une mise est posée, un compte à
  rebours s'ouvre (30 s au départ, réglable). À sa fin, les mises sont fermées, la roue est lancée, et le
  résultat s'affiche puis les gains sont payés.
- **Gains** : versés en jetons dans l'inventaire du gagnant ; s'il est plein, ils tombent à ses pieds.
  Un joueur parti avant la fin retrouve ses gains à sa prochaine connexion.
- **Mises minimum et maximum** : réglées par un joueur au **statut casino** pour chaque table de son
  casino, dans des bornes fixées par l'équipe.
- Une mise refusée (hors bornes, mises fermées) rend les jetons.

**115. Animation synchronisée.**
- Au lancer, le serveur tire le numéro, puis envoie aux joueurs proches le numéro, l'heure de départ et
  une graine.
- Chaque jeu calcule :
  - la **roue**, qui tourne et ralentit jusqu'à l'arrêt ;
  - la **bille**, qui tourne dans l'autre sens sur le bord, ralentit, descend, touche un ou deux
    déflecteurs, puis tombe dans la case tirée et suit la roue.
- Le mouvement est calculé **à rebours** depuis la case d'arrivée : la bille tombe toujours dans la bonne
  case, quelle que soit la graine.
- Durée d'un lancer : environ 12 s (réglable). Le résultat s'affiche au-dessus de la table, puis les gains
  sont payés.
- Un joueur qui arrive pendant un lancer le reprend là où il en est.

**116. Modèles Blender.**
Trois objets séparés, exportés en OBJ, avec une seule texture :

| Objet | Contenu | Règle |
|---|---|---|
| Table | Bois, tapis et cases de mise : tout ce qui est fixe | 1 unité Blender = 1 bloc. |
| Roue | Le cylindre et ses 37 cases | Origine exactement sur l'axe de rotation. La case du **0** est alignée sur une direction de référence (l'avant de la table), pour que le code sache où est chaque case. |
| Bille | Une petite sphère | Origine au centre, peu de polygones. |

- Ordre des cases d'une roulette européenne, dans le sens de la roue : 0, 32, 15, 19, 4, 21, 2, 25, 17,
  34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26.
- Peu de polygones : la table est vue par plusieurs joueurs à la fois.

**117. Registre et suivi du casino.**
- Le registre du coffre note les ventes et les rachats de jetons, et les dépôts et retraits des joueurs au
  statut casino.
- Chaque lancer est noté : table, numéro tiré, total misé, total payé.
- Par commande, l'équipe lit pour chaque casino : le contenu du coffre, les jetons vendus et rachetés, et
  ce que la table a gagné ou perdu. Elle voit aussi la **valeur des jetons en circulation**, comparée au
  coffre : si elle dépasse le coffre, le casino ne pourra pas tout racheter.

**118. Table de blackjack.**
Demandé par Killian le 2026-11-11.
- Une table de 2 × 1 blocs, jusqu'à **5 joueurs** contre la **banque**, tenue par un **croupier
  automatique** (choix de Killian). Donnée par l'équipe, reliée au coffre à la pose, cassée par l'équipe.
- Une main :
  1. chaque joueur mise en jetons pendant un compte à rebours (20 s, réglable) ;
  2. la table distribue deux cartes à chacun et à la banque, dont une cachée ;
  3. chacun **tire**, **reste**, **double** (une carte de plus, mise doublée) ou **partage** une paire ;
  4. la banque retourne sa carte et **tire jusqu'à 17**, puis reste ;
  5. les gains sont payés en jetons.
- Gains : main gagnante **1 contre 1**, **blackjack** (as + figure ou 10 d'entrée) **3 contre 2**,
  égalité rendue. Pas d'assurance.
- Un **sabot de 6 jeux**, mélangé par le serveur et remélangé aux trois quarts. Les cartes sont tirées
  par le serveur ; les joueurs ne voient que les cartes retournées.
- Un joueur qui ne joue pas son tour dans le temps (15 s) **reste** automatiquement.
- Les cartes posées sur la table s'animent à la distribution, comme la bille de la roulette.

**119. Duel de dés.**
Demandé par Killian le 2026-11-11.
- Une table de dés, donnée par l'équipe et reliée au coffre à la pose. Deux joueurs s'affrontent
  **en 1 contre 1**.
- Le premier joueur pose sa mise ; le second doit mettre **la même mise** pour accepter le duel.
- Chacun lance **deux dés** ; le **plus grand total gagne** le pot. En cas d'égalité, on relance.
- Le casino prend une **commission** sur le pot (choix de Killian) : 5 % au départ, réglée par le statut
  casino dans des bornes de l'équipe. Elle va au coffre du casino ; le gagnant reçoit le reste.
- Les dés sont tirés par le serveur ; leur roulé sur la table s'anime pour tomber sur les faces tirées.
- Un duel accepté puis abandonné (déconnexion, 60 s sans lancer) est perdu par celui qui n'a pas lancé.

**120. Machine à sous.**
Demandé par Killian le 2026-11-11.
- Un bloc de 1 × 2 blocs de haut, donné par l'équipe et relié au coffre à la pose.
- Le joueur mise un nombre de jetons (bornes réglées par le statut casino) et tire le levier. **Trois
  rouleaux** tournent puis s'arrêtent un par un sur les symboles tirés par le serveur.
- Une table de gains en données associe chaque combinaison de symboles à un multiple de la mise.
- **Taux de retour moyen : 92 %** (choix de Killian, réglable par l'équipe). Le serveur pondère les
  symboles pour l'atteindre ; un test le vérifie sur un grand nombre de tirages.
- **Jackpot progressif** (choix de Killian) : une petite part de chaque mise (2 % au départ) alimente un
  jackpot affiché sur la machine, gagné par la combinaison la plus rare. Il repart d'un montant de départ
  réglable. Le jackpot est une **réserve en jetons de la machine**, comptée dans le suivi (feature 117).
- Les rouleaux s'animent et s'arrêtent sur le résultat déjà tiré.

**121. Alerte de trésorerie.**
Demandé par Killian le 2026-11-11, pour que l'équipe et les gérants puissent réagir en RP.
- **Ce qui la déclenche** :
  1. un rachat annulé parce que le coffre ne peut pas payer (feature 113) ;
  2. la valeur des jetons en circulation qui dépasse le contenu du coffre (feature 117) : c'est une
     alerte **préventive**, avant qu'un joueur soit bloqué (choix de l'auteur).
- **Qui est prévenu** :
  - les joueurs au **statut casino** de ce casino, qui le gèrent ;
  - le **maire** ;
  - l'**équipe** du serveur (opérateurs de niveau 2 et plus).
- **Comment** :
  - un joueur connecté reçoit un message en jeu, et une notification sur son téléphone s'il en a un ;
  - un joueur déconnecté la lit à sa prochaine connexion ;
  - l'alerte s'inscrit au **registre** du coffre, et la commande de suivi de l'équipe la montre.
- **Ce qu'elle dit** : le casino, ce qui manquait pour payer, le contenu du coffre, la valeur des jetons
  en circulation, le joueur refusé et l'heure. Exemple : « Casino du Port : rachat de 40 jetons refusé à
  Léo. Il manque 120 cuivres. Coffre : 280 cuivres, jetons en circulation : 1 900 cuivres. »
- **Pas d'avalanche** : pour un même casino, la première alerte part tout de suite. Les suivantes sont
  regroupées dans un rappel toutes les 10 minutes (réglable) tant que le coffre reste à court. Quand le
  coffre couvre de nouveau un rachat, un dernier message annonce « Trésorerie rétablie ».

**Bonus : envoi sur Discord.**
- L'équipe peut recevoir les mêmes alertes sur un salon Discord, par un **webhook** (demande de Killian).
- L'adresse du webhook est rangée dans un **fichier du serveur seulement**, par exemple
  `config/oneforall/alertes-discord.json`. Exemple de contenu :

  ```json
  {
    "actif": true,
    "url": "",
    "mention": "",
    "evenements": ["rachat_refuse", "jetons_au_dessus_du_coffre", "tresorerie_retablie"]
  }
  ```

  - `url` vide : rien n'est envoyé. Le fichier est créé vide au premier lancement.
  - `mention` : un rôle Discord à mentionner, facultatif.
- **Ce n'est pas une config Forge de type serveur** : Forge envoie ces configs aux joueurs à la
  connexion, et l'adresse fuiterait. Le fichier n'est lu que par le serveur, n'est jamais envoyé aux
  joueurs et n'est jamais écrit dans les journaux. À vérifier au lot : le comportement exact de la
  synchronisation des configs de Forge 1.20.1.
- L'adresse d'un webhook permet à n'importe qui de poster sur le salon : elle ne va **jamais** dans le
  dépôt Git, qui est public.
- L'envoi se fait **hors du fil principal du serveur**, avec un délai maximal court : Discord lent ou en
  panne ne fait jamais ramer le jeu. Un échec est noté une fois dans le journal du serveur, sans
  l'adresse, et l'alerte en jeu part quand même. Les limites de débit de Discord sont respectées.
- Le message reprend le contenu de l'alerte en jeu, avec la position du coffre.
- Une commande de l'équipe envoie un message d'essai, et une autre relit le fichier sans redémarrer.
  Exemple : `/casino alertes test` et `/casino alertes recharger`.
- Le même fichier pourra servir plus tard à d'autres alertes du serveur.

**122. Triche des jeux.**
Idée d'un joueur, retenue par Killian le 2026-11-11, à condition que la police puisse la détecter
(feature 123).
- **Seul un gérant** (statut casino) peut truquer, et seulement les jeux reliés à son casino (choix de
  Killian). L'équipe du serveur le voit et l'annule par commande.
- C'est un **réglage secret** (choix de Killian), sans objet à poser : un onglet caché du menu de réglage
  du jeu, que seuls les gérants de ce casino voient.
- **Au choix du tricheur** (choix de Killian), le réglage favorise :
  - **le casino** : la maison gagne plus souvent ;
  - **un joueur désigné** : ce joueur gagne plus souvent, par exemple un complice.
- **La force** se règle sur trois niveaux : léger, moyen, fort (choix de l'auteur). Un jeu truqué
  léger est difficile à repérer, un jeu truqué fort se voit vite dans les chiffres.
- Ce que le réglage change, jeu par jeu :

  | Jeu | En faveur du casino | En faveur d'un joueur |
  |---|---|---|
  | Roulette | Le tirage évite plus souvent les numéros qui paient le plus | Les mises du joueur tombent plus souvent |
  | Blackjack | La banque reçoit de meilleures cartes | Le joueur reçoit de meilleures cartes |
  | Duel de dés | Sans objet : le casino ne joue pas | Le joueur fait de plus gros totaux |
  | Machine à sous | Le taux de retour baisse (jusqu'à 70 % en fort) | Le joueur gagne plus souvent |

- Le résultat reste **tiré par le serveur avant l'animation**, et l'animation tombe toujours dessus. Rien ne
  se voit à l'écran : seule la répartition des résultats change.
- **Chaque changement du réglage laisse une trace** que le gérant ne peut pas effacer : qui, quand, quel
  sens, quelle force. L'équipe la lit par commande, et le contrôleur d'équité la révèle (feature 123).
- Remettre le jeu en normal juste avant un contrôle ne suffit pas : la trace reste, et les chiffres des
  parties passées aussi.

**123. Contrôleur d'équité.**
Demandé par Killian le 2026-11-11 : la police doit pouvoir contrôler qu'un jeu n'est pas truqué.
- C'est un **outil** fabriqué à l'**établi de policier**. Seul un policier s'en sert, avec le
  contournement de l'équipe du serveur.
- Clic droit sur un jeu du casino : le contrôle dure quelques secondes, puis un rapport s'affiche
  (choix de Killian : outil et statistiques) :
  1. **Le réglage** : normal, ou truqué, avec le sens, la force, le gérant qui l'a changé et la date.
     L'historique des changements des 30 derniers jours est listé, même si le jeu est revenu en normal.
  2. **Les chiffres** : le taux de retour réel du jeu sur ses 500 dernières parties, comparé au taux
     normal, avec un verdict : « dans la normale », « écart suspect » ou « écart anormal ». Le seuil est
     calculé pour qu'un jeu honnête ne soit presque jamais déclaré anormal par malchance.
  3. **Les joueurs qui gagnent trop** : ceux dont les gains sur ce jeu sortent nettement de la normale,
     pour repérer un complice.
- Le rapport peut être **remis en preuve** : il devient un objet, un procès-verbal, qui se range au
  dossier et se joint au casier comme les autres preuves du policier.
- Chaque contrôle s'inscrit au **journal des actions de police**. Les gérants du casino sont prévenus
  qu'un contrôle a eu lieu, sans voir le rapport.
- Le contrôle ne change rien au jeu : il ne remet pas le réglage en normal. Les suites sont du RP :
  amende, retrait du statut casino par l'équipe, fermeture.

## 6. Branchements

| Avec | Branchement |
|---|---|
| Économie | Le coffre du casino s'ajoute aux rangements de pièces autorisés (feature 84). Les deux PNJ du casino sont les seuls PNJ qui manient des pièces (le PNJ changeur, feature 80, a été retiré le 2026-11-15). Le casino ne crée ni ne détruit de pièces. |
| Policier | Les jetons se fouillent et se confisquent comme tout objet. Le contrôleur d'équité (123) s'ajoute aux recettes de l'établi de policier, et son procès-verbal aux preuves. |
| Maire | Prévenu des alertes de trésorerie (feature 121). Une taxe sur le casino pourra s'ajouter plus tard. |
| Téléphone | Les alertes de trésorerie arrivent en notification sur le téléphone des gérants et du maire. |
| Wiki | Une fiche par feature, chapitre « Casino ». |

## 7. Découpage conseillé

| Lot | Contenu | Ce qu'il prouve | Après |
|---|---|---|---|
| C1 | 110, 111, 112, 113, statut casino, 117 (registre), 121 (alerte en jeu) | On achète et revend des jetons, et le coffre garde l'argent | Lot E1 de l'économie |
| C2 | 114 sans animation (résultat affiché) | On mise, on gagne, on perd, et les comptes tombent juste | C1 |
| C3 | 115, 116 | La bille tombe sur le bon numéro, pour tous les joueurs | C2 et les modèles Blender |
| C4 | 118 | On joue au blackjack contre une banque automatique | C2 |
| C5 | 119 | Deux joueurs se défient aux dés, et le casino prend sa part | C1 |
| C6 | 120 | La machine à sous rend 92 % en moyenne et son jackpot grossit | C1 |
| C7 | 121 (envoi sur Discord) | L'équipe reçoit les alertes de trésorerie sur Discord | C1 |
| C8 | 122, 123 | Un gérant truque un jeu, et un policier le prouve | C2 à C6 pour les jeux concernés, lot P1 du policier |

## 8. Vérification

- **Lancement réel obligatoire à chaque lot**, avec au moins deux clients au lot C3.
- **GameTests** pour les règles :
  - acheter des jetons verse exactement leur prix au coffre, et le registre le note ;
  - un achat sans assez de pièces ne prend rien ;
  - un rachat paie depuis le coffre au prix de vente ;
  - un rachat que le coffre ne peut pas payer est annulé en entier : le coffre et les jetons du joueur
    n'ont pas bougé ;
  - ce rachat annulé prévient les gérants, le maire et l'équipe, et un gérant déconnecté le lit à sa
    connexion ;
  - dix rachats refusés de suite ne donnent qu'une alerte, puis un rappel regroupé ;
  - avec une adresse de webhook vide, rien n'est envoyé ; avec une adresse injoignable, le jeu ne ralentit
    pas et l'alerte en jeu part quand même ;
  - l'adresse du webhook n'apparaît ni dans les journaux, ni dans ce qui est envoyé aux joueurs ;
  - un joueur sans statut casino ne peut pas ouvrir le coffre, et personne ne le casse sauf l'équipe ;
  - un PNJ ne peut pas apparaître sans coffre relié ;
  - chaque type de mise paie le bon multiple, et le 0 fait perdre les mises simples ;
  - une mise hors bornes est refusée et ses jetons rendus ;
  - sur 100 000 lancers simulés, chaque numéro sort environ une fois sur 37 ;
  - le numéro dessiné en fin d'animation est toujours le numéro tiré, pour toute graine ;
  - un bloc posé par un joueur au statut casino est relié à son coffre ; un opérateur sans statut doit
    d'abord sélectionner un coffre ; sans coffre, la pose est refusée ;
  - au blackjack, la banque tire jusqu'à 17, un blackjack paie 3 contre 2, et une égalité est rendue ;
  - aux dés, le pot est payé au plus grand total moins la commission, versée au coffre ; une égalité
    relance ;
  - sur 1 000 000 de tirages simulés, la machine à sous rend 92 % à un point près, jackpot compris ;
  - un joueur sans statut casino, ou gérant d'un autre casino, ne voit pas le réglage secret ;
  - sur un grand nombre de tirages simulés, chaque sens et chaque force de triche donne l'écart prévu, et
    l'animation tombe toujours sur le résultat tiré ;
  - le contrôleur d'équité révèle un réglage truqué, et l'historique d'un jeu remis en normal ;
  - sur 1 000 jeux honnêtes simulés, presque aucun n'est déclaré « écart anormal » ; un jeu truqué
    moyen l'est sur ses 500 dernières parties ;
  - seul un policier se sert du contrôleur, et chaque contrôle s'inscrit au journal de police.
- **Scénario d'acceptation** : l'équipe pose le coffre, y met des pièces, fait apparaître les deux PNJ et
  donne une table ; deux joueurs achètent des jetons, misent, regardent le même lancer, et l'un gagne ;
  ils revendent leurs jetons ; le coffre a exactement changé de la différence entre jetons vendus et
  rachetés.

## 9. Décisions et choix

### Décisions de Killian (2026-11-11)
- Un jeton coûte **1 pièce d'argent**.
- Les **tables ne se fabriquent pas** : l'équipe les donne après un paiement en RP.
- On joue avec des **jetons de casino**, achetés à un **PNJ**.
- Un **coffre du casino**, posé par l'équipe et **incassable**, garde l'argent.
- Un **statut casino**, donné par commande, ouvre ce coffre.
- Le **PNJ est relié au coffre** à son apparition : on pose le coffre d'abord, puis le PNJ.
- Le paiement des jetons doit **arriver dans le coffre**.
- Un **autre PNJ rachète** les jetons.
- Le lancer est **automatique**.
- Les **mises minimum et maximum** sont réglées par le statut casino.
- Un rachat que le coffre ne peut pas payer est **annulé**, et les gérants, le maire et l'équipe sont
  prévenus.
- En bonus, l'équipe reçoit ces alertes sur **Discord** par un webhook réglé dans un fichier du serveur.
- Les jeux **peuvent être truqués**, par le **gérant seulement**, par un **réglage secret**, en faveur du
  casino ou d'un joueur au choix. La police contrôle avec un **outil** qui révèle le réglage et compare
  les **statistiques** du jeu à la normale.
- Les jetons se **rangent partout**.
- Un joueur au statut casino est **relié à un coffre** ; ce qu'il pose s'y relie seul. Un membre de
  l'équipe sans statut fait **accroupi + clic droit sur le coffre** avant de poser.
- Rachat **au prix de vente, sans frais** (2026-11-11).
- Jetons de **1, 5 et 25** (2026-11-11).
- Trois jeux en plus : **blackjack** à croupier automatique, **duel de dés** avec une petite commission,
  **machine à sous** à jackpot progressif et taux de retour de 92 %.

### Choix faits par l'auteur du document
Ces choix n'ont pas été validés par Killian et peuvent être contestés :
- roulette européenne à un seul 0, et mises simples perdues sur le 0 ;
- table de 3 × 2 blocs ;
- compte à rebours de 30 s et lancer de 12 s ;
- un même jeton pour tous les casinos ;
- plusieurs casinos possibles, chacun avec son coffre ;
- une alerte préventive quand les jetons en circulation dépassent le coffre ;
- un rappel regroupé toutes les 10 minutes plutôt qu'une alerte par rachat refusé ;
- trois forces de triche, et un plancher de 70 % pour la machine à sous truquée ;
- une trace ineffaçable des changements du réglage secret, gardée 30 jours ;
- un contrôle sur les 500 dernières parties, et un procès-verbal remis en preuve ;
- les gérants prévenus d'un contrôle, sans voir le rapport.

## 10. Questions ouvertes

Aucune pour l'instant.
