# Lot maire M4 : appli Mairie au téléphone (features 108 et 109), 12 et 13/12/2026

Plan : [2026-12-13-lot-maire-4.md](../superpowers/plans/archive/2026-12-13-lot-maire-4.md). Protocole réseau **30**.
Pas de jar, pack et launcher du mini PC non touchés.

## Preuves préalables (F1 à F5 du plan)

Lues dans le code avant d'écrire : `StoreApp` voyage par son rang (l'appli est ajoutée à la fin) ; le grade de maire ne
change que par `/role mayor set|remove` ; la vue d'un téléphone n'était pas repoussée à un changement de grade (ajouté) ;
`TownDesk` est la porte unique des gestes, chacun jugeant `mayGovern` ; le catalogue refusait un prix de 0 (admis pour
« mairie » seule).

## Essais

| Essai | Résultat |
|---|---|
| JUnit complet (`test` et `compileDevcontentJava`) | 2706 essais, 0 échec, 0 ignoré |
| GameTests complets avec le pack (13/12, 02:37) | 2044 sur 2044 |
| GameTests complets sans le pack (13/12, 02:50) | 2044 sur 2044 |
| Deux vrais clients, serveur dédié (`duo-appli-mairie`) | « TOUT PASSE » deux fois (01:23 et 01:50), A 66 pas, B 69 pas |
| Repli sans page (`mairie-repli`, monde solo, `-PphonePage=phone/absente.html`, avec le pack) | « TOUT PASSE », 64 pas, 15 images (02:25) |
| Wiki | `check_wiki` 0 erreur, `--versions`, `shoot_wiki` des pages touchées 0 défaut, relecture indépendante, publié (« Wiki » en succès) |

Ce que le banc à deux joueurs fait : la maire trouve l'appli à l'accueil, lit les cinq onglets, change la taxe sur les
ventes (motif, confirmation), publie une annonce ; l'autre joueur obtient l'appli gratuite à l'App Store, lit quatre
onglets sans aucun geste ; l'équipe retire le grade et l'appli de la maire se ferme.

## Défauts trouvés et corrigés

- `phone.js` : la section Mairie précédait `var miPages = {}` ; toute la page du téléphone se serait arrêtée au
  chargement. Vu en chargeant la page seule, garde ajoutée dans `TownControllerTest`.
- Identifiants d'onglet en majuscules écartés des boîtes relevées.
- Relecture du code (agent indépendant) : confirmation de suppression périmée après un refus ; saisie d'annonce perdue
  sur un refus ; le trésor lu par un non-maire calculait tous les noms ; onglet Réseaux bloqué après la perte du droit.
  Les quatre corrigés (`4d4a585`), avec essais. Aucune porte de droit contournable trouvée.
- Magasin : l'appli du maire non publiée s'affichait « retirée de la vente » ; le refus de la commande du magasin ne
  nommait pas « mairie ».
- Repli : libellés d'onglets coupés aux petites tailles d'écran (vu sur les images) ; deux onglets par ligne.
- Wiki : message « Réservé au maire. » faux pour un geste, « reste à toi » faux (lié au téléphone), prix 0 présenté
  comme garanti ; corrigés.

## Revue critique (images regardées)

Page : accueil, cinq onglets, formulaire, confirmation, « Fait. », magasin, lecture seule, registre. Repli : les mêmes,
en 320x240 et échelle 4. Restent :

- Le registre au repli est long à lire sur un petit écran (une entrée prend une demi-hauteur) ; il défile.
- L'auteur d'une injection faite par la console s'affiche « Rcon » ou « Server » : c'est le texte du trésor existant.

## Pas prouvé

- L'onglet **Réseaux** au téléphone avec un vrai fournisseur et un vrai opérateur (tarif, responsable, suppression) :
  couvert par JUnit et GameTests du bureau, jamais joué à l'écran.
- « Pas de réseau. » sur l'appli n'a pas été joué par un client (GameTests seulement).
- Aucun humain n'a essayé l'appli. Essais sur le pack du dépôt, pas le pack complet du mini PC. Mac non essayé.

## Décisions prises seul (à confirmer)

Voir le plan, « Décisions prises en autonomie » : écriture par le maire ou l'équipe sur son téléphone ; lecture sans
mouvements ni réseaux ; appli publiée à 0 ; celle obtenue au magasin reste après le grade ; réseau exigé et 100 FE par
geste réussi ; pas de pastille.

## Passes finales

Les essais du tableau ci-dessus ont été faits avant la fusion des derniers commits du lot Médecin M5. Le code fusionné
(M4 et M5) a ensuite été passé par le lot M5, au même moment sur ce PC ; détail dans [lot-m5.md](lot-m5.md) :

| Passe sur le code fusionné (lot M5) | Résultat |
|---|---|
| JUnit complet (13/12, 03:57) | 2709 essais, 0 échec |
| GameTests sans puis avec le pack (04:24 à 04:39) | 2062 sur 2062 les deux fois |
| E2E complet puis relance, serveur dédié avec le pack (`e2e-m5-final4`, 11:59 à 12:37) | 753 puis 197 PASS, 0 FAIL |

Journaux de cet E2E relus pour le lot M4 (`build/e2e-m5-final` de sa copie) : l'étape « Appli Mairie » y passe, ainsi
que « l'écran de la cellule s'ouvre par un vrai clic » (police P2). Je n'ai pas rejoué un second E2E complet à
l'identique (environ 45 minutes du verrou partagé).

Mes propres passages E2E de ce lot, pour mémoire :

- 03:04 : échec de mon étape (elle attendait un bouton hors écran dans une longue liste) ; corrigé (`e8d65b42`).
- 03:48, 05:17 (657 PASS, 1 FAIL), 06:55, 07:52 et 09:28 (police seule) : « police P2 : ecran de la cellule : ecran
  null ». Aucun défaut du mod : ma copie neuve avait recopié `run-server/ops.json` avec un second opérateur, et la
  protection du point d'apparition refusait en silence le clic du joueur désopé (leçon du 11/12, non relue).
- Un E2E de relance a montré qu'une étape « Appli Mairie » laissait un salaire de maire actif ; corrigé par le lot M5.
