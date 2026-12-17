# Vérification du lot C7 du casino (16/12/2026)

Cahier : `docs/superpowers/specs/archive/2026-11-11-casino-roulette-design.md` (fonction 121, bonus : envoi de l'alerte de trésorerie sur Discord). Plan : `docs/superpowers/plans/archive/2026-12-16-lot-casino-c7.md`.
Traçabilité : `docs/verifications/lot-casino-c7-tracabilite.md`. Aucun changement de protocole réseau (rien de nouveau n'est envoyé aux clients). **Aucun message n'a été envoyé au vrai Discord** : les essais parlent à un faux serveur HTTP sur 127.0.0.1.

## Ce qui est prouvé, avec les chiffres lus

- **JUnit ciblé** (`test --tests dev.oneforallsurvival.casino.*`, terminé 18:53 sur le mini PC) : **106 essais, 0 échec**. Les miens : `DiscordSettingsTest` 10, `DiscordPayloadTest` 9, `FrenchTextTest` 4, `DiscordSenderTest` 15 (dont deux ajoutés après la relecture : un `Retry-After` d'une heure ne bloque plus les messages suivants au-delà du plafond, une `Error` dans le fabricant de corps ne tue pas le fil), `HttpTransportTest` 6 (vrai `HttpServer` du JDK sur 127.0.0.1 : corps, en-têtes, 429, délai d'attente, serveur muet). Le reste (62 essais) vient de C1 et C2.
- **GameTests, espace `casino`** (`runGameTestServer -PgtNs=casino`, vrai serveur Forge, 12 essais à moi, un lot de GameTest chacun car l'état est global) : troisième passage (19:32) : « 41 GAME TESTS COMPLETE », **40 réussis, 1 rouge** (`uneAlerteReellePartVersLeFauxServeur`) : le message Discord était bon (« un rachat de 50 jetons demandé par … a été refusé, il manque 4 or au coffre (coffre : 1 or ; jetons en circulation : 0 cuivre) ») mais mon assertion cherchait le mot « cuivres » au pluriel ; assertion corrigée (« 4 or » et « cuivre »). Deux passages précédents (18:36 puis 18:46) avaient 7 puis 6 rouges : cause trouvée, le faux serveur écoutait sur `::1` alors que l'adresse d'essai est `127.0.0.1` (« connexion impossible ») ; il est lié à `127.0.0.1` explicitement.
  **Rejeu après correction, sur l'arbre rebasé sur origin/main (20:24 à 20:25, attendu 50 min en file derrière deux passes d'autres sessions) : « All 41 required tests passed ».** JUnit rejoué après le rebase (19:57) : code 0, 106 essais, 0 échec.
- Ce que les GameTests prouvent, sur le vrai serveur : une alerte réelle de rachat refusé arrive au faux Discord (POST sur le bon chemin, `Content-Type` JSON, `User-Agent` du mod, titre, texte français, joueur, 50 jetons, champs Casino / Coffre / Jetons en circulation / Position) ; adresse vide : rien n'est envoyé et aucun fil d'envoi n'est créé ; premier lancement : le fichier est créé vide au vrai chemin (`run-gametest/config/oneforall/alertes-discord.json`, ligne de journal relevée à 18:36:07) ; adresse injoignable : l'appel côté jeu est rapide et l'alerte en jeu part quand même ; faux Discord muet : le jeu n'attend pas ; dix refus : un message, un rappel, un « rétabli » ; filtre `evenements` ; `/casino alertes test` et `recharger` (droits, retours, refus 404) ; fichier illisible : l'ancien réglage reste ; adresse qui n'est pas un webhook : refusée ; le fichier n'est pas une config Forge et ne part pas aux joueurs.
- **Aucune fuite de l'adresse** : un jeton factice `SECRET-ESSAI-…` est recherché dans le journal du serveur (capté par un appender log4j), les messages envoyés aux joueurs, les corps des requêtes autres que l'adresse elle-même, et les configs Forge, dans chaque essai : absent. L'échec réseau est noté une fois par série avec la seule classe d'exception (« connexion impossible, ConnectException < ClosedChannelException »), jamais le message.
- **Relecture de sécurité indépendante** (sous-agent en lecture seule, code lu sans mes conclusions) : aucun bloquant, aucune fuite d'adresse, aucun réseau sur le fil du serveur. Corrigés : fil d'envoi qui mourait sur une `Error` (I1), attente imposée par `Retry-After` / `Reset-After` non plafonnée (I2), double comptage « abandonné » et « échoué » après un long 429, adresse affichable par `toString` du message, note d'échec à l'arrêt du serveur. Laissés (voir plus bas) : le reste des remarques mineures.
- **Wiki** : article `alerte-de-tresorerie` (puce « Discord : facultatif, équipe », un bloc joueur, cinq puces d'équipe : envoi, fichier et champs, secret, commandes, sûreté de fonctionnement) ; `check_wiki.py` et `--versions` : 11 chapitres, 804 images, 0 erreur, 0 avertissement. Pas de capture : le vrai Discord n'est pas montré. Relecture du wiki par un autre agent : **non faite** (pas lancée, à faire si Killian le veut).
- Aucun secret dans le dépôt : relevé du diff, seules des adresses factices (`SECRET-ESSAI-…`, identifiant 123456789012345678) existent, dans les essais ; `.gitignore` couvre `config/oneforall/alertes-discord.json`.

## Non prouvé ou limité

- **Aucun envoi au vrai Discord.** Le format réel du corps (embed, `allowed_mentions`, limites de longueur) est conforme à la documentation connue de Discord mais n'a jamais été accepté par un vrai webhook ici ; les limites de débit réelles (`X-RateLimit-*`, `Retry-After`) sont prouvées contre un faux serveur qui les imite, pas contre Discord. À essayer par Killian (liste « à tester », CG-1 à CG-6).
- **Pas d'E2E à vrai client** : l'envoi est invisible pour le joueur (le message en jeu n'a pas changé et est déjà prouvé aux lots C1 et C2). La preuve est côté serveur, sur un vrai serveur Forge de GameTest. Pas de passe sur un serveur dédié avec le pack (`runServer`) : seul le démarrage du serveur de GameTest a été relevé.
- **Aucune passe complète** (règle du lot).
- Remarques mineures de la relecture non reprises : échappement du markdown dans les noms (cosmétique), total de 6000 caractères d'un embed non imposé (les champs sont tronqués un par un aux limites de Discord, le total reste très loin de 6000 avec le contenu réel), lecture paresseuse du fichier au premier `onAlert` si le démarrage n'a pas eu lieu (cas de GameTest seulement), échec de chargement du tableau d'évènements permanent jusqu'au redémarrage.
- Pas de relance automatique après échec (choix du cahier : jamais de boucle infinie) : une alerte perdue pendant une panne de Discord reste perdue pour le salon, elle est restée en jeu.
- Aucun jar exporté, aucun film, aucun téléchargement hors Gradle.

## Ce que Killian doit faire pour activer l'envoi

1. Créer un webhook dans le salon Discord de l'équipe (Paramètres du salon, Intégrations, Webhooks), copier son adresse.
2. La coller dans `config/oneforall/alertes-discord.json` du serveur (champ `url`), mettre `actif` à `true`, éventuellement `mention` (identifiant d'un rôle) et `evenements`. Le fichier est créé vide au premier lancement. Ne jamais mettre cette adresse dans Git ni dans une capture.
3. En jeu : `/casino alertes recharger` puis `/casino alertes test`, vérifier que le message arrive.
4. Provoquer un rachat refusé et vérifier le message et la mention.

## À savoir pour la suite

- `CasinoAlerts.AlertEvent` porte maintenant une `Cause` (REFUSED, ABOVE, REMINDER, RECOVERED) ; un autre jeu qui lève une alerte passe par le même point et part sur Discord sans rien ajouter. La liste des évènements du fichier est ouverte (nouvelle valeur de `DiscordSettings.Event`).
- Le fichier JSON n'est volontairement pas un `ForgeConfigSpec` (les configs de type serveur sont synchronisées aux joueurs par Forge).

## Décisions (aussi dans le plan)

Fichier JSON hors Forge ; adresse validée (https, discord.com / discordapp.com / ptb. / canary., chemin de webhook ; http en boucle locale seulement pour les essais) ; mention = identifiant de rôle ou `<@&id>`, jamais d'autre ping ; rappel envoyé si le refus ou le dépassement est choisi ; délais 3 s de connexion et 5 s de requête ; au moins 1 s entre deux envois, attente de `Reset-After` / `Retry-After` plafonnée à 30 s, un seul nouvel essai après un 429 ; aucun nouvel essai pour une panne réseau ou une réponse 4xx/5xx ; file de 16 messages, un message de plus est abandonné et compté ; `/casino alertes test` ignore le filtre mais pas l'adresse vide ; côté serveur seulement.
