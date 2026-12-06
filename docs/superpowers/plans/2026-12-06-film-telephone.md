# Film de présentation du téléphone (deux points de vue)

Demande de Killian : une vidéo pour la communauté de Lost Island RP qui montre tout le téléphone, avec les deux joueurs
(Robin = a, Maelle = b), tourné par les vrais clients du banc `tools/minecraft/deux-clients.ps1`. Durée visée : 3 à 5 minutes.

## Principe

Le film n'est pas rejoué : on filme **les scénarios de vérification existants** (`TelephoneShots`, modes `duo`, `duo-echo`,
`duo-ombre`, `duo-store`, `duo-abonnement`), qui font déjà tous les gestes par de vrais clics, chacun sur son client.

- Nouveau réglage `-PtelephoneShotsFilm` (développement seulement) : chaque client écrit, pendant tout le scénario, une suite
  d'images à 30 par seconde (`FilmPrise`, sans légende, curseur dessiné au point du dernier clic) dans
  `<frames>/film/`, et `plans.csv` y note la première image de chaque pas du scénario (nom du pas = repère de coupe).
- Après chaque lancement, les deux dossiers `film` sont rangés dans `art/films/telephone-presentation/<mode>-a|b/`
  (dossier non suivi par Git, le banc efface `frames-duo` au lancement suivant).
- Montage (ffmpeg 9.0.2, hors du PATH) : pour chaque scène, une plage de pas de a et une de b, mises côte à côte
  (2 x 960 x 540 dans une image de 1920 x 1080), la plus courte tenue sur sa dernière image, titre de scène et noms des
  joueurs dessinés par le montage ; cartons titre ; assemblage ; une version allégée pour Discord au besoin.
  Réutilise l'idée de `tools/bande-annonce-montage.ps1` (coupes des passages figés `freezedetect`, encodage x264).

## Scènes (une action visible chacune)

| # | Scène | Source (mode, pas) | Côté A (Robin) | Côté B (Maelle) | Durée |
|---|---|---|---|---|---|
| 1 | Carton d'ouverture | montage | titre, noms | | 5 s |
| 2 | Première ouverture et réglages | duo, `duo-op` à `duo-configure` | assistant, code, fond, carte SIM glissée | idem | 20 s |
| 3 | Réseau et antenne | duo, `duo-scene` (antenne posée, barres) | barres de signal | barres de signal | 10 s |
| 4 | Le téléphone dans la main de l'autre | duo, `duo-porteur` | regarde b | regarde a | 8 s |
| 5 | Messages : arrivée, pastille, bandeau, réponse | duo, `duo-a-messages` à `duo-messages` | écrit deux messages | barre d'action, son, pastille, répond | 25 s |
| 6 | Photo : prise, partage, enregistrement | duo, `duo-a-face` à `duo-photo` | viseur, prise, Partager | reçoit, Enregistrer | 25 s |
| 7 | FaceTime : sonnerie, caméras, parole, coupures | duo, `duo-a-telephone` à `duo-facetime` | appelle, caméra, raccroche | décroche, caméra | 40 s |
| 8 | « écrit… », Non distribué, Renvoyer | duo, `duo-suite-*` | mode avion, Renvoyer | indicateur, reçoit | 20 s |
| 9 | Hors ligne et suppression d'une conversation | duo, `duo-b-depart` à `duo-b-suppr-pose` | écrit à b parti | revient, supprime | 15 s |
| 10 | Galerie et selfie | duo, `duo-a-viseur` à `duo-a-galerie-supprimee` | selfie, grille, suppression | (côté a seul, b en attente) | 15 s |
| 11 | Écho | duo-echo, `echo-*` | publie | aime, mentions | 25 s |
| 12 | Ombre | duo-ombre | pseudo, canal | messages | 25 s |
| 13 | App Store, Notes, Annonces, Carte | duo-store | achète Notes, annonce | refus, Annonces, Carte | 40 s |
| 14 | Abonnement et impayés | duo-abonnement | tarif, factures | paie, suspension | 30 s |
| 15 | Carton de fin | montage | | | 4 s |

Total visé : environ 4 min 30 s après coupe des attentes. Les scènes sans équivalent dans ces modes (appel vocal seul,
urgences 17 et 15, carte SIM et opérateur en détail) viennent des modes solo `appel`, `urgence`, `reseau` (un seul point de
vue, plein cadre), tournés en dernier si le temps de machine le permet ; sinon ils sont listés comme manquants au rapport.
Les repères de coupe exacts sont arrêtés après le premier lancement, d'après `plans.csv`.

## Outils réutilisés

`FilmPrise` (images, curseur), `TelephoneShots` (scénarios, pas nommés, drapeaux de rendez-vous), le banc
`deux-clients.ps1` (verrou, file, garde de la souris, fenêtres sur le second écran), ffmpeg. `FilmTournage` et
`ScenesTelephone` (wiki) ne servent pas : ils pilotent un monde solo, pas deux clients sur un serveur.

## Temps machine (estimation, non mesurée)

Cinq lancements du banc de 8 à 12 minutes chacun (le banc complet `duo` a pris 6 min 41 s sans film ; l'écriture des images
ralentit un peu), soit environ 50 minutes sous le verrou, plus 3 lancements solo de 4 à 6 minutes si le temps le permet.
Montage : environ 10 minutes de processeur. Espace disque : environ 1 Go par client et par lancement, 153 Go libres.
Un lancement ne part qu'après 180 s sans clavier ni souris de Killian.
