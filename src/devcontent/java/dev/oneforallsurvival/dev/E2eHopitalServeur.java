package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.sterile.AutoclaveBlockEntity;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.surgery.OperationService;
import dev.oneforallsurvival.hospital.surgery.OperationType;
import dev.oneforallsurvival.hospital.surgery.OperationTypes;
import dev.oneforallsurvival.hospital.xray.ClicheService;
import dev.oneforallsurvival.hospital.xray.XrayService;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.role.RoleBook;
import dev.oneforallsurvival.role.RoleSavedData;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * Le côté serveur des essais réels du lot M5 (tâche 11, développement seulement) : la salle de {@link HopitalScene}
 * construite, câblée et relevée par la console RCON, et un médecin d'essai ({@code Docteur_Test}) qui fait les gestes
 * du métier sur un vrai joueur. Le banc à deux clients et l'E2E s'en servent.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2eHopitalServeur {

    static final String DOCTEUR = "Docteur_Test";

    private static BlockPos origine;
    private static JoueurDeTest docteur;

    private E2eHopitalServeur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2ehopital").requires(s -> s.hasPermission(4))
                .then(Commands.literal("origine").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> {
                            origine = BlockPosArgument.getBlockPos(ctx, "pos");
                            return dire(ctx, "HOPITAL origine=" + origine.toShortString().replace(" ", ""));
                        })))
                .then(Commands.literal("scene").executes(ctx -> faire(ctx, m -> {
                    HopitalScene.construire(m, origine);
                    return "HOPITAL scene=ok";
                })))
                .then(Commands.literal("fil").executes(ctx -> faire(ctx, m ->
                        "HOPITAL fil=" + String.join(";", HopitalScene.cabler(m, origine)))))
                .then(Commands.literal("eau").executes(ctx -> faire(ctx, m -> {
                    HopitalScene.moteur(m, origine);
                    return "HOPITAL reservoir=" + HopitalScene.remplirReservoir(m, origine);
                })))
                .then(Commands.literal("couper").executes(ctx -> faire(ctx, m -> {
                    HopitalScene.couper(m, origine);
                    return "HOPITAL coupe=ok";
                })))
                .then(Commands.literal("retablir").executes(ctx -> faire(ctx, m -> {
                    HopitalScene.retablir(m, origine);
                    return "HOPITAL retabli=ok";
                })))
                .then(Commands.literal("etat").executes(ctx -> faire(ctx, m -> HopitalScene.etat(m, origine)
                        + operation(ctx.getSource().getServer()))))
                .then(Commands.literal("blesser").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> {
                            ServerPlayer p = joueur(ctx);
                            BodyWounds.clear(p);
                            BodyWounds.add(p, new Wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL,
                                    p.server.overworld().getGameTime(), 0, 0));
                            return "HOPITAL blessures=" + BodyWounds.get(p).size();
                        }))))
                .then(Commands.literal("blessures").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> {
                            ServerPlayer p = joueur(ctx);
                            return "HOPITAL blessures=" + BodyWounds.get(p).size() + " liste="
                                    + BodyWounds.get(p).stream().map(w -> w.kind().name())
                                            .collect(Collectors.joining(",", "-", ""));
                        }))))
                .then(Commands.literal("medecin").executes(ctx -> faire(ctx, E2eHopitalServeur::medecin)))
                .then(Commands.literal("partir").executes(ctx -> faire(ctx, m -> {
                    if (docteur != null && docteur.connecte()) {
                        docteur.quitter();
                    }
                    docteur = null;
                    return "HOPITAL parti=ok";
                })))
                .then(Commands.literal("radio").executes(ctx -> faire(ctx, m -> "HOPITAL radio="
                        + XrayService.start(docteur.joueur(), origine.offset(HopitalScene.RADIO)))))
                .then(Commands.literal("cliche").executes(ctx -> faire(ctx, m -> {
                    ServerPlayer doc = docteur.joueur();
                    int trouve = doc.getInventory().findSlotMatchingItem(
                            new ItemStack(dev.oneforallsurvival.hospital.HospitalRegistry.CLICHE.get()));
                    int rang = trouve >= 0 ? trouve : premier(doc);
                    if (rang < 0) {
                        return "HOPITAL cliche=ABSENT";
                    }
                    ItemStack pile = doc.getInventory().removeItemNoUpdate(rang);
                    doc.setItemInHand(InteractionHand.MAIN_HAND, pile);
                    return "HOPITAL pose=" + ClicheService.place(doc, m, origine.offset(HopitalScene.NEGATOSCOPE));
                })))
                .then(Commands.literal("proposer").then(Commands.argument("nom", StringArgumentType.word())
                        .executes(ctx -> faire(ctx, m -> "HOPITAL offre="
                                + OperationService.offer(docteur.joueur(), joueur(ctx), interne())))))
                .then(Commands.literal("instrument").executes(ctx -> faire(ctx, m -> {
                    ServerPlayer doc = docteur.joueur();
                    ServerPlayer patient = patientOpere(ctx.getSource().getServer());
                    if (patient == null) {
                        return "HOPITAL instrument=AUCUNE";
                    }
                    int fait = OperationService.stepsDone(patient.getUUID());
                    ResourceLocation id = interne().steps().get(fait);
                    ItemStack tenu = tenir(doc, id);
                    boolean pris = OperationService.useInstrument(doc, tenu);
                    return "HOPITAL instrument=" + pris + " etape=" + fait + " faites="
                            + OperationService.stepsDone(patient.getUUID());
                })))
                .then(Commands.literal("steriliser").executes(ctx -> faire(ctx, m -> {
                    AutoclaveBlockEntity a = HopitalScene.autoclave(m, origine);
                    var handler = a.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElseThrow(IllegalStateException::new);
                    int mis = 0;
                    var inv = docteur.joueur().getInventory();
                    for (int i = 0; i < inv.getContainerSize(); i++) {
                        ItemStack s = inv.getItem(i);
                        if (Sterility.isDirty(s)) {
                            ItemStack reste = ItemHandlerHelper.insertItem(handler, s.copy(), false);
                            mis += s.getCount() - reste.getCount();
                            inv.setItem(i, reste);
                        }
                    }
                    return "HOPITAL mis=" + mis;
                })))
                .then(Commands.literal("centrifuger").executes(ctx -> faire(ctx, m -> {
                    StationData data = HopitalScene.station(m, origine, HopitalScene.CENTRIFUGEUSE);
                    data.set(0, new ItemStack(item("hospitals:bloodbagopositive")));
                    data.set(1, new ItemStack(item("hospitals:empty_syringe"), 4));
                    HopitalScene.coffret(m, origine).stationChanged();
                    return "HOPITAL lance=" + CentrifugeService.start(docteur.joueur(), m,
                            origine.offset(HopitalScene.CENTRIFUGEUSE));
                }))));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && docteur != null && docteur.connecte()) {
            docteur.joueur().doTick();
        }
    }

    private static String medecin(ServerLevel m) {
        Vec3 ou = Vec3.atBottomCenterOf(origine.offset(0, 0, 2));
        // Un joueur neuf pour l'économie recevrait sa somme de départ : les stats de l'E2E relues à la relance n'en savent rien.
        dev.oneforallsurvival.economy.EconomyLedger.get(m.getServer()).markStartingGiven(java.util.UUID.nameUUIDFromBytes(
                ("OfflinePlayer:" + DOCTEUR).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        docteur = JoueurDeTest.rejoindre(m, DOCTEUR, ou);
        ServerPlayer p = docteur.joueur();
        p.setGameMode(GameType.SURVIVAL);
        p.teleportTo(m, ou.x, ou.y, ou.z, 0f, 0f);
        RoleSavedData.get(m.getServer()).book().assign(p.getUUID(), RoleBook.DOCTOR_ROLE_ID);
        int i = 1;
        for (ResourceLocation id : interne().steps()) {
            p.getInventory().setItem(i++, new ItemStack(BuiltInRegistries.ITEM.get(id)));
        }
        return "HOPITAL medecin=" + p.getGameProfile().getName() + " instruments=" + (i - 1);
    }

    private static int premier(ServerPlayer doc) {
        for (int i = 0; i < doc.getInventory().getContainerSize(); i++) {
            if (doc.getInventory().getItem(i).is(dev.oneforallsurvival.hospital.HospitalRegistry.CLICHE.get())) {
                return i;
            }
        }
        return -1;
    }

    private static ItemStack tenir(ServerPlayer doc, ResourceLocation id) {
        var inv = doc.getInventory();
        for (int i = 0; i < 9; i++) {
            if (BuiltInRegistries.ITEM.getKey(inv.getItem(i).getItem()).equals(id)) {
                inv.selected = i;
                return inv.getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    private static net.minecraft.world.item.Item item(String id) {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(id));
    }

    static OperationType interne() {
        return OperationTypes.all().stream().filter(t -> t.treats() == OperationType.Treats.INTERNAL_BLEEDING)
                .findFirst().orElseThrow();
    }

    private static ServerPlayer patientOpere(MinecraftServer serveur) {
        return serveur.getPlayerList().getPlayers().stream().filter(p -> OperationService.isPatient(p.getUUID()))
                .findFirst().orElse(null);
    }

    private static String operation(MinecraftServer serveur) {
        ServerPlayer p = patientOpere(serveur);
        return " opere=" + (p == null ? "non" : p.getGameProfile().getName() + ":" + OperationService.stepsDone(p.getUUID()));
    }

    private static ServerPlayer joueur(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getServer().getPlayerList().getPlayerByName(StringArgumentType.getString(ctx, "nom"));
    }

    private interface Geste {
        String faire(ServerLevel monde);
    }

    private static int faire(CommandContext<CommandSourceStack> ctx, Geste geste) {
        if (origine == null) {
            return dire(ctx, "HOPITAL erreur=origine-inconnue");
        }
        try {
            return dire(ctx, geste.faire(ctx.getSource().getServer().overworld()));
        } catch (RuntimeException e) {
            org.apache.logging.log4j.LogManager.getLogger("oneforallsurvival-e2e").error("e2ehopital", e);
            return dire(ctx, "HOPITAL erreur=" + e);
        }
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
