# Vérification du lot C3 du casino : roue, bille et modèles Blender (115 et 116), 17/12

Base `origin/main` c594e127. Protocole réseau **41**, paquet 142 (`RouletteSpinPacket`). Aucun jar, aucun film.

## Essais (mini PC, lanceur à verrou)

| Essai | Résultat | Heure de lecture |
|---|---|---|
| `compileJava`, `compileDevcontentJava`, `compileTestJava`, JUnit `dev.oneforallsurvival.casino.*` | 228 essais, 0 échec (dont 5 de `RouletteWheelTest`) | 01:40 |
| GameTests de l'espace `casino` | 101 sur 101 | 02:13 |
| E2E casino seul (`E2E_CASINO_SEULE`), serveur avec le pack et vrai client | premier passage 60 PASS, 0 FAIL ; relance 7 PASS, 0 FAIL | 02:44 |
| Banc à deux vrais clients `duo-casino` | Robin TOUT PASSE (32 images, 98 pas) ; Maelle TOUT PASSE (25 images, 87 pas), après rebase sur c594e127 | 04:32 |
| `check_wiki.py` et `--versions` | 0 erreur, 0 avertissement | 03:25 |
| `shoot_wiki.py` | 307 pages, 0 défaut | 03:30 |

Un premier passage du banc (02:47) a échoué chez les deux clients : la place de la roulette était lue avant d'être connue
dans les nouveaux pas (`NullPointerException`). Corrigé. Un passage après le rebase (03:58) a échoué à la machine à sous :
après la vue de la roue, a était reposé là où b vient ensuite se placer, et b lui masquait la machine selon l'ordre
d'arrivée. Chacun revient maintenant à la place que la scène lui avait donnée ; rejoué en entier.

## Prouvé

- La bille finit sur le numéro tiré pour les 37 numéros et 300 graines (JUnit).
- Deux clients, même lancer (passage de 03:17, graine -420835902, tiré 17) : à 90, 150, 206 et 266 tics, roue et bille au même endroit (au
  premier relevé, un tic d'écart entre les deux) ; bille posée dans la case du 17 et « 17 noir » au-dessus chez les deux.
- Le tapis ne dit pas le numéro pendant le roulé (GameTest et E2E).
- Modèles chargés et dessinés en jeu (images du banc et du wiki, regardées).

## Non prouvé

- La fluidité à l'œil en mouvement continu : des images fixes à quatre instants, pas de vidéo.
- La tenue sous 20 tics par seconde (rattrapage progressif de l'âge) : non joué.
- Les orientations autres que celles des essais (nord pour le banc, sud pour le wiki), et le son (aucun, hors cahier).
- Un joueur qui arrive en cours : l'âge envoyé est essayé (GameTest), pas un second client qui entre pendant le roulé.

## Décisions du lot (à confirmer par Killian)

- 12 s de roulé (`spinSeconds`, 4 à 30) puis 6 s d'affichage (`resultSeconds`) avant le paiement.
- Le tapis ne montre le numéro qu'une fois la bille posée.
- La roue et la bille restent sur le dernier numéro ; envoi aux joueurs à moins de 64 blocs.
- Seuls les modèles de la roulette sont remplacés (feature 116) ; blackjack, dés et machine à sous gardent leurs gabarits.

## Relecture indépendante

Sous-agent en lecture seule, avant tout lancement. Trouvé et corrigé : variable inexistante dans `JoueurDeTest` ;
interblocage des drapeaux du banc ; lancers datés du futur par `hater` et les scènes du wiki ; saut de la bille sous
20 tics par seconde ; portée d'envoi (48) plus courte que la portée de rendu (64).

## Suite du 17/12 : le 0 caché, la bille presque immobile, la vidéo

**Le 0 caché.** La case du 0 commençait à 0,2 pixel de bloc du bord de la cuve, haute de 3,7 pixels au-dessus du tapis :
vu de biais, le rebord la cachait. Le tableau de mise commence maintenant à 3,7 pixels de la cuve (0 élargi, numéros
resserrés, rien sous la bande de cuir) ; `roulette_texture.py` refuse une disposition qui revient dessus. Seule la texture
change : les modèles restent dans leur emprise de 3 sur 2 blocs.

**La bille presque immobile.** Trouvé en préparant la vidéo : calculée par rapport à la roue, sa vitesse s'annulait dans la
salle à partir de la moitié du lancer (elle semblait arrêtée sur le rebord). Elle ralentit maintenant au carré et non au
cube, et la roue fait 2 à 3 tours au lieu de 3 à 4 : jusqu'à sa descente, la bille recule d'au moins 3 degrés par tic
(`surLaPisteLaBilleResteVisiblementAContresensDeLaRoue`, 2 000 graines).

**Essais.** JUnit `casino.roulette.*` : 41 sur 41 (05:36). Vrai client, mise sur le 0 par l'écran : 31 misés, 900 reçus
(scène `casino:film-roulette`, 05:53). `check_wiki.py` et `--versions` : 0 erreur.

**Vidéo.** `Videos\Lost Island - Films\Casino - la roulette.mp4`, 46,8 s, 1280 x 720 à 30 images/s, sans son, tournée en
solo (un joueur). `./gradlew runWikiStudio -PwikiSeul=casino:film-roulette`, puis ffmpeg. Aucune image recopiée par
retard. Âge du lancer relevé à chaque image : sur 294 écarts, 274 entre 0,5 et 0,85 tic (0,67 attendu), le plus grand
1,1 ; une gigue légère, sans saut. Montage en coupes franches : environ 2 s du lancer manquent au passage en gros plan.

**Non prouvé** : la fluidité chez Killian (mesurée sur le mini PC, à cadence du film) ; la vidéo à deux joueurs.
