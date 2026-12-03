# Cagoule : vérification

Demande de Killian du 03/12/2026 : une cagoule (objet et armure de tête) qui cache le pseudo au-dessus de la tête, y
compris dans ce que les mods de voix du pack affichent de qui parle. Brief : `.superpowers/sdd/cagoule-brief.md`.

## Ce qui est livré

| Élément | Où |
|---|---|
| Objet `oneforallsurvival:cagoule`, casque sans protection (défense 0, robustesse 0, enchantement 0, durabilité 55, réparé à la laine noire) | `identity/CagouleItem.java`, `identity/IdentityRegistry.java` |
| Textures objet (16 x 16) et portée (`textures/models/armor/cagoule_layer_1.png`, 64 x 32, trous des yeux transparents) | `tools/gen_textures_cagoule.py` |
| Recette de table libre à tous : `WWW` / `WSW`, W = laine noire, S = ficelle | `data/oneforallsurvival/recipes/cagoule.json` ; dans `table_only` (l'établi ne la prend jamais) |
| Tag `oneforallsurvival:hides_identity` (la cagoule ; réglable par datapack) | `data/oneforallsurvival/tags/items/hides_identity.json` |
| Règle unique « ce joueur cache-t-il son nom ? » : l'objet de tête est du tag | `identity/NameVisibility.java` |
| Plaque de nom non dessinée pour un joueur masqué (ni surnom ni vrai nom), accroupi compris | `identity/client/IdentityClient.java` |
| HUD de Voice Physics : « Inconnu masqué » à la place du nom | `compat/mixin/voicephysics/*`, `oneforallsurvival.voicephysics.mixins.json` |
| Tab, chat et messages de mort : « Inconnu masqué » hors équipe (suite du 03/12) | `identity/MaskedNames.java`, `NameVisibility.mask` et `seesRealNames`, `mixin/ServerGamePacketListenerImplMixin.java`, `mixin/PlayerInfoUpdatePacketAccessor.java` |

## Surfaces relevées

Lu par javap sur les jars du pack du mini PC (`C:\srv\lostisland-site\pack\contenu\mods`, copiés en lecture seule le
03/12/2026) : Simple Voice Chat `voicechat-forge-1.20.1-2.6.22`, Voice Physics `voice-physics-forge-neoforge-2.12.6`
(modid `vc_audio_distance`), Sound Physics Remastered `1.20.1-1.5.1`, Hidden Names `1.20.1-1.0.6`, Nickname Easy `1.0`.

| Surface | Sort pour un joueur cagoulé | Comment on le sait |
|---|---|---|
| Plaque de nom au-dessus de la tête | **Cachée** (surnom et vrai nom), accroupi compris | `RenderNameTagEvent` : résultat `DENY` posé en priorité la plus haute et redit en la plus basse (un autre mod, par exemple Hidden Names, met `ALLOW`) ; à prouver par le banc à deux clients (plus bas) |
| Icône de parole de Simple Voice Chat au-dessus de la tête | **Laissée, sans nom** | Simple Voice Chat la dessine dans son propre écouteur de `RenderNameTagEvent` (`ForgeClientCompatibilityManager.onRenderName` → `RenderEvents.onRenderName`), **sans regarder le résultat** de l'événement : la cacher la plaque ne la cache pas. Elle ne porte aucun nom ; sa place se calcule d'après la largeur du contenu, que nous vidons (`setContent(Component.empty())`) pour qu'elle ne trahisse pas la longueur du nom. Garder l'icône dit « cet inconnu parle », ce qui sert le jeu de rôle sans nommer |
| HUD de groupe de Simple Voice Chat | **Laissé** | `GroupChatManager.renderIcons` ne dessine que des têtes (skins) et des icônes, aucun texte. Un groupe se rejoint de son plein gré : ses membres se connaissent |
| Liste des membres dans l'écran de groupe de Simple Voice Chat | **Laissée** (nom du profil) | Même raison ; la masquer demanderait de réécrire l'état des joueurs que le serveur de Simple Voice Chat envoie |
| HUD de Voice Physics (« qui parle » : « ◀ Anna 6m », joueurs proches, « Vous entendent : … », radar) | **Caché : « Inconnu masqué »** | Les noms viennent de `Entity.getName()` (nom du profil, ni surnom ni cagoule), relevé dans `MinecraftWorldAccess.nearbyPlayers` et `entitySpeakerPosition` ; ils sont lus par `NearbyPlayers.Player.name()` et `SpeakerRegistry.Speaker.getDisplayName()`, que nos mixins (classes du mod, rien à remapper, non requis, appliqués seulement pour la version 2.12.6) font répondre « Inconnu masqué » quand le joueur porte la cagoule, à chaque lecture (mettre ou retirer la cagoule change le HUD aussitôt) |
| « Ligne de parole » de Voice Physics envoyée par le serveur (`/voice hud`, au-dessus de la barre) | **Non traitée** | Elle ne sert qu'aux joueurs **sans** l'addon (tous les joueurs du pack l'ont) et suppose Voice Physics sur le serveur (non vérifié). Le nom vient de `ServerBridge.info` (`ServerPlayer.getName()`) ; masquer `ServerPlayers.Info.name()` changerait aussi les commandes d'administration qui cherchent un joueur par son nom (`/vcd mute`). Un mixin limité à `ServerHooks.talkingText` (seul appel de `Info.name()` pour cette ligne, lu par javap ; `byName` et les commandes ne passent pas par lui) ne casserait pas `/vcd mute` : faisable, pas encore fait (non essayable sans Voice Physics sur le serveur du banc) |
| Sound Physics Remastered | **Rien à cacher** | Son intégration Simple Voice Chat (`integration/voicechat`) ne traite que le son, aucun affichage de nom |
| Liste des joueurs (Tab) | **Cachée : « Inconnu masqué »** pour tout joueur hors équipe ; l'équipe (niveau 2) lit le vrai nom ou le surnom | Décision de Killian du 03/12. Le serveur réécrit, pour chaque destinataire hors équipe, les entrées « nom affiché » du paquet `ClientboundPlayerInfoUpdatePacket` (`identity/MaskedNames`, à l'envoi dans `ServerGamePacketListenerImplMixin`). Mettre ou ôter la cagoule renvoie le nom à tous (`LivingEquipmentChangeEvent`), la réapparition aussi ; entrer dans l'équipe ou en sortir renvoie la liste au joueur concerné. Limite : le nom du profil reste dans le paquet d'ajout (peau) ; un client modifié pourrait le lire |
| Chat, messages de mort (et tout message système qui nomme un joueur : arrivée, départ, progrès, /msg) | **Cachés : « Inconnu masqué »** hors équipe ; vrai nom pour l'équipe et dans le journal du serveur | Décision de Killian du 03/12. Un nom de joueur se reconnaît à son survol « montrer l'entité » (posé par `Player.getDisplayName`) : la partie entière (préfixe du métier, survol, clic, insertion) devient « Inconnu masqué » dans `ClientboundSystemChatPacket`, `ClientboundPlayerChatPacket` (nom de l'auteur et du destinataire), `ClientboundDisguisedChatPacket` et `ClientboundPlayerCombatKillPacket` (`NameVisibility.mask`). Le serveur ne change rien d'autre : son journal et ses commandes gardent le vrai nom. Le texte tapé par un joueur n'est pas touché |
| Téléphone (contacts, appels, messages, FaceTime) | **Laissé** | Le téléphone nomme par le carnet et le numéro, pas par la tête : la cagoule n'y change rien. Le cadre FaceTime dessine le personnage de l'autre, cagoule comprise si elle est portée (aucun nom au-dessus de la tête, déjà vrai sans cagoule) |

## Mods du pack que la cagoule et `/nickname` remplacent (liste de retrait)

Décision de Killian du 03/12 : notre `/nickname` et notre cagoule remplacent `nickname_easy` et `hiddennames`. Retrait du
pack à faire plus tard, avec l'export du jar et sur son accord (rien n'a été touché au mini PC ni au launcher).

- **Hidden Names** (`hiddennames-1.20.1-1.0.6.jar`, modid `hiddennames`) : commandes d'équipe qui cachent ou animent la
  plaque d'un joueur et lui donnent un autre nom (`CommandSetVisible`, `CommandSetName`, `CommandSetDefault`,
  `CommandBlocksHide`) ; réglages `default_visible`, `blocks_hide` (les blocs entre deux joueurs cachent la plaque),
  `team_override`. Il **remplace le nom d'affichage** (`PlayerMixin`, sur `getDisplayName`) et **le nom de la liste des
  joueurs** (`PlayerTabOverlayMixin.getNameForDisplay`, client) par le sien, et son écouteur de `RenderNameTagEvent`
  peut mettre `ALLOW`. Tant qu'il est dans le pack, il peut donc écraser le surnom dans la plaque et le tab ; notre refus
  de plaque, redit en dernier, garde la cagoule efficace.
- **Nickname Easy** (`nickname_easy-1.0.jar`, modid `nickname_easy`) : une autre commande de surnom (`Command`,
  `NicknameEvents`, mixin `SocialInteractionsPlayerListMixin`) ; double emploi avec `/nickname`.

## Preuve réelle (banc à deux clients)

`& .\tools\minecraft\deux-clients.ps1 -Mode cagoule -Plus "-PwithVoicePhysics" -LigneFile "OneForAllSurvival — cagoule"`
: serveur dédié sans le pack, deux vrais clients (Robin porte la cagoule, Maelle regarde). Simple Voice Chat 2.6.22 et
Voice Physics 2.12.6 tournent sur les deux clients. Les captures sont rangées dans `run-client2/frames-wiki-cagoule/` (non
versionné), avec les journaux du passage.

- **Passage 1 (03/12, 03:01)** : tout passe sauf l'icône de parole. Le serveur a bien envoyé 250 trames, mais les deux
  clients se déclaraient `disabled=true`. Cause, lue par javap sur `ClientPlayerStateManager.canEnable` : l'accueil de
  Simple Voice Chat n'était pas fini (`onboarding_finished=false`, écrit par le mod lui-même). `passerAccueilVoix`
  (build.gradle) ne corrigeait pas une ligne déjà présente. Corrigé dans `f9ccd80`.
- **Passage 2 (03/12, 03:28)** : « TOUT PASSE » des deux côtés (19 pas réussis chacun). Ce qu'on voit sur les captures, et
  ce que les relevés de b disent :

| Moment | Capture (côté b) | Relevé |
|---|---|---|
| Avant | `c01-b-avant` : plaque « [Citoyen] Robin » | plaque cachée `false` |
| Cagoule mise (clic droit réel de a, `c05-a`) | `c07-b-plus-de-plaque` : la cagoule noire sur la tête, **aucune plaque** | plaque cachée `true` ; Voice Physics « Inconnu masqué » |
| Liste des joueurs | `c08-b-tab-inchange` : « Robin » toujours listé | comme décidé |
| a accroupi | `c09-b-accroupi-sans-plaque` : aucune plaque | |
| a parle (tonalité `/e2evoix`) | `c10`, `c11` : **icône de haut-parleur** au-dessus de la tête, sans nom ; HUD de Voice Physics en haut à droite : « Inconnu masqué 4 bl. ↑ · behind a wall » | parle `true`, nom pour les addons « Inconnu masqué » |
| Cagoule retirée | `c12-b-plaque-revenue` : plaque « [Citoyen] Robin » revenue | plaque cachée `false`, nom d'origine |

Remarques : « behind a wall » est un texte anglais de Voice Physics, pas du mod, et il n'y a aucun mur dans la scène. Le
mod de Voice Physics en juge lui-même ; non traité. Les messages « [Rcon : …] » du chat viennent de la préparation par la
console.

## Hors de portée

- La **vraie voix** avec de vrais micros : la parole du banc est une tonalité envoyée par la console dans un canal
  d'entité de Simple Voice Chat posé sur le joueur (`ParoleDEssai`), et non le chemin du micro.
- Hidden Names présent avec la cagoule : il n'est pas dans le banc, et son `ALLOW` n'est contré que par la lecture du
  code.
- Le pack complet (Embeddium, Oculus, shaders) : le banc tourne sans le pack.
