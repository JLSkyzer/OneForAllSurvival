# Plan du lot C7 du casino : l'alerte de trésorerie sur Discord (feature 121, partie « Bonus : envoi sur Discord »)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (feature 121, section 7 lot C7, sections 8 et 10).
Traçabilité : `docs/verifications/lot-casino-c7-tracabilite.md`. Bilan : `docs/verifications/lot-casino-c7.md`.
**Aucun changement du protocole réseau** : tout se passe côté serveur (le lot ne touche pas à `BenchNetwork.PROTOCOL`).
Le lot s'abonne à `CasinoAlerts.addListener` (livré par C1). Aucun fichier du blackjack ni des autres jeux n'est touché.

## Règle de sécurité qui commande tout

L'adresse d'un webhook permet à n'importe qui de poster sur le salon : c'est un **secret**.
- Elle vit dans `config/oneforall/alertes-discord.json` **du serveur seulement**, hors dépôt (le chemin est ajouté à `.gitignore` par défense).
  Ce n'est **pas** un `ForgeConfigSpec` : Forge ne synchronise que ses propres configs (`ConfigTracker`), ce fichier n'y est pas enregistré, donc
  jamais envoyé aux joueurs.
- Aucun journal, aucun message de commande, aucun corps envoyé à Discord, aucune exception relayée ne contient l'adresse : les erreurs sont
  journalisées par **classe d'exception et code HTTP**, jamais par leur message (un message d'exception peut citer l'adresse).
  `DiscordSettings.toString()` masque l'adresse.
- Les essais n'envoient **rien** à Discord : un faux serveur HTTP local (127.0.0.1) reçoit les requêtes. Les adresses d'essai portent un jeton
  factice repérable (`SECRET-ESSAI-...`) que l'on cherche dans les journaux, les messages de joueurs, les commandes et le corps envoyé.

## Tâches

1. **Réglages** (`casino.discord.DiscordSettings`, pur) : lecture du JSON (`actif`, `url`, `mention`, `evenements`), valeurs par défaut, adresse
   vérifiée (https, hôte Discord, chemin `/api/webhooks/`), mention (identifiant de rôle), événements connus, fichier créé vide au premier lancement.
2. **Contenu** (`DiscordPayload`, pur) : le message JSON (embed : titre, texte français de l'alerte, champs coffre / jetons en circulation /
   position, couleur par genre, horodatage), mention du rôle, `allowed_mentions` restreint, troncatures aux limites de Discord.
3. **Texte français côté serveur** (`FrenchText`) : le serveur d'essai et le serveur dédié rendent les textes en anglais, or l'équipe lit le salon en
   français : le texte de l'alerte (clé de traduction + arguments) est rendu avec `fr_fr.json`, comme le fait le jeu d'un joueur.
4. **Envoi** (`DiscordSender`) : file bornée, un seul fil daemon, délai de connexion et de réponse courts, pas de redirection, limite de débit
   (intervalle minimal entre deux envois, en-têtes `X-RateLimit-*`, `429` avec `Retry-After` : un seul nouvel essai, jamais de boucle), échec noté
   **une fois** par série (sans adresse), arrêt propre à l'arrêt du serveur. Transport interchangeable (JUnit sans réseau, puis contre un vrai
   faux serveur local).
5. **Branchement** (`DiscordAlerts`) : abonné de `CasinoAlerts` ; filtre par événement ; relecture du fichier ; `CasinoAlerts.AlertEvent` reçoit
   la cause (refus, au-dessus du coffre, rappel, rétablie) pour choisir l'événement.
6. **Commandes** `/casino alertes test` et `/casino alertes recharger` (équipe, niveau 2) : retour sans adresse, résultat de l'essai relayé au
   fil du serveur quand l'envoi se termine.
7. **Essais** : JUnit (formatage, débit, désactivation sans adresse, adresse refusée, secrets, transport réel contre un faux serveur `HttpServer`),
   GameTests de l'espace `casino` (alerte réelle de bout en bout contre un faux serveur, adresse vide, adresse injoignable, serveur muet,
   secret absent des journaux et des messages), étape côté serveur.
8. **Wiki, à-tester, vérification, traçabilité, leçon.**

## Décisions (absentes du cahier, choisies ici : « Décision »)

- **Décision : un fichier JSON lu par le mod, pas une config Forge** (le cahier le demande). Chemin : `config/oneforall/alertes-discord.json`.
  Lu au démarrage du serveur et par `/casino alertes recharger`. Créé avec `actif: true`, `url: ""` et les trois événements s'il n'existe pas.
  Fichier illisible : envoi désactivé, une ligne au journal (sans contenu), le jeu continue ; l'ancien réglage valide est **conservé** à un rechargement raté.
- **Décision : adresse acceptée seulement si elle ressemble à un webhook Discord** : `https`, hôte `discord.com`, `discordapp.com`, `ptb.discord.com`
  ou `canary.discord.com`, chemin `/api/webhooks/...`, pas d'identifiants dans l'adresse. Sinon l'envoi reste coupé et `recharger` dit « adresse
  refusée » sans la répéter. (Seuls les essais ouvrent une exception : `http` sur `127.0.0.1`, par un réglage réservé aux essais.)
- **Décision : `mention`** accepte l'identifiant numérique d'un rôle (`123456789012345678`) ou `<@&123456789012345678>` ; le message écrit `<@&id>` en tête et
  `allowed_mentions` n'autorise que ce rôle : un nom de casino ou de joueur contenant `@everyone` ne réveille personne. Autre valeur : ignorée, notée une fois.
- **Décision : le rappel groupé** (genre `REMINDER`) part si `rachat_refuse` **ou** `jetons_au_dessus_du_coffre` est activé (il prolonge ces alertes) ;
  `tresorerie_retablie` ne gouverne que le message de fin. Un nom d'événement inconnu est ignoré et noté une fois.
- **Décision : délais** : connexion 3 s, réponse 5 s (réglables pour les essais seulement), pas de redirection suivie.
- **Décision : limite de débit** : au moins 1 s entre deux envois (Discord permet 5 requêtes par 2 s et par webhook) ; si la réponse porte
  `X-RateLimit-Remaining: 0`, l'envoi suivant attend `X-RateLimit-Reset-After` ; sur `429`, un nouvel essai **unique** après `Retry-After`
  (plafonné à 30 s : au-delà le message est abandonné et noté) ; file de 16 messages au plus, le plus récent est refusé quand elle est pleine (noté une fois).
- **Décision : aucun réessai** sur échec réseau, délai dépassé ou 5xx : l'alerte en jeu est déjà partie, un message Discord perdu est noté une fois par
  série d'échecs, un succès le remet à zéro (ligne d'information « Discord de nouveau joignable »).
- **Décision : la position du coffre** s'écrit `x y z (dimension)` dans un champ de l'embed ; l'heure est l'horodatage de l'embed (Discord l'affiche à l'heure de qui lit).
- **Décision : `/casino alertes test`** envoie un message d'essai marqué comme tel, **même si l'événement serait filtré**, mais pas si l'adresse est vide ou refusée
  (la commande le dit). Il passe par la même file et la même limite de débit.
- **Décision : seul le serveur** (dédié ou intégré) lit le fichier ; aucun paquet ne le décrit ; aucune commande ne l'affiche.
