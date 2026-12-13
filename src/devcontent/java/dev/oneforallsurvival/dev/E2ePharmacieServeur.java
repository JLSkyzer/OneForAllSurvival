package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyService;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyStations;
import dev.oneforallsurvival.hospital.power.CabinetBlockEntity;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.ward.BedService;
import dev.oneforallsurvival.hospital.ward.PerfusionService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le côté serveur des essais réels du lot M6 (développement seulement) : la scène de {@link SejourScene} construite,
 * câblée et relevée par la console, et un médecin d'essai ({@code Docteur_Pharma}) qui pose la perfusion d'un vrai clic
 * serveur et conduit les quatre machines. Le banc à deux clients et l'E2E s'en servent.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2ePharmacieServeur {

    static final String DOCTEUR = "Docteur_Pharma";

    private static BlockPos origine;
    private static JoueurDeTest docteur;

    private E2ePharmacieServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2epharmacie").requires(s -> s.hasPermission(4))
                .then(Commands.literal("origine").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> {
                            origine = BlockPosArgument.getBlockPos(ctx, "pos");
                            return dire(ctx, "PHARMA origine=" + origine.toShortString().replace(" ", ""));
                        })))
                .then(Commands.literal("scene").executes(ctx -> faire(ctx, m -> {
                    SejourScene.construire(m, origine);
                    return "PHARMA scene=ok";
                })))
                .then(Commands.literal("fil").executes(ctx -> faire(ctx, m ->
                        "PHARMA fil=" + String.join(";", SejourScene.cabler(m, origine)))))
                .then(Commands.literal("couper").executes(ctx -> faire(ctx, m -> {
                    SejourScene.couper(m, origine);
                    return "PHARMA coupe=ok";
                })))
                .then(Commands.literal("retablir").executes(ctx -> faire(ctx, m -> {
                    SejourScene.retablir(m, origine);
                    return "PHARMA retabli=ok";
                })))
                .then(Commands.literal("etat").executes(ctx -> faire(ctx, E2ePharmacieServeur::etat)))
                .then(Commands.literal("blesser").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> {
                            ServerPlayer p = joueur(ctx);
                            for (PartState part : FirstAidBody.parts(p)) {
                                FirstAidBody.set(p, part.part(), Math.min(part.max(), 2f));
                            }
                            return "PHARMA " + vie(p);
                        }))))
                .then(Commands.literal("vie").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> {
                            ServerPlayer p = joueur(ctx);
                            var conv = p.getEffect(MedicalRegistry.CONVALESCENT.get());
                            return "PHARMA " + vie(p) + " conval=" + (conv == null ? 0 : conv.getDuration())
                                    + " couche=" + LyingService.isLying(p);
                        }))))
                .then(Commands.literal("reste").executes(ctx -> faire(ctx, m -> {
                    // Des ingrédients à laisser dans la balance, pour les relire après la relance.
                    var inv = docteur.joueur().getInventory();
                    inv.setItem(9, new ItemStack(Items.DANDELION, 2));
                    inv.setItem(10, new ItemStack(Items.HONEY_BOTTLE, 1));
                    return "PHARMA reste=ok";
                })))
                .then(Commands.literal("medecin").executes(ctx -> faire(ctx, E2ePharmacieServeur::medecin)))
                .then(Commands.literal("partir").executes(ctx -> faire(ctx, m -> {
                    if (docteur != null && docteur.connecte()) {
                        docteur.quitter();
                    }
                    docteur = null;
                    return "PHARMA parti=ok";
                })))
                .then(Commands.literal("perfuser").executes(ctx -> faire(ctx, m -> {
                    ServerPlayer doc = docteur.joueur();
                    BlockPos perche = origine.offset(SejourScene.PERCHE);
                    ItemStack kit = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation("hospitals", "iv_kit")));
                    doc.setItemInHand(InteractionHand.MAIN_HAND, kit);
                    doc.gameMode.useItemOn(doc, m, kit, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(perche), Direction.NORTH, perche, false));
                    return "PHARMA goutte=" + goutte(m);
                })))
                .then(Commands.literal("garnir").then(Commands.argument("machine", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> {
                            garnir(m, StringArgumentType.getString(ctx, "machine"));
                            return "PHARMA garni=ok";
                        }))))
                .then(Commands.literal("lancer").then(Commands.argument("machine", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> lancer(m, ctx)))))
                .then(Commands.literal("reprendre").then(Commands.argument("machine", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> reprendre(m, ctx)))))
                .then(Commands.literal("choisir").then(Commands.argument("index", IntegerArgumentType.integer(0))
                        .executes(ctx -> faire(ctx, m -> "PHARMA choisi=" + PharmacyService.choose(docteur.joueur(), m,
                                origine.offset(SejourScene.GELULES), IntegerArgumentType.getInteger(ctx, "index")))))));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && docteur != null && docteur.connecte()) {
            docteur.joueur().doTick();
        }
    }

    private static String medecin(ServerLevel m) {
        Vec3 ou = Vec3.atBottomCenterOf(origine.offset(0, 0, -2));
        // Un joueur neuf pour l'économie recevrait sa somme de départ : les stats de l'E2E relues à la relance n'en savent rien.
        dev.oneforallsurvival.economy.EconomyLedger.get(m.getServer()).markStartingGiven(UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + DOCTEUR).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        docteur = JoueurDeTest.rejoindre(m, DOCTEUR, ou);
        ServerPlayer p = docteur.joueur();
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(m, ou.x, ou.y, ou.z, 0f, 0f);
        p.getInventory().clearContent();
        RoleSavedData.get(m.getServer()).book().assign(p.getUUID(), RoleBook.DOCTOR_ROLE_ID);
        p.getInventory().setItem(9, new ItemStack(Items.DANDELION, 4));
        p.getInventory().setItem(10, new ItemStack(Items.HONEY_BOTTLE, 2));
        p.getInventory().setItem(11, new ItemStack(BuiltInRegistries.ITEM.get(
                new ResourceLocation("oneforallsurvival", "salt")), 2));
        p.getInventory().setItem(12, new ItemStack(PharmacyRegistry.EMPTY_FLASK.get()));
        return "PHARMA medecin=" + p.getGameProfile().getName();
    }

    private static BlockPos machine(String nom) {
        return origine.offset(switch (nom) {
            case "balance" -> SejourScene.BALANCE;
            case "isolateur" -> SejourScene.ISOLATEUR;
            case "gelules" -> SejourScene.GELULES;
            case "embouteilleuse" -> SejourScene.EMBOUTEILLEUSE;
            default -> throw new IllegalArgumentException(nom);
        });
    }

    private static StationKind genre(String nom) {
        return switch (nom) {
            case "balance" -> StationKind.BALANCE;
            case "isolateur" -> StationKind.ISOLATOR;
            case "gelules" -> StationKind.CAPSULE_MACHINE;
            default -> StationKind.BOTTLE_MACHINE;
        };
    }

    private static StationData donnees(ServerLevel m, String nom) {
        return PoweredRooms.stationData(m, machine(nom)).orElseThrow(() -> new IllegalStateException(nom + " sans courant"));
    }

    private static String lancer(ServerLevel m, CommandContext<CommandSourceStack> ctx) {
        String nom = StringArgumentType.getString(ctx, "machine");
        garnir(m, nom);
        return "PHARMA lance=" + PharmacyService.start(docteur.joueur(), m, machine(nom));
    }

    /** Les entrées prises dans l'inventaire du médecin : ce que la machine accepte, pile entière, case par case. */
    private static void garnir(ServerLevel m, String nom) {
        StationKind kind = genre(nom);
        StationData data = donnees(m, nom);
        var inv = docteur.joueur().getInventory();
        for (int slot = 0; slot < PharmacyStations.inputs(kind); slot++) {
            if (!data.get(slot).isEmpty()) {
                continue;
            }
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack pile = inv.getItem(i);
                if (!pile.isEmpty() && PharmacyStations.accepts(kind, slot, pile)) {
                    data.set(slot, pile.copy());
                    inv.setItem(i, ItemStack.EMPTY);
                    break;
                }
            }
        }
        SejourScene.coffret(m, origine).stationChanged();
    }

    /** La sortie passe dans l'inventaire du médecin. */
    private static String reprendre(ServerLevel m, CommandContext<CommandSourceStack> ctx) {
        String nom = StringArgumentType.getString(ctx, "machine");
        StationData data = donnees(m, nom);
        // Le produit est dans la première case après les entrées ; les suivantes rendent les récipients.
        int sortie = PharmacyStations.inputs(genre(nom));
        ItemStack pile = data.get(sortie).copy();
        for (int i = sortie; i < genre(nom).slots(); i++) {
            ItemStack rendu = data.get(i).copy();
            data.set(i, ItemStack.EMPTY);
            if (!rendu.isEmpty()) {
                docteur.joueur().getInventory().add(rendu);
            }
        }
        SejourScene.coffret(m, origine).stationChanged();
        return "PHARMA repris=" + resume(pile);
    }

    private static String resume(ItemStack pile) {
        if (pile.isEmpty()) {
            return "-";
        }
        String n = BuiltInRegistries.ITEM.getKey(pile.getItem()).getPath() + "x" + pile.getCount();
        return pile.getTag() == null ? n : n + "~" + Integer.toHexString(pile.getTag().toString().hashCode());
    }

    private static int goutte(ServerLevel m) {
        ItemStack kit = PerfusionService.kit(m, origine.offset(SejourScene.PERCHE));
        return kit.isEmpty() ? 0 : PerfusionService.remaining(kit);
    }

    private static String etat(ServerLevel m) {
        CabinetBlockEntity c = SejourScene.coffret(m, origine);
        StringBuilder s = new StringBuilder("PHARMA");
        if (c == null) {
            return s.append(" coffret=absent").toString();
        }
        s.append(" energie=").append(c.energy().getEnergyStored()).append(" alim=").append(c.isSupplying())
                .append(" salle=").append(c.room().size()).append(" goutte=").append(goutte(m)).append(" lit=")
                .append(BedService.occupant(m, origine.offset(SejourScene.LIT))
                        .map(id -> m.getServer().getPlayerList().getPlayer(id).getGameProfile().getName()).orElse("-"));
        for (String nom : new String[] {"balance", "isolateur", "gelules", "embouteilleuse"}) {
            StationData data = c.knownStation(machine(nom)).orElse(null);
            StringJoiner cases = new StringJoiner("+");
            if (data != null) {
                for (int i = 0; i < data.slots(); i++) {
                    cases.add(resume(data.get(i)));
                }
            }
            s.append(' ').append(nom).append('=').append(data == null ? "?" : cases.toString());
            s.append(' ').append(nom).append("Tourne=").append(data != null && data.running());
        }
        return s.toString();
    }

    private static String vie(ServerPlayer p) {
        float total = 0f;
        for (PartState part : FirstAidBody.parts(p)) {
            total += part.current();
        }
        return String.format(Locale.ROOT, "vie=%.2f", total);
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer p = ctx.getSource().getServer().getPlayerList()
                .getPlayerByName(StringArgumentType.getString(ctx, "nom"));
        if (p == null) {
            throw new IllegalStateException("joueur absent");
        }
        return p;
    }

    private static int faire(CommandContext<CommandSourceStack> ctx, Function<ServerLevel, String> action) {
        String texte;
        try {
            texte = action.apply(ctx.getSource().getServer().overworld());
        } catch (RuntimeException e) {
            texte = "PHARMA erreur=" + e.getClass().getSimpleName() + ":" + String.valueOf(e.getMessage()).replace(' ', '_');
        }
        return dire(ctx, texte);
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
