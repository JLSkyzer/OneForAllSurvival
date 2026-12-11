# Revue critique du lot Médecin M4 (11/12/2026)

Consigne de Killian (09/12) : regarder le lot en jeu, s'auto-critiquer, trouver les défauts et ce qui manque, corriger
sans demander. Méthode : images des essais au vrai client (`m4t8-captures`, 43 images, 1280x720 et 320x240) et du banc à
deux clients, regardées en planches ; relecture des messages du lot. Pas de film : des séries de captures (aucun outil
d'encodage vidéo sur le poste ; le film du métier vient à la fin de ses lots).

## Défauts trouvés et corrigés

| # | Défaut vu | Correction | Preuve |
|---|---|---|---|
| 1 | Écran de soin : « Intacte » à côté d'une goutte ou d'un os (partie pleine mais blessée) | Le mot devient « Saigne », « Garrot posé » ou « Fracture » (`statusKey`) | JUnit rouge puis vert |
| 2 | Fiche : « Pas blessé » sur un patient qui saigne, fracturé et infecté | « Blessures à soigner » (`stateKey`) | JUnit rouge puis vert |
| 3 | « Fracture à la jambe » ne dit pas quoi faire : un citoyen reste à boiter | « Une attelle la soulage, seul un médecin la plâtre. » | JUnit rouge puis vert |
| 4 | La durée de consolidation n'est lue que par le médecin | Le message du plâtre l'annonce au blessé | JUnit rouge puis vert, GameTest |
| 5 | Écran de soin (banc à deux clients) : un bras entamé qui saigne lu « Déjà stabilisée » avec un bandage de fortune | Une partie qui saigne se lit toujours « Saigne » | JUnit rouge puis vert |

## Constats sans changement

- Saignement important : le message dit quoi faire (garrot ou médecin).
- Garrot : l'icône reste et le membre est gêné comme par une fracture ; le message de pose le dit.
- Pilule : l'infobulle donne la famille.
- Les refus (« il faut d'abord un garrot ou un médecin », « plaie infectée ») sont redits à chaque ouverture de
  l'écran de soin : voulu (la partie grisée ne se clique pas), à juger en jeu long.
- Au banc, un joueur sans droits près du point d'apparition ne peut pas se laver : la protection d'apparition de
  Minecraft refuse tout clic sur un bloc (paillasse comprise). Réglage du serveur, pas du mod.
- Son et gouttes : une goutte par seconde (deux pour un saignement important), un son tous les trois prélèvements ;
  rien d'envahissant sur les images. L'agacement en jeu long n'a pas été jugé par un joueur.

## Non traité

- Quelle jambe est cassée ne se relit qu'au message ou sur l'écran de soin (l'icône ne dit pas la partie).
