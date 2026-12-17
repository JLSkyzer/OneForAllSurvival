package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.datafixers.util.Either;
import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyLedger;
import dev.oneforallsurvival.economy.HeldGoods;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.call.CallBook;
import dev.oneforallsurvival.phone.call.CallService;
import dev.oneforallsurvival.phone.call.PhoneCallActionPacket;
import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import dev.oneforallsurvival.phone.net.TrafficKind;
import dev.oneforallsurvival.phone.photo.PhoneGallery;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoAccess;
import dev.oneforallsurvival.phone.photo.PhotoActions;
import dev.oneforallsurvival.phone.photo.PhotoIndex;
import dev.oneforallsurvival.phone.photo.PhotoRef;
import dev.oneforallsurvival.phone.photo.PhotoRules;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.PhotoUploads;
import dev.oneforallsurvival.phone.photo.client.PhotoDownload;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneRegistry;
import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.message.Message;
import dev.oneforallsurvival.phone.message.MessageUpdates;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket;
import dev.oneforallsurvival.phone.message.PhoneMessageStatePacket;
import dev.oneforallsurvival.phone.message.PhoneMessages;
import dev.oneforallsurvival.phone.net.AntennaBlock;
import dev.oneforallsurvival.phone.net.AntennaBlockEntity;
import dev.oneforallsurvival.phone.net.AntennaChunks;
import dev.oneforallsurvival.phone.net.AntennaRecord;
import dev.oneforallsurvival.phone.net.OperatorPanels;
import dev.oneforallsurvival.phone.net.PhoneNetwork;
import dev.oneforallsurvival.phone.net.PhoneOperator;
import dev.oneforallsurvival.phone.net.PhoneOperators;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.RelayFailure;
import dev.oneforallsurvival.phone.net.RelayPlanner;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimCardItem;
import dev.oneforallsurvival.phone.net.SimRequest;
import dev.oneforallsurvival.role.RoleSavedData;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur de l'essai de bout en bout du réseau téléphonique (lot T2, tâche 13 ; développement seulement, jamais
 * empaqueté). Des commandes de niveau 4 : la console, le RCON, et aussi tout joueur opérateur de niveau 4 (Dev l'est
 * dans le {@code ops.json} du serveur de développement ; le joueur de l'essai ne l'est pas pendant ses gestes). Rien
 * d'autre ne les protège que leur absence du jar du mod (classes de développement, jamais empaquetées). Sur le modèle
 * d'{@link E2eElectriciteServeur} :
 *
 * <ul>
 *   <li>{@code e2etel entrer <nom> <pos>} et {@code quitter <nom>} : un joueur simulé ({@link JoueurDeTest}), entré sans
 *       somme de départ (aucune pièce créée : les étapes de l'économie relisent leurs totaux) ;
 *   <li>{@code fonder <nom> <pos> <operateur>} : il pose une antenne (crochet de pose du bloc) et fonde l'opérateur par le
 *       chemin du panneau ({@link AntennaBlock#found}) ;
 *   <li>{@code source <pos> <marche>} : un bloc d'énergie créative de Crafts &amp; Additions, ou de la pierre ;
 *       {@code vider <antenne>} : la réserve de l'antenne vidée (une source coupée laisse sinon 40 000 FE à brûler) ;
 *       {@code fil <source> <antenne> <etape>} : le fil suspendu de Crafts &amp; Additions (connecteurs sur le dessus,
 *       puis la bobine de cuivre) ;
 *   <li>{@code telephone <nom>}, {@code demander <nom> <operateur>}, {@code glisser <nom>} : le téléphone du joueur simulé,
 *       configuré, et ses gestes par le chemin des paquets ({@link PhoneService#act}) ;
 *   <li>{@code donner <nom> <titulaire>} : la carte émise au nom de {@code titulaire}, retirée de l'inventaire de
 *       {@code nom} (le fondateur) et remise au titulaire, comme une carte tendue de la main à la main ;
 *       {@code copier <nom> <vers>} : une copie de la pile de carte de {@code nom} (clic milieu du créatif) chez
 *       {@code vers} ; {@code cartes <operateur> <n>} : {@code n} cartes de plus émises par la console (pages) ;
 *   <li>{@code placer <nom> <pos>} ({@code teleportTo}) ; {@code etat <nom>} : ce que voit son téléphone ;
 *       {@code appel <de> <vers>} : {@link PhoneNetwork#route} de {@code de} vers la ligne de {@code vers} ;
 *   <li>{@code intrus <nom> <antenne>} : il tente d'ouvrir l'antenne (clic droit) puis de la casser ;
 *   <li>{@code maire supprimer <operateur> <motif>} et {@code maire motifvide <operateur>} : un maire simulé, élu le
 *       temps d'un tic, joue {@code /operator remove} (puis {@code confirm}) ;
 *   <li>{@code operateur <nom>}, {@code antenne <pos>}, {@code attente <nom>}, {@code jour} : ce que le serveur garde,
 *       lu sans rien changer ;
 *   <li>{@code msg envoyer|renvoyer|ouvrir|ecrit|fermer|fil|miroir ...} et {@code protocole} : l'application Messages
 *       (lot T3, tâche 11), jouée par les vrais paquets {@link PhoneMessageActionPacket} d'un joueur simulé ; les
 *       réponses ne portent ni numéro ni texte (des tailles, des sens, des états et des clés de langue).
 * </ul>
 *
 * <p>Ni numéro de carte ni jeton n'entre dans une réponse (une réponse finit au journal du client). Chaque réponse est une
 * suite {@code cle=valeur} (sans espace dans les valeurs, ou entre crochets) terminée par {@code FIN_E2E}.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eTelephoneServeur {

    private static final String FIN = " FIN_E2E";
    static final String CODE = "2468";
    private static final Map<String, JoueurDeTest> JOUEURS = new LinkedHashMap<>();

    private E2eTelephoneServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2etel").requires(s -> s.hasPermission(4))
                .then(Commands.literal("entrer").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(E2eTelephoneServeur::entrer))))
                .then(Commands.literal("quitter").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::quitter)))
                .then(Commands.literal("fonder").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("operateur", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::fonder)))))
                .then(Commands.literal("source").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("marche", BoolArgumentType.bool()).executes(E2eTelephoneServeur::source))))
                .then(Commands.literal("vider").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eTelephoneServeur::vider)))
                .then(Commands.literal("fil").then(Commands.argument("source", BlockPosArgument.blockPos())
                        .then(Commands.argument("antenne", BlockPosArgument.blockPos())
                                .then(Commands.argument("etape", IntegerArgumentType.integer(1, 2))
                                        .executes(E2eTelephoneServeur::fil)))))
                .then(Commands.literal("telephone").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::telephone)))
                .then(Commands.literal("demander").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("operateur", StringArgumentType.word())
                                .executes(E2eTelephoneServeur::demander))))
                .then(Commands.literal("glisser").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::glisser)))
                .then(Commands.literal("emettre").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::emettre)))
                .then(Commands.literal("donner").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("titulaire", StringArgumentType.word())
                                .executes(E2eTelephoneServeur::donner))))
                .then(Commands.literal("copier").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("vers", StringArgumentType.word()).executes(E2eTelephoneServeur::copier))))
                .then(Commands.literal("carte").then(Commands.argument("id", StringArgumentType.string())
                        .executes(E2eTelephoneServeur::carte)))
                .then(Commands.literal("cartesde").then(Commands.argument("id", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::cartesde)))
                .then(Commands.literal("remettre").then(Commands.argument("operateur", StringArgumentType.word())
                        .then(Commands.argument("titulaire", StringArgumentType.word()).executes(E2eTelephoneServeur::remettre))))
                .then(Commands.literal("cartes").then(Commands.argument("operateur", StringArgumentType.word())
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 100)).executes(E2eTelephoneServeur::cartes))))
                .then(Commands.literal("placer").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(E2eTelephoneServeur::placer))))
                .then(Commands.literal("etat").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::etat)))
                .then(Commands.literal("appel").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("vers", StringArgumentType.word()).executes(E2eTelephoneServeur::appel))))
                .then(Commands.literal("intrus").then(Commands.argument("nom", StringArgumentType.word())
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(E2eTelephoneServeur::intrus))))
                .then(Commands.literal("maire")
                        .then(Commands.literal("supprimer").then(Commands.argument("operateur", StringArgumentType.word())
                                .then(Commands.argument("motif", StringArgumentType.greedyString())
                                        .executes(ctx -> maire(ctx, StringArgumentType.getString(ctx, "motif"))))))
                        .then(Commands.literal("motifvide").then(Commands.argument("operateur", StringArgumentType.word())
                                .executes(ctx -> maire(ctx, null)))))
                .then(Commands.literal("operateur").then(Commands.argument("operateur", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::operateur)))
                .then(Commands.literal("antenne").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2eTelephoneServeur::antenne)))
                .then(Commands.literal("attente").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(E2eTelephoneServeur::attente)))
                .then(Commands.literal("jour").executes(E2eTelephoneServeur::jour))
                .then(Commands.literal("protocole").executes(E2eTelephoneServeur::protocole))
                .then(Commands.literal("msg")
                        .then(Commands.literal("envoyer").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("vers", StringArgumentType.word())
                                        .then(Commands.argument("code", StringArgumentType.word())
                                                .executes(E2eTelephoneServeur::msgEnvoyer)))))
                        .then(Commands.literal("renvoyer").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("vers", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::msgRenvoyer))))
                        .then(Commands.literal("ouvrir").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("vers", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::msgOuvrir))))
                        .then(Commands.literal("ecrit").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("vers", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::msgEcrit))))
                        .then(Commands.literal("fermer").then(Commands.argument("nom", StringArgumentType.word())
                                .executes(E2eTelephoneServeur::msgFermer)))
                        .then(Commands.literal("fil").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("vers", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::msgFil))))
                        .then(Commands.literal("miroir").then(Commands.argument("nom", StringArgumentType.word())
                                .then(Commands.argument("autre", StringArgumentType.word())
                                        .executes(E2eTelephoneServeur::msgMiroir)))))
                .then(noeudPhoto())
                .then(noeudFaceTime())
                .then(E2eAbonnementServeur.ajouter(E2eEcosystemeServeur.ajouter(noeudDuo())))
                .then(E2eEcosystemeBoutServeur.noeudEcho())
                .then(E2eEcosystemeBoutServeur.noeudOmbre())
                .then(E2eEcosystemeBoutServeur.noeudStore()));
    }

    // --------------------------------------------------------------------------------------------- arbres de commandes (lot T4, tâche 10)

    static RequiredArgumentBuilder<CommandSourceStack, String> mot(String nom) {
        return Commands.argument(nom, StringArgumentType.word());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> entier(String nom, int min, int max) {
        return Commands.argument(nom, IntegerArgumentType.integer(min, max));
    }

    static RequiredArgumentBuilder<CommandSourceStack, ?> booleen(String nom) {
        return Commands.argument(nom, BoolArgumentType.bool());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> lieu(String nom) {
        return Commands.argument(nom, BlockPosArgument.blockPos());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> photoArg() {
        return Commands.argument("photo", UuidArgument.uuid());
    }

    /** Une sous-commande {@code nom} aux arguments imbriqués dans l'ordre, la dernière exécutant {@code action}. */
    @SafeVarargs
    static LiteralArgumentBuilder<CommandSourceStack> cmd(String nom, Command<CommandSourceStack> action,
            ArgumentBuilder<CommandSourceStack, ?>... args) {
        if (args.length == 0) {
            return Commands.literal(nom).executes(action);
        }
        ArgumentBuilder<CommandSourceStack, ?> fin = args[args.length - 1];
        fin.executes(action);
        for (int i = args.length - 2; i >= 0; i--) {
            args[i].then(fin);
            fin = args[i];
        }
        return Commands.literal(nom).then(fin);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> noeudPhoto() {
        return Commands.literal("photo")
                .then(cmd("envoyer", E2eTelephoneServeur::photoEnvoyer, mot("nom"), entier("upload", 1, 1000), entier("graine", 0, 100_000),
                        entier("taille", 0, 1_048_576), booleen("selfie")))
                .then(cmd("issue", E2eTelephoneServeur::photoIssue, mot("nom"), entier("upload", 1, 1000)))
                .then(cmd("relu", E2eTelephoneServeur::photoRelu, photoArg(), mot("sha"), booleen("neuf")))
                .then(cmd("hors", E2eTelephoneServeur::photoHors, mot("nom")))
                .then(cmd("rafale", E2eTelephoneServeur::photoRafale, mot("nom"), entier("n", 1, 20), entier("graine", 0, 100_000)))
                .then(cmd("rafale-bilan", E2eTelephoneServeur::photoRafaleBilan, mot("nom")))
                .then(cmd("quota", E2eTelephoneServeur::photoQuota, mot("nom"), booleen("actif")))
                .then(cmd("partager", E2eTelephoneServeur::photoPartager, mot("nom"), mot("vers"), mot("tiers"), photoArg(),
                        mot("legende"), lieu("a"), lieu("b")))
                .then(cmd("fetch", E2eTelephoneServeur::photoFetch, mot("nom"), photoArg()))
                .then(cmd("fetch-bilan", E2eTelephoneServeur::photoFetchBilan, mot("nom"), photoArg(), mot("sha")))
                .then(cmd("enregistrer", E2eTelephoneServeur::photoEnregistrer, mot("nom"), photoArg()))
                .then(cmd("supprimer", E2eTelephoneServeur::photoSupprimer, mot("nom"), photoArg()))
                .then(cmd("etat", E2eTelephoneServeur::photoEtat, photoArg(), mot("auteur")))
                .then(cmd("fil", E2eTelephoneServeur::photoFil, mot("nom"), mot("vers"), booleen("paquet")))
                .then(cmd("apres-retrait", E2eTelephoneServeur::photoApresRetrait, mot("nom"), photoArg()))
                .then(cmd("telid", E2eTelephoneServeur::photoTelId, mot("nom")))
                .then(cmd("galerie", E2eTelephoneServeur::photoGalerie, mot("phone")))
                .then(cmd("orpheline", E2eTelephoneServeur::photoOrpheline, mot("nom")))
                .then(cmd("minuit", E2eTelephoneServeur::photoMinuit, photoArg()))
                .then(cmd("devtel", E2eTelephoneServeur::photoDevTel, mot("nom"), mot("phone"), entier("n", 0, 5)))
                .then(cmd("devouvrir", E2eTelephoneServeur::photoDevOuvrir, mot("nom")));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> noeudFaceTime() {
        return Commands.literal("facetime")
                .then(cmd("composer", E2eTelephoneServeur::ftComposer, mot("nom"), mot("vers")))
                .then(cmd("decrocher", E2eTelephoneServeur::ftDecrocher, mot("nom")))
                .then(cmd("camera", E2eTelephoneServeur::ftCamera, mot("nom"), booleen("on")))
                .then(cmd("raccrocher", E2eTelephoneServeur::ftRaccrocher, mot("nom")))
                .then(cmd("etat", E2eTelephoneServeur::ftEtat, mot("nom"), lieu("a"), lieu("b")))
                .then(cmd("poses", E2eTelephoneServeur::ftPoses, mot("nom")))
                .then(cmd("tete", E2eTelephoneServeur::ftTete, mot("nom"), entier("tangage", -90, 90)))
                .then(cmd("parler", E2eTelephoneServeur::ftParler, mot("nom")))
                .then(cmd("trafic", E2eTelephoneServeur::ftTrafic, lieu("pos")));
    }

    // --------------------------------------------------------------------------------------------- outils

    static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte + FIN), false);
        return 1;
    }

    private static String nettoyer(String texte) {
        return texte.replace(';', ',').replace('[', '(').replace(']', ')').replace('\n', '|').replace(' ', '_');
    }

    static String nom(CommandContext<CommandSourceStack> ctx) {
        return StringArgumentType.getString(ctx, "nom");
    }

    static Optional<JoueurDeTest> present(String nom) {
        JoueurDeTest j = JOUEURS.get(nom);
        if (j == null || !j.connecte() || j.joueur().server.getPlayerList().getPlayer(j.uuid()) != j.joueur()) {
            return Optional.empty();
        }
        return Optional.of(j);
    }

    /** Un joueur, simulé (de cette console) ou réel (Dev) ; vide s'il n'est pas en ligne. */
    static Optional<ServerPlayer> joueur(MinecraftServer serveur, String nom) {
        Optional<JoueurDeTest> j = present(nom);
        if (j.isPresent()) {
            return Optional.of(j.get().joueur());
        }
        return Optional.ofNullable(serveur.getPlayerList().getPlayerByName(nom));
    }

    private static String cles(List<Component> messages) {
        List<String> out = new ArrayList<>();
        for (Component c : messages) {
            if (c.getContents() instanceof TranslatableContents t) {
                out.add(t.getKey());
            } else {
                out.add(nettoyer(c.getString()));
            }
        }
        return "[" + String.join(",", out) + "]";
    }

    private static Optional<PhoneOperator> operateurNomme(MinecraftServer serveur, String nom) {
        return PhoneOperators.get(serveur).byName(nom);
    }

    private static String xyz(BlockPos p) {
        return p.getX() + "," + p.getY() + "," + p.getZ();
    }

    /** Oublie le frein du téléphone ({@code PhoneService.clearThrottle}, de visibilité paquet) : deux gestes d'un tic. */
    static void sansFrein(UUID joueur) {
        try {
            Method m = PhoneService.class.getDeclaredMethod("clearThrottle", UUID.class);
            m.setAccessible(true);
            m.invoke(null, joueur);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("frein du téléphone introuvable", e);
        }
    }

    /** La session du téléphone tenu en main principale, ouverte (et déverrouillée) si besoin. */
    static Optional<PhoneSession> session(ServerPlayer p) {
        Optional<PhoneSession> s = PhoneService.session(p.getUUID());
        if (s.isEmpty()) {
            PhoneService.open(p, InteractionHand.MAIN_HAND);
            s = PhoneService.session(p.getUUID());
            if (s.isPresent()) {
                sansFrein(p.getUUID());
                PhoneService.act(p, new PhoneActionPacket(s.get().id(), PhoneActionPacket.Action.UNLOCK, CODE, "", false));
            }
        }
        return s;
    }

    static PhoneService.Outcome geste(ServerPlayer p, PhoneActionPacket.Action action, String premier) {
        Optional<PhoneSession> s = session(p);
        if (s.isEmpty()) {
            return null;
        }
        sansFrein(p.getUUID());
        return PhoneService.act(p, new PhoneActionPacket(s.get().id(), action, premier, "", false));
    }

    // --------------------------------------------------------------------------------------------- joueurs simulés

    private static int entrer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String nom = nom(ctx);
        if (present(nom).isPresent()) {
            return dire(ctx, "REFUS " + nom + " deja connecte");
        }
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        UUID id = E2eTresorServeur.uuidDe(nom);
        // Aucune pièce créée : la somme de départ est notée donnée avant la première entrée.
        boolean sansDepart = EconomyLedger.get(monde.getServer()).markStartingGiven(id);
        JoueurDeTest j = JoueurDeTest.rejoindre(monde, nom, Vec3.atBottomCenterOf(pos), false, p -> {});
        ServerPlayer p = j.joueur();
        // L'entrée relit la position du playerdata (leçon du 2026-11-14) : il est ramené ici.
        p.teleportTo(monde, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0F, 0F);
        JOUEURS.put(nom, j);
        return dire(ctx, "ENTRE nom=" + nom + " sansDepart=" + sansDepart + " operateur=" + p.hasPermissions(2) + " role="
                + RoleSavedData.get(p.server).book().roleOf(id).id() + " connexion=" + cles(j.composantsALaConnexion())
                + " porte=" + CoinMath.valueOf(dev.oneforallsurvival.economy.PlayerCoins.held(p)));
    }

    private static int quitter(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        Optional<JoueurDeTest> j = present(nom);
        JOUEURS.remove(nom);
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        PhoneService.close(j.get().joueur(), dev.oneforallsurvival.phone.PhoneStatePacket.CloseReason.CLOSED);
        j.get().quitter();
        return dire(ctx, "PARTI nom=" + nom);
    }

    @SubscribeEvent
    public static void onServerStopping(net.minecraftforge.event.server.ServerStoppingEvent event) {
        for (JoueurDeTest j : JOUEURS.values()) {
            if (j.connecte()) {
                j.quitter();
            }
        }
        JOUEURS.clear();
    }

    /** Le joueur pose une antenne (crochet de pose, comme un vrai clic) et fonde son opérateur par le chemin du panneau. */
    private static int fonder(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String nom = nom(ctx);
        // Simulé, ou le vrai client des captures (qui fonde ainsi l'opérateur de sa propre appli « Antenne »).
        Optional<ServerPlayer> j = joueur(ctx.getSource().getServer(), nom);
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        ServerPlayer p = j.get();
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        BlockState etat = PhoneRegistry.ANTENNA.get().defaultBlockState();
        monde.setBlock(pos, etat, 3);
        PhoneRegistry.ANTENNA.get().setPlacedBy(monde, pos, etat, p, new ItemStack(PhoneRegistry.ANTENNA_ITEM.get()));
        Optional<PhoneOperators.Result> r = AntennaBlock.found(p, pos, StringArgumentType.getString(ctx, "operateur"));
        return dire(ctx, "FONDER nom=" + nom + " resultat=" + r.map(x -> x.status().name()).orElse("REFUSE") + " id="
                + r.map(x -> x.operator() == null ? "-" : x.operator().id()).orElse("-"));
    }

    // --------------------------------------------------------------------------------------------- énergie

    private static Block creatif() {
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation("createaddition", "creative_energy"));
        return b == null || b == Blocks.AIR ? null : b;
    }

    private static int source(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        boolean marche = BoolArgumentType.getBool(ctx, "marche");
        Block c = creatif();
        if (marche && c == null) {
            return dire(ctx, "REFUS pas de bloc d'energie creative (pack absent)");
        }
        monde.setBlockAndUpdate(pos, marche ? c.defaultBlockState() : Blocks.STONE.defaultBlockState());
        return dire(ctx, "SOURCE pos=" + xyz(pos) + " bloc=" + BuiltInRegistries.BLOCK.getKey(monde.getBlockState(pos).getBlock()));
    }

    private static int vider(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        if (!(monde.getBlockEntity(pos) instanceof AntennaBlockEntity be)) {
            return dire(ctx, "REFUS pas d'antenne en " + xyz(pos));
        }
        int avant = be.energy().getEnergyStored();
        be.drainEnergy(Integer.MAX_VALUE);
        return dire(ctx, "VIDER avant=" + avant + " apres=" + be.energy().getEnergyStored());
    }

    /**
     * Le fil suspendu de Crafts &amp; Additions : étape 1, un connecteur sur le dessus de la source et un sur le dessus de
     * l'antenne (posés comme par un joueur) ; étape 2 (un tic plus tard au moins), le connecteur de la source tire
     * (« pull »), celui de l'antenne pousse (« push »), et la bobine de cuivre relie les deux.
     */
    private static int fil(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos source = BlockPosArgument.getLoadedBlockPos(ctx, "source");
        BlockPos antenne = BlockPosArgument.getLoadedBlockPos(ctx, "antenne");
        List<String> journal = new ArrayList<>();
        BlockPos cs = source.above();
        BlockPos ca = antenne.above();
        if (IntegerArgumentType.getInteger(ctx, "etape") == 1) {
            ReseauxDev.cliquer(monde, "createaddition:connector", source, Direction.UP, Direction.DOWN, 1, journal);
            ReseauxDev.cliquer(monde, "createaddition:connector", antenne, Direction.UP, Direction.DOWN, 1, journal);
        } else {
            monde.setBlock(cs, ReseauxDev.avec(monde.getBlockState(cs), "mode", "pull"), 3);
            monde.setBlock(ca, ReseauxDev.avec(monde.getBlockState(ca), "mode", "push"), 3);
            ReseauxDev.tirerFil(monde, "createaddition:copper_spool", cs, ca, journal);
        }
        String etats = BuiltInRegistries.BLOCK.getKey(monde.getBlockState(cs).getBlock()).getPath() + ":"
                + ReseauxDev.propriete(monde.getBlockState(cs), "mode") + ","
                + BuiltInRegistries.BLOCK.getKey(monde.getBlockState(ca).getBlock()).getPath() + ":"
                + ReseauxDev.propriete(monde.getBlockState(ca), "mode");
        return dire(ctx, "FIL etats=" + etats + " journal=[" + nettoyer(String.join(" | ", journal)) + "]");
    }

    // --------------------------------------------------------------------------------------------- téléphones

    /** Un téléphone chargé en main principale, ouvert et configuré (code {@value #CODE}), puis fermé. */
    private static int telephone(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        Optional<JoueurDeTest> j = present(nom);
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        ServerPlayer p = j.get().joueur();
        ItemStack phone = new ItemStack(PhoneRegistry.PHONE.get());
        PhoneItem.store(phone, PhoneConfig.capacity());
        Inventory inv = p.getInventory();
        if (!inv.getItem(inv.selected).isEmpty() && !inv.add(inv.getItem(inv.selected).copy())) {
            return dire(ctx, "REFUS inventaire plein");
        }
        inv.setItem(inv.selected, phone);
        PhoneService.Outcome ouvert = PhoneService.open(p, InteractionHand.MAIN_HAND);
        Optional<PhoneSession> s = PhoneService.session(p.getUUID());
        PhoneService.Outcome code = null;
        if (s.isPresent()) {
            sansFrein(p.getUUID());
            code = PhoneService.act(p, new PhoneActionPacket(s.get().id(), PhoneActionPacket.Action.SETUP, CODE, "", false));
        }
        return dire(ctx, "TELEPHONE nom=" + nom + " ouvert=" + ouvert + " code=" + code + " id="
                + PhoneItem.phoneId(p.getMainHandItem()).map(UUID::toString).orElse("-"));
    }

    /** Le joueur demande une carte à cet opérateur par sa feuille « Carte SIM » (geste {@code REQUEST_SIM}). */
    private static int demander(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneOperator> op = operateurNomme(ctx.getSource().getServer(), StringArgumentType.getString(ctx, "operateur"));
        if (j.isEmpty() || op.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom + " operateur=" + op.isPresent());
        }
        ServerPlayer p = j.get().joueur();
        j.get().etatsTelephoneRecus();
        PhoneService.Outcome r = geste(p, PhoneActionPacket.Action.REQUEST_SIM, op.get().id());
        List<dev.oneforallsurvival.phone.PhoneStatePacket> recus = j.get().etatsTelephoneRecus();
        String dernier = recus.isEmpty() ? "-" : recus.get(recus.size() - 1).last().name();
        int demandes = (int) PhoneOperators.get(p.server).requestsOf(op.get().id()).stream()
                .filter(d -> d.player().equals(p.getUUID())).count();
        return dire(ctx, "DEMANDER nom=" + nom + " issue=" + r + " dernier=" + dernier + " demandes=" + demandes);
    }

    /** Le joueur glisse dans son téléphone la première carte de son inventaire (geste {@code INSERT_SIM}). */
    private static int glisser(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        Optional<JoueurDeTest> j = present(nom);
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        ServerPlayer p = j.get().joueur();
        int ou = -1;
        for (int i = 0; i < p.getInventory().getContainerSize() && ou < 0; i++) {
            if (p.getInventory().getItem(i).getItem() instanceof SimCardItem) {
                ou = i;
            }
        }
        if (ou < 0) {
            return dire(ctx, "REFUS aucune carte dans l'inventaire");
        }
        j.get().etatsTelephoneRecus();
        PhoneService.Outcome r = geste(p, PhoneActionPacket.Action.INSERT_SIM, Integer.toString(ou));
        List<dev.oneforallsurvival.phone.PhoneStatePacket> recus = j.get().etatsTelephoneRecus();
        String dernier = recus.isEmpty() ? "-" : recus.get(recus.size() - 1).last().name();
        return dire(ctx, "GLISSER nom=" + nom + " case=" + ou + " issue=" + r + " dernier=" + dernier + " validite="
                + PhoneSims.check(p.server, p.getMainHandItem()) + " cartesRestantes=" + compterCartes(p));
    }

    /** Le fondateur s'émet une carte de son opérateur, à son nom ({@link PhoneSims#issueTo}, comme le panneau). */
    private static int emettre(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        ServerPlayer p = j.get().joueur();
        Optional<PhoneOperator> op = PhoneOperators.get(p.server).byFounder(p.getUUID());
        if (op.isEmpty()) {
            return dire(ctx, "REFUS pas fondateur");
        }
        boolean emise = PhoneSims.issueTo(p, op.get(), p.getUUID(), p.getGameProfile().getName(), EconomyClock.now()).isPresent();
        return dire(ctx, "EMETTRE emise=" + emise + " cartes=" + compterCartes(p));
    }

    private static int compterCartes(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).getItem() instanceof SimCardItem) {
                n++;
            }
        }
        return n;
    }

    /** La carte émise au nom de {@code titulaire}, retirée de l'inventaire du fondateur et remise au titulaire. */
    private static int donner(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> de = joueur(serveur, nom(ctx));
        Optional<JoueurDeTest> vers = present(StringArgumentType.getString(ctx, "titulaire"));
        if (de.isEmpty() || vers.isEmpty()) {
            return dire(ctx, "ABSENT de=" + de.isPresent() + " vers=" + vers.isPresent());
        }
        UUID titulaire = vers.get().uuid();
        PhoneOperators registre = PhoneOperators.get(serveur);
        Inventory inv = de.get().getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Optional<SimCard> carte = SimCardItem.simId(s).flatMap(registre::card);
            if (carte.isPresent() && titulaire.equals(carte.get().holder())) {
                ItemStack pile = inv.removeItemNoUpdate(i);
                inv.setChanged();
                de.get().containerMenu.broadcastChanges();
                boolean mis = vers.get().joueur().getInventory().add(pile);
                return dire(ctx, "DONNER case=" + i + " remis=" + mis + " etat=" + carte.get().state());
            }
        }
        return dire(ctx, "REFUS aucune carte au nom du titulaire chez " + nom(ctx));
    }

    /** Une copie de la première pile de carte de {@code nom} chez {@code vers} (le clic milieu du créatif). */
    private static int copier(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> de = present(nom(ctx));
        Optional<JoueurDeTest> vers = present(StringArgumentType.getString(ctx, "vers"));
        if (de.isEmpty() || vers.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        Inventory inv = de.get().joueur().getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).getItem() instanceof SimCardItem) {
                boolean mis = vers.get().joueur().getInventory().add(inv.getItem(i).copyWithCount(1));
                return dire(ctx, "COPIER case=" + i + " mise=" + mis);
            }
        }
        return dire(ctx, "REFUS aucune carte a copier");
    }

    /** {@code n} cartes de plus émises par la console pour cet opérateur, à des titulaires fictifs (pages de cartes). */
    private static int cartes(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<PhoneOperator> op = operateurNomme(serveur, StringArgumentType.getString(ctx, "operateur"));
        if (op.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        PhoneOperators registre = PhoneOperators.get(serveur);
        int n = IntegerArgumentType.getInteger(ctx, "n");
        for (int i = 0; i < n; i++) {
            registre.issue(op.get().id(), UUID.randomUUID(), "Essai " + (i + 1), net.minecraft.util.RandomSource.create(),
                    EconomyClock.now());
        }
        return dire(ctx, "CARTES total=" + registre.cardsOf(op.get().id()).size());
    }

    /** L'état d'une carte par son identifiant (jamais son numéro). */
    private static int carte(CommandContext<CommandSourceStack> ctx) {
        UUID id;
        try {
            id = UUID.fromString(StringArgumentType.getString(ctx, "id"));
        } catch (IllegalArgumentException e) {
            return dire(ctx, "REFUS identifiant illisible");
        }
        Optional<SimCard> c = PhoneOperators.get(ctx.getSource().getServer()).card(id);
        return dire(ctx, "CARTE etat=" + c.map(x -> x.state().name()).orElse("ABSENTE") + " titulaire="
                + c.map(x -> x.holderName().isEmpty() ? "-" : nettoyer(x.holderName())).orElse("-"));
    }

    /**
     * Les cartes émises par l'opérateur d'identifiant {@code id}, relues au registre (elles y restent après la suppression
     * de l'opérateur, désactivées) : leur nombre par état, et combien sont encore notées dans un téléphone.
     */
    private static int cartesde(CommandContext<CommandSourceStack> ctx) {
        PhoneOperators r = PhoneOperators.get(ctx.getSource().getServer());
        Map<String, Integer> etats = new LinkedHashMap<>();
        List<SimCard> cartes = r.cardsOf(StringArgumentType.getString(ctx, "id"));
        for (SimCard c : cartes) {
            etats.merge(c.state().name(), 1, Integer::sum);
        }
        return dire(ctx, "CARTESDE total=" + cartes.size() + " actives=" + etats.getOrDefault("ACTIVE", 0) + " suspendues="
                + etats.getOrDefault("SUSPENDED", 0) + " desactivees=" + etats.getOrDefault("DEACTIVATED", 0) + " operateurExiste="
                + r.byId(StringArgumentType.getString(ctx, "id")).isPresent());
    }

    /**
     * Une carte de cet opérateur émise par la console au nom de {@code titulaire} (un joueur en ligne, réel ou simulé) et
     * remise dans son inventaire, comme si le fondateur la lui avait tendue (le vrai client des captures n'est pas
     * fondateur de tous les opérateurs).
     */
    private static int remettre(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<PhoneOperator> op = operateurNomme(serveur, StringArgumentType.getString(ctx, "operateur"));
        Optional<ServerPlayer> p = joueur(serveur, StringArgumentType.getString(ctx, "titulaire"));
        if (op.isEmpty() || p.isEmpty()) {
            return dire(ctx, "ABSENT operateur=" + op.isPresent() + " titulaire=" + p.isPresent());
        }
        PhoneOperators registre = PhoneOperators.get(serveur);
        SimCard c = registre.issue(op.get().id(), p.get().getUUID(), p.get().getGameProfile().getName(), p.get().getRandom(),
                EconomyClock.now());
        boolean mise = p.get().getInventory().add(SimCardItem.create(c, op.get().name()));
        p.get().containerMenu.broadcastChanges();
        return dire(ctx, "REMETTRE mise=" + mise + " id=" + c.simId());
    }

    private static int placer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        ServerPlayer p = j.get().joueur();
        p.teleportTo(ctx.getSource().getLevel(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0F, 0F);
        // Relevé dans la même commande : le joueur simulé n'a pas le temps de tomber d'une place sans sol.
        ItemStack main = p.getMainHandItem();
        var st = main.is(PhoneRegistry.PHONE.get()) ? PhoneNetwork.status(p, main, false) : null;
        return dire(ctx, "PLACER pos=" + xyz(p.blockPosition()) + " sim=" + (st == null ? "-" : st.sim()) + " operateur="
                + (st == null ? "-" : nettoyer(st.operatorName())) + " barres=" + (st == null ? -1 : st.bars()));
    }

    /** Ce que voit le téléphone tenu par ce joueur (simulé ou réel) : carte, opérateur, barres, position. */
    private static int etat(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> j = joueur(ctx.getSource().getServer(), nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        ServerPlayer p = j.get();
        StringBuilder phones = new StringBuilder();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(PhoneRegistry.PHONE.get())) {
                var st = PhoneNetwork.status(p, s, false);
                phones.append(i).append(':').append(st.sim()).append(':').append(nettoyer(st.operatorName())).append(':')
                        .append(st.bars()).append(';');
            }
        }
        StringBuilder cartes = new StringBuilder();
        // Une carte n'est authentique que connue du registre ET porteuse de son jeton courant (PhoneSims, UNKNOWN sinon).
        for (PhoneSims.SimChoice c : PhoneSims.choices(p)) {
            cartes.append(c.slot()).append(':').append(c.validity()).append(':')
                    .append(c.validity() != PhoneSims.Validity.UNKNOWN).append(';');
        }
        ItemStack main = p.getMainHandItem();
        var st = main.is(PhoneRegistry.PHONE.get()) ? PhoneNetwork.status(p, main, false) : null;
        return dire(ctx, "ETAT nom=" + p.getGameProfile().getName() + " pos=" + xyz(p.blockPosition()) + " sim="
                + (st == null ? "-" : st.sim()) + " operateur=" + (st == null ? "-" : nettoyer(st.operatorName())) + " barres="
                + (st == null ? -1 : st.bars()) + " titulaire=" + (st == null ? "-" : nettoyer(st.holderName())) + " numero="
                + (st == null || st.number().isEmpty() ? "absent" : "present") + " telephones=[" + phones + "] cartes=[" + cartes
                + "] session=" + PhoneService.session(p.getUUID()).isPresent() + " panneau="
                + OperatorPanels.session(p.getUUID()).isPresent());
    }

    /** Le trajet d'un appel de {@code nom} vers la ligne de {@code vers} (téléphone en main de chacun). */
    private static int appel(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> de = joueur(serveur, nom(ctx));
        Optional<ServerPlayer> vers = joueur(serveur, StringArgumentType.getString(ctx, "vers"));
        if (de.isEmpty() || vers.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        Optional<SimCard> ligne = PhoneSims.line(serveur, vers.get().getMainHandItem());
        if (ligne.isEmpty()) {
            return dire(ctx, "REFUS l'appele n'a pas de ligne");
        }
        GlobalPos ou = GlobalPos.of(vers.get().level().dimension(), vers.get().blockPosition());
        Either<RelayPlanner.Route, RelayFailure> r = PhoneNetwork.route(serveur, de.get(), de.get().getMainHandItem(), false,
                ligne.get().number(), ou);
        if (r.left().isPresent()) {
            return dire(ctx, "APPEL trajet=oui appelant=" + xyz(r.left().get().caller().pos()) + " appele="
                    + xyz(r.left().get().callee().pos()));
        }
        RelayFailure f = r.right().orElseThrow();
        Component texte = f.describe();
        String cle = texte.getContents() instanceof TranslatableContents t ? t.getKey() : "-";
        return dire(ctx, "APPEL trajet=non raison=" + f.reason() + " operateur=" + nettoyer(f.operatorName()) + " cle=" + cle);
    }

    /** Le joueur (sans droit) tente d'ouvrir l'antenne d'un clic droit, main vide, puis de la casser. */
    private static int intrus(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        ServerPlayer p = j.get().joueur();
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ItemStack tenu = p.getMainHandItem().copy();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        p.teleportTo(monde, pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, 180F, 20F);
        j.get().composantsRecus();
        var clic = p.gameMode.useItemOn(p, monde, ItemStack.EMPTY, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, 0.3), Direction.SOUTH, pos, false));
        boolean panneau = OperatorPanels.session(p.getUUID()).isPresent();
        String messagesClic = cles(j.get().composantsRecus());
        boolean casse = p.gameMode.destroyBlock(pos);
        boolean la = monde.getBlockState(pos).is(PhoneRegistry.ANTENNA.get());
        String messagesCasse = cles(j.get().composantsRecus());
        p.setItemInHand(InteractionHand.MAIN_HAND, tenu);
        return dire(ctx, "INTRUS clic=" + clic + " panneau=" + panneau + " messagesClic=" + messagesClic + " casse=" + casse
                + " antenneLa=" + la + " messagesCasse=" + messagesCasse);
    }

    /**
     * Un maire simulé, élu et rendu dans le même tic, joue {@code /operator remove <operateur> <motif>} puis
     * {@code confirm} de sa propre source ; {@code motif} nul : un motif fait de signes de mise en forme seulement, qui
     * doit être refusé (rien d'armé, la confirmation qui suit ne trouve rien).
     */
    private static int maire(CommandContext<CommandSourceStack> ctx, String motif) {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerLevel monde = ctx.getSource().getLevel();
        String op = StringArgumentType.getString(ctx, "operateur");
        Optional<UUID> avant = RoleSavedData.get(serveur).book().mayor();
        String nomAvant = avant.map(id -> {
            ServerPlayer en = serveur.getPlayerList().getPlayer(id);
            if (en != null) {
                return en.getGameProfile().getName();
            }
            for (String n : List.of("Dev", E2eTresorServeur.AGENT)) {
                if (id.equals(E2eTresorServeur.uuidDe(n))) {
                    return n;
                }
            }
            return serveur.getProfileCache() == null ? null
                    : serveur.getProfileCache().get(id).map(g -> g.getName()).orElse(null);
        }).orElse(null);
        if (avant.isPresent() && nomAvant == null) {
            return dire(ctx, "REFUS maire d'avant introuvable");
        }
        EconomyLedger.get(serveur).markStartingGiven(E2eTresorServeur.uuidDe("Maire"));
        JoueurDeTest maire = JoueurDeTest.rejoindre(monde, "Maire", Vec3.atBottomCenterOf(monde.getSharedSpawnPos()), false,
                p -> {});
        var console = serveur.createCommandSourceStack();
        try {
            serveur.getCommands().performPrefixedCommand(console, "role mayor set Maire");
            boolean elu = RoleSavedData.get(serveur).book().mayor().map(maire.uuid()::equals).orElse(false);
            maire.composantsRecus();
            maire.clesRecues();
            // Deux signes de mise en forme (U+00A7) : rien ne reste après le nettoyage du motif.
            String m = motif == null ? String.valueOf((char) 0xA7).repeat(2) : motif;
            int r1 = serveur.getCommands().performPrefixedCommand(maire.joueur().createCommandSourceStack(),
                    "operator remove " + op + " " + m);
            List<String> cles1 = new ArrayList<>(maire.clesRecues());
            int r2 = serveur.getCommands().performPrefixedCommand(maire.joueur().createCommandSourceStack(),
                    "operator remove " + op + " confirm");
            List<String> cles2 = new ArrayList<>(maire.clesRecues());
            return dire(ctx, "MAIRE elu=" + elu + " operateurMc=" + maire.joueur().hasPermissions(2) + " demande=" + r1
                    + " clesDemande=[" + String.join(",", cles1) + "] confirme=" + r2 + " clesConfirme=["
                    + String.join(",", cles2) + "] existe=" + operateurNomme(serveur, op).isPresent());
        } finally {
            if (nomAvant == null) {
                serveur.getCommands().performPrefixedCommand(console, "role mayor remove");
            } else {
                serveur.getCommands().performPrefixedCommand(console, "role mayor set " + nomAvant);
            }
            maire.quitter();
        }
    }

    // --------------------------------------------------------------------------------------------- lectures

    /**
     * L'opérateur : tarifs, plafond, caisse, demandes, cartes (état et titulaire, jamais le numéro), antennes (en service,
     * consommation du dernier tic et du jour). {@code ABSENT} s'il n'existe pas.
     */
    private static int operateur(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        PhoneOperators r = PhoneOperators.get(serveur);
        Optional<PhoneOperator> found = operateurNomme(serveur, StringArgumentType.getString(ctx, "operateur"));
        if (found.isEmpty()) {
            return dire(ctx, "ABSENT plafond=" + r.tariffCap());
        }
        PhoneOperator op = found.get();
        long now = serveur.overworld().getGameTime();
        StringBuilder antennes = new StringBuilder();
        int enService = 0;
        for (AntennaRecord a : r.antennasOf(op.id())) {
            boolean service = AntennaBlockEntity.inService(a, now);
            enService += service ? 1 : 0;
            antennes.append(xyz(a.pos())).append(':').append(service).append(':').append(a.last().standby()).append('+')
                    .append(a.last().clients()).append('+').append(a.last().traffic()).append(':').append(a.feToday()).append(':')
                    .append(a.id().equals(op.mainAntenna())).append(';');
        }
        StringBuilder cartes = new StringBuilder();
        Map<String, Integer> etats = new LinkedHashMap<>();
        for (SimCard c : r.cardsOf(op.id())) {
            etats.merge(c.state().name(), 1, Integer::sum);
            if (!c.holderName().startsWith("Essai ")) {
                cartes.append(c.simId()).append(':').append(c.holderName().isEmpty() ? "-" : nettoyer(c.holderName())).append(':')
                        .append(c.state()).append(':').append(c.phoneId() != null).append(';');
            }
        }
        StringBuilder demandes = new StringBuilder();
        for (SimRequest d : r.requestsOf(op.id())) {
            demandes.append(d.id()).append(':').append(nettoyer(d.playerName())).append(';');
        }
        return dire(ctx, "OPERATEUR id=" + op.id() + " nom=[" + op.name() + "] fondateur=" + op.founderName() + " tarif="
                + op.tariff() + " tarifDemain=" + (op.nextTariff() == null ? "-" : op.nextTariff()) + " plafond=" + r.tariffCap()
                + " caisse=" + CoinMath.valueOf(op.till()) + " actives=" + r.activeCards(op.id()) + " etats=" + etats.toString()
                .replace(' ', '_') + " enService=" + enService + " antennes=[" + antennes + "] cartes=[" + cartes + "] demandes=["
                + demandes + "]");
    }

    /** Le bloc en {@code pos} : antenne ou non, état, réserve, en service, ticket, chunk, distance du joueur le plus proche. */
    private static int antenne(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel monde = ctx.getSource().getLevel();
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        boolean charge = monde.isLoaded(pos);
        double plusPres = Double.MAX_VALUE;
        for (ServerPlayer p : monde.getServer().getPlayerList().getPlayers()) {
            if (p.level() == monde) {
                plusPres = Math.min(plusPres, Math.sqrt(p.distanceToSqr(Vec3.atCenterOf(pos))));
            }
        }
        String base = " charge=" + charge + " ticket=" + AntennaChunks.isHeld(monde, pos) + " joueurs="
                + monde.getServer().getPlayerList().getPlayerCount() + " plusPres=" + (plusPres == Double.MAX_VALUE ? -1 : (long) plusPres);
        if (!charge || !(monde.getBlockEntity(pos) instanceof AntennaBlockEntity be)) {
            return dire(ctx, "ANTENNE absente=true" + base);
        }
        boolean service = be.record().map(r -> AntennaBlockEntity.inService(r, monde.getGameTime())).orElse(false);
        return dire(ctx, "ANTENNE absente=false etat=" + monde.getBlockState(pos).getValue(ElectricMachineBlock.STATE)
                + " reserve=" + be.energy().getEnergyStored() + " inscrite=" + be.record().isPresent() + " enService=" + service
                + " operateur=" + be.operator().map(PhoneOperator::name).orElse("-") + " parTic=" + be.breakdown().total() + base);
    }

    private static int attente(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        HeldGoods.Pending p = HeldGoods.get(ctx.getSource().getServer()).pendingFor(E2eTresorServeur.uuidDe(nom));
        return dire(ctx, "ATTENTE nom=" + nom + " valeur=" + CoinMath.valueOf(p.coins()) + " objets=" + p.items().size());
    }

    private static int jour(CommandContext<CommandSourceStack> ctx) {
        LocalDate jour = EconomyCalendar.payDay(EconomyClock.now(), EconomyCalendar.configuredZone(), EconomyConfig.payHour());
        long minutes = Math.floorDiv(HorlogeDEssai.decalage() + 59_999L, 60_000L);
        return dire(ctx, "JOUR jour=" + jour + " decalage=" + minutes);
    }

    // --------------------------------------------------------------------------------------------- messages (lot T3, tâche 11)

    /** Le numéro de chaque joueur vu en ligne avec une carte, pour écrire à un joueur parti ({@code nom -> numéro}). */
    private static final Map<String, String> NUMEROS = new LinkedHashMap<>();

    private static String texteDe(String code) {
        return "Essai T3 " + code;
    }

    /** La carte du téléphone tenu par ce joueur en ligne, ou, à défaut, celle dont on a gardé le numéro. */
    private static Optional<SimCard> carte(MinecraftServer serveur, String nom) {
        Optional<ServerPlayer> p = joueur(serveur, nom);
        if (p.isPresent()) {
            Optional<SimCard> c = PhoneSims.line(serveur, p.get().getMainHandItem());
            c.ifPresent(x -> NUMEROS.put(nom, x.number()));
            if (c.isPresent()) {
                return c;
            }
        }
        String numero = NUMEROS.get(nom);
        return numero == null ? Optional.empty() : PhoneNetwork.lineOf(serveur, numero);
    }

    /** Le fil de {@code carte} avec {@code numero} : sens et état de chaque message, non lus ; jamais le texte. */
    private static String resume(MinecraftServer serveur, SimCard carte, String numero, String suffixe) {
        PhoneMessages store = PhoneMessages.get(serveur);
        List<Message> fil = store.thread(carte.simId(), numero);
        List<String> etats = new ArrayList<>();
        for (Message m : fil) {
            etats.add(m.dir() + "." + m.status());
        }
        return "n" + suffixe + "=" + fil.size() + " fil" + suffixe + "=[" + String.join(";", etats) + "] nonLus" + suffixe + "="
                + store.unread(carte.simId(), numero);
    }

    private static String genres(List<PhoneMessageStatePacket> recus) {
        List<String> out = new ArrayList<>();
        for (PhoneMessageStatePacket r : recus) {
            out.add(r.kind().name());
        }
        return "[" + String.join(";", out) + "]";
    }

    private static String cleDe(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : "-";
    }

    /** Un geste de messagerie par le vrai paquet, session ouverte et déverrouillée, frein des gestes oublié. */
    private static boolean geste(JoueurDeTest j, PhoneMessageActionPacket.Action action, String numero, String texte) {
        Optional<PhoneSession> s = session(j.joueur());
        if (s.isEmpty()) {
            return false;
        }
        sansFrein(j.uuid());
        j.envoyer(new PhoneMessageActionPacket(s.get().id(), action, numero, texte));
        return true;
    }

    /** « nom » écrit à « vers » : issue, paquets reçus des deux côtés, fil rangé des deux côtés. */
    private static int msgEnvoyer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        String vers = StringArgumentType.getString(ctx, "vers");
        String code = StringArgumentType.getString(ctx, "code");
        Optional<JoueurDeTest> de = present(nom);
        Optional<SimCard> carteDe = carte(serveur, nom);
        Optional<SimCard> carteVers = carte(serveur, vers);
        String numeroVers = carteVers.map(SimCard::number).orElse(NUMEROS.get(vers));
        if (de.isEmpty() || carteDe.isEmpty() || numeroVers == null) {
            return dire(ctx, "ABSENT de=" + de.isPresent() + " carteDe=" + carteDe.isPresent() + " numeroVers=" + (numeroVers != null));
        }
        Optional<JoueurDeTest> cible = present(vers);
        de.get().etatsMessageRecus();
        cible.ifPresent(c -> {
            c.etatsMessageRecus();
            c.clesRecues();
            c.sonsNommesRecus();
        });
        if (!geste(de.get(), PhoneMessageActionPacket.Action.SEND, numeroVers, texteDe(code))) {
            return dire(ctx, "REFUS pas de session");
        }
        List<PhoneMessageStatePacket> recusDe = de.get().etatsMessageRecus();
        PhoneMessageStatePacket issue = recusDe.stream().filter(r -> r.kind() == PhoneMessageStatePacket.Kind.OUTCOME).findFirst()
                .orElse(null);
        List<Message> fil = PhoneMessages.get(serveur).thread(carteDe.get().simId(), numeroVers);
        boolean texteOk = !fil.isEmpty() && fil.get(fil.size() - 1).text().equals(texteDe(code));
        String cote = cible.map(c -> {
            List<PhoneMessageStatePacket> recus = c.etatsMessageRecus();
            return " genresVers=" + genres(recus) + " barreVers=" + c.clesRecues().contains(MessageUpdates.INCOMING) + " sonVers="
                    + c.sonsNommesRecus().contains("minecraft:block.note_block.chime");
        }).orElse(" genresVers=hors_ligne barreVers=false sonVers=false");
        return dire(ctx, "MSG_ENVOYER issue=" + (issue == null ? "-" : issue.outcome().name()) + " cle=" + (issue == null ? "-" : cleDe(issue.message()))
                + " texteOk=" + texteOk + " genresDe=" + genres(recusDe) + cote + " "
                + resume(serveur, carteDe.get(), numeroVers, "De") + " "
                + carteVers.map(c -> resume(serveur, c, carteDe.get().number(), "Vers")).orElse("nVers=-1 filVers=[] nonLusVers=-1"));
    }

    /** « nom » renvoie le premier message non distribué de sa conversation avec « vers ». */
    private static int msgRenvoyer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        String vers = StringArgumentType.getString(ctx, "vers");
        Optional<JoueurDeTest> de = present(nom);
        Optional<SimCard> carteDe = carte(serveur, nom);
        Optional<SimCard> carteVers = carte(serveur, vers);
        if (de.isEmpty() || carteDe.isEmpty() || carteVers.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        List<Message> avant = PhoneMessages.get(serveur).thread(carteDe.get().simId(), carteVers.get().number());
        Optional<Message> cible = avant.stream().filter(m -> m.dir() == Message.Direction.OUT
                && m.status() == Message.Status.UNDELIVERED).findFirst();
        if (cible.isEmpty()) {
            return dire(ctx, "REFUS aucun message non distribue");
        }
        present(vers).ifPresent(JoueurDeTest::etatsMessageRecus);
        de.get().etatsMessageRecus();
        if (!geste(de.get(), PhoneMessageActionPacket.Action.RESEND, carteVers.get().number(), cible.get().id().toString())) {
            return dire(ctx, "REFUS pas de session");
        }
        List<PhoneMessageStatePacket> recusDe = de.get().etatsMessageRecus();
        PhoneMessageStatePacket issue = recusDe.stream().filter(r -> r.kind() == PhoneMessageStatePacket.Kind.OUTCOME).findFirst()
                .orElse(null);
        List<Message> apres = PhoneMessages.get(serveur).thread(carteDe.get().simId(), carteVers.get().number());
        boolean memeId = apres.stream().anyMatch(m -> m.id().equals(cible.get().id()) && m.status() == Message.Status.SENT);
        return dire(ctx, "MSG_RENVOYER issue=" + (issue == null ? "-" : issue.outcome().name()) + " cle=" + (issue == null ? "-" : cleDe(issue.message()))
                + " memeId=" + memeId + " genresDe=" + genres(recusDe) + " " + resume(serveur, carteDe.get(), carteVers.get().number(), "De")
                + " " + resume(serveur, carteVers.get(), carteDe.get().number(), "Vers"));
    }

    /** « nom » ouvre sa conversation avec « vers » : elle est marquée lue, le fil et la liste lui reviennent. */
    private static int msgOuvrir(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        Optional<JoueurDeTest> j = present(nom);
        Optional<SimCard> moi = carte(serveur, nom);
        Optional<SimCard> lui = carte(serveur, StringArgumentType.getString(ctx, "vers"));
        if (j.isEmpty() || moi.isEmpty() || lui.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        int avant = PhoneMessages.get(serveur).unread(moi.get().simId(), lui.get().number());
        j.get().etatsMessageRecus();
        if (!geste(j.get(), PhoneMessageActionPacket.Action.OPEN, lui.get().number(), "")) {
            return dire(ctx, "REFUS pas de session");
        }
        List<PhoneMessageStatePacket> recus = j.get().etatsMessageRecus();
        return dire(ctx, "MSG_OUVRIR nonLusAvant=" + avant + " nonLusApres=" + PhoneMessages.get(serveur).unread(moi.get().simId(), lui.get().number())
                + " genres=" + genres(recus));
    }

    /** « nom » signale qu'il écrit à « vers » : le signal n'arrive que si l'écran de « vers » est ouvert et déverrouillé. */
    private static int msgEcrit(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        String vers = StringArgumentType.getString(ctx, "vers");
        Optional<JoueurDeTest> de = present(nom);
        Optional<JoueurDeTest> dest = present(vers);
        Optional<SimCard> lui = carte(serveur, vers);
        if (de.isEmpty() || dest.isEmpty() || lui.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        dest.get().etatsMessageRecus();
        if (!geste(de.get(), PhoneMessageActionPacket.Action.TYPING, lui.get().number(), "")) {
            return dire(ctx, "REFUS pas de session");
        }
        List<PhoneMessageStatePacket> recus = dest.get().etatsMessageRecus();
        boolean signal = recus.stream().anyMatch(r -> r.kind() == PhoneMessageStatePacket.Kind.TYPING);
        return dire(ctx, "MSG_ECRIT signal=" + signal + " genresVers=" + genres(recus) + " ecranVers="
                + PhoneService.session(dest.get().uuid()).isPresent());
    }

    private static int msgFermer(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        PhoneService.close(j.get().joueur(), dev.oneforallsurvival.phone.PhoneStatePacket.CloseReason.CLOSED);
        return dire(ctx, "MSG_FERMER ecran=" + PhoneService.session(j.get().uuid()).isPresent());
    }

    /** Le fil de « nom » avec « vers » (« vers » peut être parti : son numéro est gardé), sans rien changer. */
    private static int msgFil(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<SimCard> moi = carte(serveur, nom(ctx));
        Optional<SimCard> lui = carte(serveur, StringArgumentType.getString(ctx, "vers"));
        if (moi.isEmpty() || lui.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        return dire(ctx, "MSG_FIL " + resume(serveur, moi.get(), lui.get().number(), "De") + " "
                + resume(serveur, lui.get(), moi.get().number(), "Vers"));
    }

    /**
     * Après une relance : l'unique conversation de « nom » et son miroir chez l'autre carte (retrouvée par le numéro, sans
     * qu'elle soit en ligne) ; le numéro de l'autre est gardé sous le nom {@code autre} pour les envois suivants.
     */
    private static int msgMiroir(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<SimCard> moi = carte(serveur, nom(ctx));
        if (moi.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        List<PhoneMessages.Conversation> conversations = PhoneMessages.get(serveur).conversations(moi.get().simId());
        if (conversations.size() != 1) {
            return dire(ctx, "REFUS conversations=" + conversations.size());
        }
        String numero = conversations.get(0).number();
        Optional<SimCard> lui = PhoneNetwork.lineOf(serveur, numero);
        if (lui.isEmpty()) {
            return dire(ctx, "REFUS carte_de_l_autre_introuvable");
        }
        NUMEROS.put(StringArgumentType.getString(ctx, "autre"), numero);
        return dire(ctx, "MSG_MIROIR conversations=1 " + resume(serveur, moi.get(), numero, "De") + " "
                + resume(serveur, lui.get(), moi.get().number(), "Vers"));
    }

    /**
     * Le canal du mod vu du serveur dédié avec le pack : sa version, puis ce que Forge répond à un client ou à un serveur
     * d'un protocole plus ancien (les fonctions mêmes que Forge appelle à la connexion, par réflexion : ce n'est pas la
     * connexion d'un vrai client ancien).
     */
    private static int protocole(CommandContext<CommandSourceStack> ctx) {
        try {
            java.lang.reflect.Field champ = net.minecraftforge.network.simple.SimpleChannel.class.getDeclaredField("instance");
            champ.setAccessible(true);
            Object instance = champ.get(dev.oneforallsurvival.bench.BenchNetwork.CHANNEL);
            Method version = instance.getClass().getDeclaredMethod("getNetworkProtocolVersion");
            Method client = instance.getClass().getDeclaredMethod("tryClientVersionOnServer", String.class);
            Method serveur = instance.getClass().getDeclaredMethod("tryServerVersionOnClient", String.class);
            version.setAccessible(true);
            client.setAccessible(true);
            serveur.setAccessible(true);
            StringBuilder refuses = new StringBuilder();
            for (String ancien : new String[] {"10", "11", "12", "13", "14", "15", "16", "17", "18", "19", "20", "21", "22", "23", "24", "25", "26", "27", "28", "29", "30", "31", "32", "33", "34", "35", "36", "37", "38", "39", "40", "41", "42", "43"}) {
                refuses.append(ancien).append(':').append(!(Boolean) client.invoke(instance, ancien) && !(Boolean) serveur.invoke(instance, ancien))
                        .append(';');
            }
            return dire(ctx, "PROTOCOLE version=" + version.invoke(instance) + " refuses=[" + refuses + "] accepte25="
                    + ((Boolean) client.invoke(instance, "44") && (Boolean) serveur.invoke(instance, "44")));
        } catch (ReflectiveOperationException e) {
            return dire(ctx, "PROTOCOLE illisible=" + nettoyer(String.valueOf(e)));
        }
    }

    // --------------------------------------------------------------------------------------------- photos (lot T4, tâche 10)

    /** Ce qu'on a envoyé : de quoi juger l'entrée d'index et la relecture (empreinte courte, jamais l'image). */
    private record Attendu(String sha, int octets, boolean selfie) {}

    private static final Map<String, Attendu> ATTENDUS = new LinkedHashMap<>();
    /** Les états de photos reçus par chaque joueur simulé, gardés jusqu'à ce qu'une commande les juge. */
    private static final Map<String, List<PhoneMediaStatePacket>> MEDIA = new LinkedHashMap<>();
    /** Relectures de fichier : absent tant que la lecture n'est pas finie, octets (ou vide si absente) ensuite. */
    private static final Map<UUID, Optional<byte[]>> RELUES = new LinkedHashMap<>();
    private static final java.util.Set<UUID> RELECTURES = new java.util.HashSet<>();

    private static String sha(byte[] octets) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(octets))
                    .substring(0, 16);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static List<PhoneMediaStatePacket> media(String nom) {
        List<PhoneMediaStatePacket> l = MEDIA.computeIfAbsent(nom, k -> new ArrayList<>());
        present(nom).ifPresent(j -> l.addAll(j.etatsMediaRecus()));
        return l;
    }

    private static PhotoStore.Engine moteur(MinecraftServer serveur) {
        return PhotoStore.engine(serveur);
    }

    private static UUID uuidDe(MinecraftServer serveur, String nom) {
        return joueur(serveur, nom).map(ServerPlayer::getUUID).orElse(E2eTresorServeur.uuidDe(nom));
    }

    private static UUID photoDe(CommandContext<CommandSourceStack> ctx) {
        return UuidArgument.getUuid(ctx, "photo");
    }

    private static String liste(java.util.Collection<?> c) {
        return "[" + c.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(";")) + "]";
    }

    private static byte[] morceau(byte[] jpeg, int rang) {
        int de = rang * PhotoRules.CHUNK_BYTES;
        return java.util.Arrays.copyOfRange(jpeg, de, Math.min(jpeg.length, de + PhotoRules.CHUNK_BYTES));
    }

    /** Début, tous les morceaux dans l'ordre, fin : un envoi complet, par les vrais paquets. */
    private static void envoyerTout(JoueurDeTest j, int session, int upload, byte[] jpeg, boolean selfie) {
        int total = PhotoUploads.totalFor(jpeg.length);
        j.envoyer(PhoneMediaUploadPacket.begin(session, upload, jpeg.length, selfie));
        for (int i = 0; i < total; i++) {
            j.envoyer(PhoneMediaUploadPacket.chunk(session, upload, i, total, morceau(jpeg, i)));
        }
        j.envoyer(PhoneMediaUploadPacket.end(session, upload));
    }

    private static int photoEnvoyer(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        int upload = IntegerArgumentType.getInteger(ctx, "upload");
        int graine = IntegerArgumentType.getInteger(ctx, "graine");
        int taille = IntegerArgumentType.getInteger(ctx, "taille");
        boolean selfie = BoolArgumentType.getBool(ctx, "selfie");
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        // Une vraie image 640 x 360 ; avec une taille, gonflée d'un commentaire JPEG pour tenir sur plusieurs morceaux.
        byte[] jpeg = taille > 0 ? PhotoEnvoiGameTests.image(graine, taille) : PhotoStockageGameTests.vraieImage(graine);
        media(nom);
        ATTENDUS.put(nom + "#" + upload, new Attendu(sha(jpeg), jpeg.length, selfie));
        sansFrein(j.get().uuid());
        envoyerTout(j.get(), s.get().id(), upload, jpeg, selfie);
        return dire(ctx, "PHOTO_ENVOYER nom=" + nom + " upload=" + upload + " octets=" + jpeg.length + " morceaux="
                + PhotoUploads.totalFor(jpeg.length) + " sha=" + sha(jpeg));
    }

    private static int photoIssue(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        int upload = IntegerArgumentType.getInteger(ctx, "upload");
        List<PhoneMediaStatePacket> recus = media(nom);
        PhoneMediaStatePacket o = recus.stream().filter(p -> p.kind() == PhoneMediaStatePacket.Kind.OUTCOME && p.upload() == upload)
                .findFirst().orElse(null);
        if (o == null) {
            return dire(ctx, "PHOTO_ISSUE issue=-");
        }
        Attendu a = ATTENDUS.get(nom + "#" + upload);
        Optional<JoueurDeTest> j = present(nom);
        UUID joueur = uuidDe(serveur, nom);
        UUID telephone = j.flatMap(x -> telephoneDe(x.joueur())).orElse(new UUID(0L, 0L));
        boolean stockee = o.outcome() == PhotoStore.Outcome.STORED;
        PhotoStore.Engine m = moteur(serveur);
        Optional<PhotoIndex.Entry> e = stockee ? m.index().get(o.photo()) : Optional.empty();
        boolean entreeOk = a != null && e.isPresent() && e.get().author().equals(joueur) && e.get().phoneId().equals(telephone)
                && e.get().bytes() == a.octets() && e.get().selfie() == a.selfie() && e.get().live();
        int galerieVue = -1;
        for (PhoneMediaStatePacket p : recus) {
            if (p.kind() == PhoneMediaStatePacket.Kind.GALLERY) {
                galerieVue = p.photos().size();
            }
        }
        return dire(ctx, "PHOTO_ISSUE issue=" + o.outcome() + " photo=" + (stockee ? o.photo() : "-") + " sha="
                + (a == null ? "-" : a.sha()) + " entreeOk=" + entreeOk + " galerieVue=" + galerieVue + " galerieServeur="
                + PhoneGallery.get(serveur).count(telephone) + " quota=" + m.index().countBy(joueur) + " fichiers="
                + m.files().present().size() + " enCours=" + PhotoActions.uploading(joueur) + " retenus="
                + PhotoActions.uploadReservedBytes(joueur));
    }

    /** Relit le fichier d'une photo sur le fil des entrées-sorties : « pret=false » tant que la lecture n'est pas finie. */
    private static int photoRelu(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        UUID photo = photoDe(ctx);
        String sha = StringArgumentType.getString(ctx, "sha");
        if (BoolArgumentType.getBool(ctx, "neuf")) {
            RELUES.remove(photo);
            RELECTURES.remove(photo);
        }
        if (RELECTURES.add(photo)) {
            PhotoStore.read(serveur, photo, octets -> RELUES.put(photo, octets));
            return dire(ctx, "PHOTO_RELU pret=false");
        }
        Optional<byte[]> lu = RELUES.get(photo);
        if (lu == null) {
            return dire(ctx, "PHOTO_RELU pret=false");
        }
        return dire(ctx, "PHOTO_RELU pret=true present=" + lu.isPresent() + " octets=" + lu.map(b -> b.length).orElse(-1)
                + " identique=" + lu.map(b -> sha(b).equals(sha)).orElse(false));
    }

    private static String refus(JoueurDeTest j, Runnable envois) {
        j.etatsMediaRecus();
        envois.run();
        String r = "-";
        for (PhoneMediaStatePacket p : j.etatsMediaRecus()) {
            if (p.kind() == PhoneMediaStatePacket.Kind.OUTCOME) {
                r = p.outcome().name();
                break;
            }
        }
        return r;
    }

    /** Des morceaux hors bornes, par les vrais paquets : chacun refusé, rien d'écrit, rien de retenu (revue, point 1). */
    private static int photoHors(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        Optional<JoueurDeTest> present = present(nom);
        Optional<PhoneSession> s = present.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        JoueurDeTest j = present.get();
        int sid = s.get().id();
        sansFrein(j.uuid());
        PhotoStore.Engine m = moteur(serveur);
        int quotaAvant = m.index().countBy(j.uuid());
        int fichiersAvant = m.files().present().size();
        byte[] jpeg = PhotoEnvoiGameTests.image(2, 2 * PhotoRules.CHUNK_BYTES + 500);
        int total = PhotoUploads.totalFor(jpeg.length);
        String horsOrdre = refus(j, () -> {
            j.envoyer(PhoneMediaUploadPacket.begin(sid, 1, jpeg.length, false));
            j.envoyer(PhoneMediaUploadPacket.chunk(sid, 1, 1, total, morceau(jpeg, 1)));
        });
        j.envoyer(PhoneMediaUploadPacket.end(sid, 1));
        j.etatsMediaRecus();
        String court = refus(j, () -> {
            j.envoyer(PhoneMediaUploadPacket.begin(sid, 2, jpeg.length, false));
            j.envoyer(PhoneMediaUploadPacket.chunk(sid, 2, 0, total, new byte[PhotoRules.CHUNK_BYTES - 1]));
        });
        String menteur = refus(j, () -> j.envoyer(new PhoneMediaUploadPacket(sid, PhoneMediaUploadPacket.Part.BEGIN, 3, 0,
                total + 1, jpeg.length, false, new byte[0])));
        String gros = refus(j, () -> j.envoyer(PhoneMediaUploadPacket.begin(sid, 4, PhoneConfig.photoMaxBytes() + 1, false)));
        j.envoyer(PhoneMediaUploadPacket.begin(sid, 5, jpeg.length, false));
        for (int i = 0; i < total - 1; i++) {
            j.envoyer(PhoneMediaUploadPacket.chunk(sid, 5, i, total, morceau(jpeg, i)));
        }
        boolean silence = j.etatsMediaRecus().isEmpty();
        String incomplet = refus(j, () -> j.envoyer(PhoneMediaUploadPacket.end(sid, 5)));
        byte[] fausse = new byte[jpeg.length];
        java.util.Arrays.fill(fausse, (byte) 7);
        String pasJpeg = refus(j, () -> {
            j.envoyer(PhoneMediaUploadPacket.begin(sid, 6, fausse.length, false));
            for (int i = 0; i < total; i++) {
                j.envoyer(PhoneMediaUploadPacket.chunk(sid, 6, i, total, morceau(fausse, i)));
            }
            j.envoyer(PhoneMediaUploadPacket.end(sid, 6));
        });
        j.envoyer(PhoneMediaUploadPacket.begin(sid, 7, jpeg.length, false));
        j.envoyer(PhoneMediaUploadPacket.chunk(sid, 7, 0, total, morceau(jpeg, 0)));
        boolean ouvert = PhotoActions.uploading(j.uuid());
        String doublon = refus(j, () -> j.envoyer(PhoneMediaUploadPacket.begin(sid, 8, jpeg.length, false)));
        boolean premierGarde = PhotoActions.uploading(j.uuid());
        j.envoyer(PhoneMediaUploadPacket.cancel(sid, 7));
        j.etatsMediaRecus();
        return dire(ctx, "PHOTO_HORS horsOrdre=" + horsOrdre + " court=" + court + " menteur=" + menteur + " gros=" + gros
                + " bonsMorceauxSilencieux=" + silence + " incomplet=" + incomplet + " pasJpeg=" + pasJpeg + " ouvert=" + ouvert
                + " double=" + doublon + " premierGarde=" + premierGarde + " enCours=" + PhotoActions.uploading(j.uuid())
                + " retenus=" + PhotoActions.uploadReservedBytes(j.uuid()) + " quotaInchange="
                + (m.index().countBy(j.uuid()) == quotaAvant) + " fichiersInchanges=" + (m.files().present().size() == fichiersAvant));
    }

    /** {@code n} photos d'affilée (envois 100, 101…) : le frein des photos par minute juge les dernières. */
    private static int photoRafale(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        int n = IntegerArgumentType.getInteger(ctx, "n");
        int graine = IntegerArgumentType.getInteger(ctx, "graine");
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        media(nom);
        sansFrein(j.get().uuid());
        for (int i = 0; i < n; i++) {
            byte[] jpeg = PhotoStockageGameTests.vraieImage(graine + i);
            ATTENDUS.put(nom + "#" + (100 + i), new Attendu(sha(jpeg), jpeg.length, false));
            envoyerTout(j.get(), s.get().id(), 100 + i, jpeg, false);
        }
        return dire(ctx, "PHOTO_RAFALE envois=" + n);
    }

    private static int photoRafaleBilan(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        List<PhoneMediaStatePacket> sorties = media(nom).stream()
                .filter(p -> p.kind() == PhoneMediaStatePacket.Kind.OUTCOME && p.upload() >= 100)
                .sorted(java.util.Comparator.comparingInt(PhoneMediaStatePacket::upload)).toList();
        List<String> issues = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        List<String> shas = new ArrayList<>();
        for (PhoneMediaStatePacket p : sorties) {
            issues.add(p.outcome().name());
            if (p.outcome() == PhotoStore.Outcome.STORED) {
                ids.add(p.photo().toString());
                shas.add(ATTENDUS.get(nom + "#" + p.upload()).sha());
            }
        }
        return dire(ctx, "PHOTO_RAFALE_BILAN n=" + sorties.size() + " issues=" + liste(issues) + " ids=" + liste(ids) + " shas="
                + liste(shas) + " quota=" + moteur(serveur).index().countBy(uuidDe(serveur, nom)));
    }

    /** Abaisse (ou rend) le plafond de photos du joueur : le quota atteint se joue avec les vrais paquets, sans attendre. */
    private static int photoQuota(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        if (!BoolArgumentType.getBool(ctx, "actif")) {
            PhotoStore.overrideForTests(null, null);
            return dire(ctx, "PHOTO_QUOTA actif=false plafond=" + PhoneConfig.photosPerPlayer());
        }
        UUID auteur = uuidDe(serveur, nom);
        int n = moteur(serveur).index().countBy(auteur);
        PhotoStore.Limits l = PhotoStore.limits();
        PhotoStore.overrideForTests(null, new PhotoStore.Limits(l.maxBytes(), l.maxWidth(), l.maxHeight(), n, l.serverMax(), 1000));
        PhotoStore.Engine m = moteur(serveur);
        return dire(ctx, "PHOTO_QUOTA actif=true plafond=" + m.limits().perPlayer() + " quota=" + m.index().countBy(auteur)
                + " fichiers=" + m.files().present().size());
    }

    private static Optional<UUID> telephoneDe(ServerPlayer p) {
        return PhoneService.session(p.getUUID()).map(PhoneSession::phoneId);
    }

    /** Les lignes d'un fil : sens, photo, état, photo retirée ; jamais le texte. */
    private static String lignesFil(MinecraftServer serveur, SimCard carte, String numero) {
        PhotoStore.Engine m = moteur(serveur);
        List<String> out = new ArrayList<>();
        for (Message msg : PhoneMessages.get(serveur).thread(carte.simId(), numero)) {
            boolean retiree = msg.photo() != null && m.index().get(msg.photo()).filter(PhotoIndex.Entry::live).isEmpty();
            out.add(msg.dir().name().toLowerCase(java.util.Locale.ROOT) + ":" + (msg.photo() == null ? "-" : msg.photo()) + ":"
                    + msg.status() + ":" + retiree);
        }
        return liste(out);
    }

    private static int energie(ServerLevel monde, BlockPos pos) {
        return monde.getBlockEntity(pos) instanceof AntennaBlockEntity be ? be.energy().getEnergyStored() : -1;
    }

    /**
     * Partage d'une photo de la galerie de {@code nom} à {@code vers} dans Messages (geste {@code SEND_PHOTO}), les deux
     * antennes du trajet relevées dans la même commande (aucun tic entre les deux relevés : la source ne recharge pas).
     */
    private static int photoPartager(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerLevel monde = ctx.getSource().getLevel();
        String nom = nom(ctx);
        String vers = StringArgumentType.getString(ctx, "vers");
        String tiers = StringArgumentType.getString(ctx, "tiers");
        UUID photo = photoDe(ctx);
        BlockPos a = BlockPosArgument.getLoadedBlockPos(ctx, "a");
        BlockPos b = BlockPosArgument.getLoadedBlockPos(ctx, "b");
        Optional<JoueurDeTest> de = present(nom);
        Optional<JoueurDeTest> dest = present(vers);
        Optional<JoueurDeTest> t = present(tiers);
        Optional<SimCard> carteDe = carte(serveur, nom);
        Optional<SimCard> carteVers = carte(serveur, vers);
        Optional<PhoneSession> sDe = de.flatMap(x -> session(x.joueur()));
        Optional<PhoneSession> sVers = dest.flatMap(x -> session(x.joueur()));
        Optional<PhoneSession> sTiers = t.flatMap(x -> session(x.joueur()));
        if (de.isEmpty() || dest.isEmpty() || t.isEmpty() || carteDe.isEmpty() || carteVers.isEmpty() || sDe.isEmpty()
                || sVers.isEmpty() || sTiers.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        de.get().etatsMessageRecus();
        dest.get().etatsMessageRecus();
        dest.get().clesRecues();
        dest.get().sonsNommesRecus();
        int a0 = energie(monde, a);
        int b0 = energie(monde, b);
        sansFrein(de.get().uuid());
        de.get().envoyer(new PhoneMessageActionPacket(sDe.get().id(), PhoneMessageActionPacket.Action.SEND_PHOTO,
                carteVers.get().number(), StringArgumentType.getString(ctx, "legende"), photo));
        int a1 = energie(monde, a);
        int b1 = energie(monde, b);
        PhoneMessageStatePacket issue = de.get().etatsMessageRecus().stream()
                .filter(r -> r.kind() == PhoneMessageStatePacket.Kind.OUTCOME).findFirst().orElse(null);
        boolean voitDe = PhotoAccess.maySee(de.get().joueur(), sDe.get(), photo);
        boolean voitVers = PhotoAccess.maySee(dest.get().joueur(), sVers.get(), photo);
        boolean voitTiers = PhotoAccess.maySee(t.get().joueur(), sTiers.get(), photo);
        return dire(ctx, "PHOTO_PARTAGER issue=" + (issue == null ? "-" : issue.outcome().name()) + " cle="
                + (issue == null ? "-" : cleDe(issue.message())) + " coutA=" + (a0 - a1) + " coutB=" + (b0 - b1) + " barreVers="
                + dest.get().clesRecues().contains(MessageUpdates.INCOMING) + " voitDe=" + voitDe + " voitVers=" + voitVers
                + " voitTiers=" + voitTiers + " nonLusVers="
                + PhoneMessages.get(serveur).unread(carteVers.get().simId(), carteDe.get().number()) + " filDe="
                + lignesFil(serveur, carteDe.get(), carteVers.get().number()) + " filVers="
                + lignesFil(serveur, carteVers.get(), carteDe.get().number()));
    }

    /** {@code nom} demande l'image d'une photo (geste {@code FETCH}) : les morceaux arrivent un par tic. */
    private static int photoFetch(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        UUID photo = photoDe(ctx);
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        List<PhoneMediaStatePacket> recus = media(nom);
        recus.removeIf(p -> (p.kind() == PhoneMediaStatePacket.Kind.PART || p.kind() == PhoneMediaStatePacket.Kind.MISSING)
                && p.photo().equals(photo));
        sansFrein(j.get().uuid());
        j.get().envoyer(PhoneMediaUploadPacket.fetch(s.get().id(), photo));
        return dire(ctx, "PHOTO_FETCH envoye=true");
    }

    private static int photoFetchBilan(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        UUID photo = photoDe(ctx);
        String sha = StringArgumentType.getString(ctx, "sha");
        List<PhoneMediaStatePacket> recus = media(nom);
        PhotoDownload telechargement = new PhotoDownload();
        int morceaux = 0;
        int manquants = 0;
        for (PhoneMediaStatePacket p : recus) {
            if (!p.photo().equals(photo)) {
                continue;
            }
            if (p.kind() == PhoneMediaStatePacket.Kind.PART) {
                morceaux++;
                telechargement.accept(p.index(), p.total(), p.data());
            } else if (p.kind() == PhoneMediaStatePacket.Kind.MISSING) {
                manquants++;
            }
        }
        byte[] image = telechargement.image();
        return dire(ctx, "PHOTO_FETCH_BILAN morceaux=" + morceaux + " complet=" + (image != null) + " identique="
                + (image != null && sha(image).equals(sha)) + " manquants=" + manquants + " octets=" + (image == null ? -1 : image.length));
    }

    /** « Enregistrer » une photo reçue : la galerie du téléphone la cite, sans nouveau fichier ni entrée ni quota. */
    private static int photoEnregistrer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        UUID photo = photoDe(ctx);
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        PhotoStore.Engine m = moteur(serveur);
        UUID telephone = s.get().phoneId();
        PhotoIndex.Entry entree = m.index().get(photo).orElse(null);
        UUID auteur = entree == null ? new UUID(0L, 0L) : entree.author();
        int galerieAvant = PhoneGallery.get(serveur).count(telephone);
        int indexAvant = m.index().all().size();
        int fichiersAvant = m.files().present().size();
        int quotaAvant = m.index().countBy(auteur);
        int quotaMoi = m.index().countBy(j.get().uuid());
        media(nom);
        sansFrein(j.get().uuid());
        j.get().envoyer(PhoneMediaUploadPacket.save(s.get().id(), photo));
        List<PhoneMediaStatePacket> recus = media(nom);
        int galerieVue = -1;
        for (PhoneMediaStatePacket p : recus) {
            if (p.kind() == PhoneMediaStatePacket.Kind.GALLERY) {
                galerieVue = p.photos().size();
            }
        }
        return dire(ctx, "PHOTO_ENREGISTRER dansGalerie=" + PhoneGallery.get(serveur).contains(telephone, photo) + " galerieAvant="
                + galerieAvant + " galerieApres=" + PhoneGallery.get(serveur).count(telephone) + " galerieVue=" + galerieVue
                + " indexInchange=" + (m.index().all().size() == indexAvant) + " fichiersInchanges="
                + (m.files().present().size() == fichiersAvant) + " quotaAuteurInchange=" + (m.index().countBy(auteur) == quotaAvant)
                + " quotaMoiInchange=" + (m.index().countBy(j.get().uuid()) == quotaMoi));
    }

    /** Retire la photo de la galerie du téléphone de {@code nom} (geste {@code DELETE}) : elle n'y est plus citée. */
    private static int photoSupprimer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        UUID photo = photoDe(ctx);
        Optional<JoueurDeTest> j = present(nom);
        Optional<PhoneSession> s = j.flatMap(x -> session(x.joueur()));
        if (s.isEmpty()) {
            return dire(ctx, "ABSENT nom=" + nom);
        }
        sansFrein(j.get().uuid());
        j.get().envoyer(PhoneMediaUploadPacket.delete(s.get().id(), photo));
        return dire(ctx, "PHOTO_SUPPRIMER dansGalerie=" + PhoneGallery.get(serveur).contains(s.get().phoneId(), photo)
                + " citeeParGalerie=" + PhoneGallery.get(serveur).referenced().contains(photo) + " citeeParFil="
                + PhoneMessages.get(serveur).referencedPhotos().contains(photo));
    }

    /** Ce que le serveur sait d'une photo : index, fichier, quota de l'auteur, qui la cite. */
    private static int photoEtat(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        UUID photo = photoDe(ctx);
        PhotoStore.Engine m = moteur(serveur);
        Optional<PhotoIndex.Entry> e = m.index().get(photo);
        return dire(ctx, "PHOTO_ETAT entree=" + e.isPresent() + " vivante=" + e.map(PhotoIndex.Entry::live).orElse(false)
                + " fichier=" + m.files().present().contains(photo) + " octets=" + e.map(PhotoIndex.Entry::bytes).orElse(-1)
                + " quota=" + m.index().countBy(uuidDe(serveur, StringArgumentType.getString(ctx, "auteur")))
                + " citeeParGalerie=" + PhoneGallery.get(serveur).referenced().contains(photo) + " citeeParFil="
                + PhoneMessages.get(serveur).referencedPhotos().contains(photo));
    }

    /**
     * Le fil de {@code nom} avec {@code vers} lu au registre ({@code reg}) ; avec {@code paquet}, aussi tel que le client
     * le reçoit en ouvrant la conversation ({@code vue} : sens, photo, « retirée »).
     */
    private static int photoFil(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        String nom = nom(ctx);
        Optional<SimCard> moi = carte(serveur, nom);
        Optional<SimCard> lui = carte(serveur, StringArgumentType.getString(ctx, "vers"));
        if (moi.isEmpty() || lui.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        String vue = "-";
        if (BoolArgumentType.getBool(ctx, "paquet")) {
            Optional<JoueurDeTest> j = present(nom);
            if (j.isEmpty() || !geste(j.get(), PhoneMessageActionPacket.Action.OPEN, lui.get().number(), "")) {
                return dire(ctx, "REFUS pas de session");
            }
            List<String> lignes = new ArrayList<>();
            for (PhoneMessageStatePacket r : j.get().etatsMessageRecus()) {
                if (r.kind() == PhoneMessageStatePacket.Kind.THREAD) {
                    for (PhoneMessageStatePacket.Line l : r.lines()) {
                        lignes.add((l.out() ? "out" : "in") + ":" + (l.photo() == null ? "-" : l.photo()) + ":" + l.photoGone());
                    }
                }
            }
            vue = liste(lignes);
        }
        return dire(ctx, "PHOTO_FIL reg=" + lignesFil(serveur, moi.get(), lui.get().number()) + " vue=" + vue);
    }

    /** Après le retrait par l'équipe : ce qu'un joueur connecté en a reçu (oubli de l'image, avis à l'auteur). */
    private static int photoApresRetrait(CommandContext<CommandSourceStack> ctx) {
        String nom = nom(ctx);
        UUID photo = photoDe(ctx);
        Optional<JoueurDeTest> j = present(nom);
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        List<PhoneMediaStatePacket> recus = media(nom);
        long oublis = recus.stream().filter(p -> p.kind() == PhoneMediaStatePacket.Kind.REMOVED && p.photo().equals(photo)).count();
        boolean avis = j.get().clesRecues().contains("message.oneforallsurvival.photo.removed_notice");
        return dire(ctx, "PHOTO_APRES_RETRAIT oublis=" + oublis + " avis=" + avis);
    }

    private static int photoTelId(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> p = joueur(ctx.getSource().getServer(), nom(ctx));
        if (p.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        return dire(ctx, "PHOTO_TELID phone=" + PhoneItem.phoneId(p.get().getMainHandItem()).map(UUID::toString).orElse("-"));
    }

    /** La galerie d'un téléphone (par son identifiant), la plus récente en tête. */
    private static int photoGalerie(CommandContext<CommandSourceStack> ctx) {
        UUID phone;
        try {
            phone = UUID.fromString(StringArgumentType.getString(ctx, "phone"));
        } catch (IllegalArgumentException e) {
            return dire(ctx, "REFUS identifiant illisible");
        }
        List<String> ids = new ArrayList<>();
        for (PhotoRef r : PhoneGallery.get(ctx.getSource().getServer()).photos(phone)) {
            ids.add(r.id().toString());
        }
        return dire(ctx, "PHOTO_GALERIE n=" + ids.size() + " ids=" + liste(ids));
    }

    /** Une photo rangée au nom de {@code nom}, citée par aucune galerie ni aucun fil. */
    private static int photoOrpheline(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        // Le téléphone en main, pas la session : à la relance, personne n'a encore ouvert son écran.
        Optional<UUID> phone = j.flatMap(x -> PhoneItem.phoneId(x.joueur().getMainHandItem()));
        if (phone.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        byte[] jpeg = PhotoStockageGameTests.vraieImage(77);
        PhotoStore.Stored s = PhotoStore.store(j.get().joueur(), phone.get(), jpeg, false);
        return dire(ctx, "PHOTO_ORPHELINE issue=" + s.outcome() + " photo=" + (s.id() == null ? "-" : s.id()) + " sha=" + sha(jpeg));
    }

    /**
     * Joue le minuit du balayage : la photo est vieillie au-delà de la grâce (sans toucher à l'horloge de l'économie) et le
     * jour de dernier balayage de {@link PhotoStore} recule d'un jour ; le crochet du tic ({@code onServerTick}, toutes
     * les 200 tics) voit alors un changement de jour et lance le balayage, comme à minuit.
     */
    private static int photoMinuit(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        UUID photo = photoDe(ctx);
        PhotoStore.Engine m = moteur(serveur);
        PhotoIndex.Entry e = m.index().get(photo).orElse(null);
        if (e == null) {
            return dire(ctx, "REFUS photo inconnue");
        }
        m.index().remove(photo);
        m.index().add(new PhotoIndex.Entry(e.id(), e.author(), e.authorName(), e.phoneId(),
                EconomyClock.now() - 2 * PhotoRules.SWEEP_GRACE_MILLIS, e.bytes(), e.selfie(), null));
        try {
            java.lang.reflect.Field champ = PhotoStore.class.getDeclaredField("lastSweepDay");
            champ.setAccessible(true);
            LocalDate hier = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(EconomyClock.now()), EconomyCalendar.configuredZone())
                    .minusDays(1);
            Object avant = champ.get(null);
            champ.set(null, hier);
            return dire(ctx, "PHOTO_MINUIT avant=" + avant + " apres=" + hier);
        } catch (ReflectiveOperationException ex) {
            return dire(ctx, "REFUS jour de balayage introuvable " + nettoyer(String.valueOf(ex)));
        }
    }

    /**
     * Le vrai client (Dev) reçoit un téléphone chargé dans une case vide de la barre ; avec {@code n} photos rangées à son
     * nom et citées par la galerie de ce téléphone (créé, ou retrouvé par son identifiant avec {@code phone}).
     */
    private static int photoDevTel(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> reel = Optional.ofNullable(serveur.getPlayerList().getPlayerByName(nom(ctx)));
        if (reel.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        ServerPlayer p = reel.get();
        String demande = StringArgumentType.getString(ctx, "phone");
        ItemStack phone = new ItemStack(PhoneRegistry.PHONE.get());
        PhoneItem.store(phone, PhoneConfig.capacity());
        if ("-".equals(demande)) {
            PhoneItem.ensurePhoneId(phone);
        } else {
            phone.getOrCreateTag().putUUID(PhoneItem.TAG_ID, UUID.fromString(demande));
        }
        int libre = -1;
        for (int i = 0; i < 9 && libre < 0; i++) {
            if (p.getInventory().getItem(i).isEmpty()) {
                libre = i;
            }
        }
        if (libre < 0) {
            return dire(ctx, "REFUS barre pleine");
        }
        p.getInventory().setItem(libre, phone);
        p.containerMenu.broadcastChanges();
        UUID id = PhoneItem.phoneId(phone).orElseThrow();
        List<String> photos = new ArrayList<>();
        List<String> shas = new ArrayList<>();
        List<String> octets = new ArrayList<>();
        for (int k = 0; k < IntegerArgumentType.getInteger(ctx, "n"); k++) {
            byte[] jpeg = PhotoStockageGameTests.vraieImage(500 + k);
            PhotoStore.Stored s = PhotoStore.store(p, id, jpeg, k == 1);
            if (s.id() == null) {
                return dire(ctx, "REFUS photo " + k + " : " + s.outcome());
            }
            PhotoIndex.Entry e = moteur(serveur).index().get(s.id()).orElseThrow();
            PhoneGallery.get(serveur).add(id, new PhotoRef(e.id(), e.atMillis(), e.selfie()));
            photos.add(s.id().toString());
            shas.add(sha(jpeg));
            octets.add(Integer.toString(jpeg.length));
        }
        return dire(ctx, "PHOTO_DEVTEL case=" + libre + " phone=" + id + " photos=" + liste(photos) + " shas=" + liste(shas)
                + " octets=" + liste(octets));
    }

    /** Ouvre le téléphone tenu par le vrai client (session, code posé ou saisi) : son écran s'ouvre chez lui. */
    private static int photoDevOuvrir(CommandContext<CommandSourceStack> ctx) {
        Optional<ServerPlayer> reel = Optional.ofNullable(ctx.getSource().getServer().getPlayerList().getPlayerByName(nom(ctx)));
        if (reel.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        ServerPlayer p = reel.get();
        PhoneService.Outcome ouvert = PhoneService.open(p, InteractionHand.MAIN_HAND);
        Optional<PhoneSession> s = PhoneService.session(p.getUUID());
        if (s.isPresent()) {
            sansFrein(p.getUUID());
            switch (s.get().lock()) {
                case SETUP -> PhoneService.act(p, new PhoneActionPacket(s.get().id(), PhoneActionPacket.Action.SETUP, CODE, "", false));
                case LOCKED -> PhoneService.act(p, new PhoneActionPacket(s.get().id(), PhoneActionPacket.Action.UNLOCK, CODE, "", false));
                default -> { }
            }
        }
        return dire(ctx, "PHOTO_DEVOUVRIR ouvert=" + ouvert + " session=" + PhoneService.session(p.getUUID()).map(PhoneSession::id).orElse(-1)
                + " verrou=" + PhoneService.session(p.getUUID()).map(x -> x.lock().name()).orElse("-"));
    }

    // --------------------------------------------------------------------------------------------- FaceTime (lot T4, tâche 10)

    private static boolean geste(JoueurDeTest j, PhoneCallActionPacket.Action action, String premier) {
        Optional<PhoneSession> s = session(j.joueur());
        if (s.isEmpty()) {
            return false;
        }
        sansFrein(j.uuid());
        j.envoyer(new PhoneCallActionPacket(s.get().id(), action, premier, ""));
        return true;
    }

    private static String appel(Optional<CallBook.Call> c) {
        return "appel=" + c.map(CallBook.Call::id).orElse(0) + " etat=" + c.map(x -> x.state().name()).orElse("-")
                + " cameraAppelant=" + c.map(CallBook.Call::callerCamera).orElse(false) + " cameraAppele="
                + c.map(CallBook.Call::calleeCamera).orElse(false);
    }

    /** Compose en FaceTime par le geste {@code DIAL_FACETIME} : l'appel sonne, aucune caméra pendant la sonnerie. */
    private static int ftComposer(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<JoueurDeTest> de = present(nom(ctx));
        Optional<SimCard> vers = carte(serveur, StringArgumentType.getString(ctx, "vers"));
        if (de.isEmpty() || vers.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        de.get().etatsAppelRecus();
        de.get().facetimesRecus();
        if (!geste(de.get(), PhoneCallActionPacket.Action.DIAL_FACETIME, vers.get().number())) {
            return dire(ctx, "REFUS pas de session");
        }
        return dire(ctx, "FACETIME_COMPOSER " + appel(CallService.callOf(de.get().joueur())));
    }

    private static int ftDecrocher(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        Optional<CallBook.Call> c = j.flatMap(x -> CallService.callOf(x.joueur()));
        if (c.isEmpty()) {
            return dire(ctx, "REFUS aucun appel");
        }
        j.get().etatsAppelRecus();
        j.get().facetimesRecus();
        geste(j.get(), PhoneCallActionPacket.Action.ANSWER, Integer.toString(c.get().id()));
        return dire(ctx, "FACETIME_DECROCHER " + appel(CallService.callOf(j.get().joueur())));
    }

    private static int ftCamera(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        Optional<CallBook.Call> c = j.flatMap(x -> CallService.callOf(x.joueur()));
        if (c.isEmpty()) {
            return dire(ctx, "REFUS aucun appel");
        }
        geste(j.get(), BoolArgumentType.getBool(ctx, "on") ? PhoneCallActionPacket.Action.CAMERA_ON
                : PhoneCallActionPacket.Action.CAMERA_OFF, Integer.toString(c.get().id()));
        return dire(ctx, "FACETIME_CAMERA " + appel(CallService.callOf(j.get().joueur())));
    }

    private static int ftRaccrocher(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        Optional<CallBook.Call> c = j.flatMap(x -> CallService.callOf(x.joueur()));
        if (c.isEmpty()) {
            return dire(ctx, "REFUS aucun appel");
        }
        geste(j.get(), PhoneCallActionPacket.Action.HANGUP, Integer.toString(c.get().id()));
        return dire(ctx, "FACETIME_RACCROCHER " + appel(CallService.callOf(j.get().joueur())));
    }

    /** Le trafic d'une antenne : consommation du dernier tic et poignées ouvertes de chaque genre. */
    private static String traficDe(MinecraftServer serveur, ServerLevel monde, BlockPos pos, String suffixe) {
        if (!(monde.getBlockEntity(pos) instanceof AntennaBlockEntity be) || be.antennaId() == null) {
            return "total" + suffixe + "=-1 trafic" + suffixe + "=-1 appels" + suffixe + "=-1 visios" + suffixe + "=-1";
        }
        PhoneOperators registre = PhoneOperators.get(serveur);
        Optional<AntennaRecord> r = registre.antenna(be.antennaId());
        return "total" + suffixe + "=" + r.map(x -> x.last().total()).orElse(-1) + " trafic" + suffixe + "="
                + r.map(x -> x.last().traffic()).orElse(-1) + " appels" + suffixe + "=" + registre.traffic(be.antennaId(), TrafficKind.CALL)
                + " visios" + suffixe + "=" + registre.traffic(be.antennaId(), TrafficKind.FACETIME);
    }

    /** L'appel du joueur, le trafic des deux antennes, sa batterie et le tic du serveur (pour mesurer sur un nombre de tics). */
    private static int ftEtat(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer serveur = ctx.getSource().getServer();
        ServerLevel monde = ctx.getSource().getLevel();
        Optional<ServerPlayer> p = joueur(serveur, nom(ctx));
        if (p.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        return dire(ctx, "FACETIME_ETAT " + appel(CallService.callOf(p.get())) + " "
                + traficDe(serveur, monde, BlockPosArgument.getLoadedBlockPos(ctx, "a"), "A") + " "
                + traficDe(serveur, monde, BlockPosArgument.getLoadedBlockPos(ctx, "b"), "B") + " pile="
                + PhoneItem.stored(p.get().getMainHandItem()) + " tic=" + serveur.getTickCount() + " drainAppel="
                + PhoneConfig.drainPerTick() + " drainVisio=" + PhoneConfig.facetimeDrainPerTick());
    }

    private static int ftTrafic(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        MinecraftServer serveur = ctx.getSource().getServer();
        return dire(ctx, "FACETIME_TRAFIC " + traficDe(serveur, ctx.getSource().getLevel(),
                BlockPosArgument.getLoadedBlockPos(ctx, "pos"), "") + " appelsEnCours=" + CallService.calls().size());
    }

    /** Les paquets FaceTime reçus par ce joueur depuis la dernière commande : profils, poses, dernier tangage, « parle ». */
    private static int ftPoses(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        List<PhoneFaceTimePacket> recus = j.get().facetimesRecus();
        long profils = recus.stream().filter(p -> p.kind() == PhoneFaceTimePacket.Kind.PROFILE).count();
        List<PhoneFaceTimePacket> poses = recus.stream().filter(p -> p.kind() == PhoneFaceTimePacket.Kind.POSE).toList();
        PhoneFaceTimePacket derniere = poses.isEmpty() ? null : poses.get(poses.size() - 1);
        return dire(ctx, "FACETIME_POSES profils=" + profils + " poses=" + poses.size() + " tangage="
                + (derniere == null ? 999 : Math.round(derniere.headPitch())) + " parle=" + (derniere != null && derniere.talking())
                + " parleUneFois=" + poses.stream().anyMatch(PhoneFaceTimePacket::talking));
    }

    private static int ftTete(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        j.get().joueur().setXRot(IntegerArgumentType.getInteger(ctx, "tangage"));
        return dire(ctx, "FACETIME_TETE tangage=" + Math.round(j.get().joueur().getXRot()));
    }

    private static int ftParler(CommandContext<CommandSourceStack> ctx) {
        Optional<JoueurDeTest> j = present(nom(ctx));
        if (j.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        dev.oneforallsurvival.phone.voice.VoiceService.microphone(j.get().uuid(), new byte[] {1, 2, 3});
        return dire(ctx, "FACETIME_PARLER fait=true");
    }

    // --------------------------------------------------------------------------------------------- deux vrais clients (02/12/2026)

    /**
     * Le banc à deux vrais clients ({@code TelephoneShots}, mode {@code duo}) : des drapeaux de rendez-vous partagés par
     * les deux clients ({@code poser}, {@code drapeaux}), des antennes tenues pleines sans le pack ({@code alimenter} : la
     * réserve remise au plein chaque seconde, faute du bloc d'énergie créative de Crafts &amp; Additions), le contact de
     * l'autre dans le carnet ({@code contact} : aucun numéro dans la réponse), une trame de micro simulée pendant un temps
     * donné pour un vrai joueur ({@code parler}), et la galerie du téléphone en main ({@code galerie}). Les commandes
     * du lot T5 sont dans {@link E2eEcosystemeServeur}.
     */
    private static final Map<String, Long> DRAPEAUX = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Set<BlockPos> ALIMENTEES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Long> PAROLE_JUSQU_A = new java.util.concurrent.ConcurrentHashMap<>();

    private static LiteralArgumentBuilder<CommandSourceStack> noeudDuo() {
        return Commands.literal("duo")
                .then(cmd("poser", ctx -> {
                    DRAPEAUX.put(StringArgumentType.getString(ctx, "cle"), System.currentTimeMillis());
                    return dire(ctx, "DUO_POSE " + StringArgumentType.getString(ctx, "cle") + "=1");
                }, mot("cle")))
                .then(cmd("drapeaux", ctx -> {
                    StringBuilder b = new StringBuilder("DUO_DRAPEAUX");
                    DRAPEAUX.keySet().stream().sorted().forEach(k -> b.append(' ').append(k).append("=1"));
                    return dire(ctx, b.toString());
                }))
                .then(cmd("oublier", ctx -> {
                    int n = DRAPEAUX.size();
                    DRAPEAUX.clear();
                    ALIMENTEES.clear();
                    PAROLE_JUSQU_A.clear();
                    return dire(ctx, "DUO_OUBLIE n=" + n);
                }))
                .then(cmd("alimenter", ctx -> {
                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
                    if (!(ctx.getSource().getLevel().getBlockEntity(pos) instanceof AntennaBlockEntity)) {
                        return dire(ctx, "REFUS pas d'antenne en " + xyz(pos));
                    }
                    ALIMENTEES.add(pos.immutable());
                    return dire(ctx, "DUO_ALIMENTE pos=" + xyz(pos));
                }, lieu("pos")))
                .then(cmd("contact", E2eTelephoneServeur::duoContact, mot("nom"), mot("autre"), mot("affiche")))
                .then(cmd("parler", ctx -> {
                    Optional<ServerPlayer> p = joueur(ctx.getSource().getServer(), nom(ctx));
                    if (p.isEmpty()) {
                        return dire(ctx, "ABSENT");
                    }
                    PAROLE_JUSQU_A.put(p.get().getUUID(), System.currentTimeMillis() + IntegerArgumentType.getInteger(ctx, "ms"));
                    return dire(ctx, "DUO_PARLER nom=" + nom(ctx));
                }, mot("nom"), entier("ms", 0, 60_000)))
                .then(cmd("galerie", ctx -> {
                    Optional<ServerPlayer> p = joueur(ctx.getSource().getServer(), nom(ctx));
                    Optional<UUID> phone = p.flatMap(x -> PhoneItem.phoneId(x.getMainHandItem()));
                    if (phone.isEmpty()) {
                        return dire(ctx, "ABSENT");
                    }
                    return dire(ctx, "DUO_GALERIE n=" + PhoneGallery.get(ctx.getSource().getServer()).photos(phone.get()).size());
                }, mot("nom")))
                // Mode avion du téléphone en main (comme le réglage de la page).
                .then(cmd("avion", ctx -> {
                    MinecraftServer serveur = ctx.getSource().getServer();
                    Optional<ServerPlayer> p = joueur(serveur, nom(ctx));
                    Optional<UUID> phone = p.flatMap(x -> PhoneItem.phoneId(x.getMainHandItem()));
                    if (phone.isEmpty()) {
                        return dire(ctx, "ABSENT");
                    }
                    boolean on = BoolArgumentType.getBool(ctx, "on");
                    dev.oneforallsurvival.phone.PhoneData data = dev.oneforallsurvival.phone.PhoneData.get(serveur);
                    dev.oneforallsurvival.phone.PhoneData.PhoneRecord r = data.record(phone.get());
                    data.put(phone.get(), new dev.oneforallsurvival.phone.PhoneData.PhoneRecord(r.owner(), r.ownerName(), r.salt(),
                            r.codeHash(), r.failures(), r.lockedUntil(), r.lockoutLevel(), r.wallpaper(), on));
                    return dire(ctx, "DUO_AVION nom=" + nom(ctx) + " on=" + on);
                }, mot("nom"), booleen("on")))
                // Les photos encore servies dont nom est l'auteur : nombre et la plus récente.
                .then(cmd("photos", ctx -> {
                    MinecraftServer serveur = ctx.getSource().getServer();
                    Optional<ServerPlayer> p = joueur(serveur, nom(ctx));
                    if (p.isEmpty()) {
                        return dire(ctx, "ABSENT");
                    }
                    var entrees = new ArrayList<>(dev.oneforallsurvival.phone.photo.PhotoStore.engine(serveur).index()
                            .by(p.get().getUUID()));
                    entrees.removeIf(e -> e.removed() != null);
                    entrees.sort(java.util.Comparator.comparingLong(dev.oneforallsurvival.phone.photo.PhotoIndex.Entry::atMillis));
                    return dire(ctx, "DUO_PHOTOS n=" + entrees.size() + " derniere="
                            + (entrees.isEmpty() ? "-" : entrees.get(entrees.size() - 1).id()) + " avant="
                            + (entrees.size() < 2 ? "-" : entrees.get(entrees.size() - 2).id()));
                }, mot("nom")))
                // La batterie du téléphone en main, en FE.
                .then(cmd("pile", ctx -> {
                    Optional<ServerPlayer> p = joueur(ctx.getSource().getServer(), nom(ctx));
                    if (p.isEmpty() || !p.get().getMainHandItem().is(PhoneRegistry.PHONE.get())) {
                        return dire(ctx, "ABSENT");
                    }
                    PhoneItem.store(p.get().getMainHandItem(), IntegerArgumentType.getInteger(ctx, "fe"));
                    return dire(ctx, "DUO_PILE pile=" + PhoneItem.stored(p.get().getMainHandItem()));
                }, mot("nom"), entier("fe", 0, 10_000_000)));
    }

    /** {@code affiche} enregistré dans le carnet de la carte de {@code nom} sous le numéro de la carte de {@code autre}. */
    private static int duoContact(CommandContext<CommandSourceStack> ctx) {
        MinecraftServer serveur = ctx.getSource().getServer();
        Optional<ServerPlayer> p = joueur(serveur, nom(ctx));
        Optional<ServerPlayer> autre = joueur(serveur, StringArgumentType.getString(ctx, "autre"));
        if (p.isEmpty() || autre.isEmpty()) {
            return dire(ctx, "ABSENT");
        }
        Optional<SimCard> moi = PhoneSims.line(serveur, p.get().getMainHandItem());
        Optional<SimCard> lui = PhoneSims.line(serveur, autre.get().getMainHandItem());
        if (moi.isEmpty() || lui.isEmpty()) {
            return dire(ctx, "DUO_CONTACT ligne_moi=" + moi.isPresent() + " ligne_autre=" + lui.isPresent());
        }
        var r = dev.oneforallsurvival.phone.call.PhoneDirectory.get(serveur).saveContact(moi.get().simId(), lui.get().number(),
                StringArgumentType.getString(ctx, "affiche"));
        return dire(ctx, "DUO_CONTACT resultat=" + r);
    }

    /** Chaque seconde : les antennes du banc remises au plein ; à chaque tic, la trame de micro simulée de qui parle. */
    @SubscribeEvent
    public static void onServerTick(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
        if (event.phase != net.minecraftforge.event.TickEvent.Phase.END || (ALIMENTEES.isEmpty() && PAROLE_JUSQU_A.isEmpty())) {
            return;
        }
        MinecraftServer serveur = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (serveur == null) {
            return;
        }
        if (serveur.getTickCount() % 20 == 0) {
            ServerLevel monde = serveur.overworld();
            for (BlockPos pos : ALIMENTEES) {
                if (monde.isLoaded(pos) && monde.getBlockEntity(pos) instanceof AntennaBlockEntity be) {
                    int reste = Integer.MAX_VALUE;
                    // La réception maximale par appel : quelques appels remplissent la réserve.
                    for (int i = 0; i < 64 && be.energy().receiveEnergy(reste, false) > 0; i++) {
                        continue;
                    }
                }
            }
        }
        long now = System.currentTimeMillis();
        PAROLE_JUSQU_A.entrySet().removeIf(e -> {
            if (now >= e.getValue()) {
                dev.oneforallsurvival.phone.voice.VoiceService.microphone(e.getKey(), new byte[0]);
                return true;
            }
            dev.oneforallsurvival.phone.voice.VoiceService.microphone(e.getKey(), new byte[] {1});
            return false;
        });
    }
}
