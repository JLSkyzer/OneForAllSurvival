package dev.oneforallsurvival.dev;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.oneforallsurvival.machine.MachineEnergyStorage;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.alarm.AlarmTransmitterBlockEntity;
import dev.oneforallsurvival.police.alert.Alert;
import dev.oneforallsurvival.police.alert.AlertConfig;
import dev.oneforallsurvival.police.alert.RoleAlerts;
import dev.oneforallsurvival.police.recorder.PassageRecorderBlockEntity;
import dev.oneforallsurvival.police.recorder.RecorderLog;
import dev.oneforallsurvival.police.recorder.RecorderRules;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Les relevés du lot Policier P5 pour les essais réels (étape E2E « police » et banc {@code duo-cambriolage}), par la
 * console du serveur ({@code /e2epolice5}) : pose d'un transmetteur d'alarme et d'un enregistreur de passage, relevé de
 * leur état, des alertes ouvertes et des lignes du journal. Réponses en {@code clé=valeur}, sans espace dans les valeurs.
 *
 * <p>L'<b>alimentateur d'essai</b> remplace le réseau électrique : tant qu'une position est « sous courant », sa réserve
 * est remplie à chaque tic ; la couper la vide. La coupure de courant d'un bâtiment (disjoncteur, scellé brisé) est donc
 * <b>simulée</b> ici ; le réseau réel est couvert par les essais du lot électricité, pas par celui-ci.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class E2ePolice5Serveur {

    /** Les blocs que l'alimentateur d'essai tient sous courant. */
    private static final Set<BlockPos> SOUS_COURANT = new HashSet<>();

    private E2ePolice5Serveur() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();
        d.register(Commands.literal("e2epolice5").requires(s -> s.hasPermission(4))
                .then(Commands.literal("alarme").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .then(Commands.argument("nom", StringArgumentType.greedyString())
                                        .executes(E2ePolice5Serveur::poserAlarme)))))
                .then(Commands.literal("enregistreur").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("joueur", StringArgumentType.word())
                                .executes(ctx -> poserEnregistreur(ctx, false))
                                .then(Commands.literal("autre").executes(ctx -> poserEnregistreur(ctx, true))))))
                .then(Commands.literal("courant").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.literal("on").executes(ctx -> courant(ctx, true)))
                        .then(Commands.literal("off").executes(ctx -> courant(ctx, false)))))
                .then(Commands.literal("zone").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument("x", IntegerArgumentType.integer(1, 32))
                                .then(Commands.argument("y", IntegerArgumentType.integer(1, 32))
                                        .then(Commands.argument("z", IntegerArgumentType.integer(1, 32))
                                                .executes(E2ePolice5Serveur::zone))))))
                .then(Commands.literal("etat").then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(E2ePolice5Serveur::etat)))
                .then(Commands.literal("alertes").executes(E2ePolice5Serveur::alertes))
                .then(Commands.literal("journal").then(Commands.argument("action", StringArgumentType.word())
                        .executes(E2ePolice5Serveur::journal)))
                .then(Commands.literal("effacer").executes(ctx -> {
                    RoleAlerts.clear();
                    return dire(ctx, "P5_EFFACER ok=true");
                }))
                .then(Commands.literal("ranger").executes(ctx -> {
                    SOUS_COURANT.clear();
                    RoleAlerts.clear();
                    return dire(ctx, "P5_RANGER ok=true");
                })));
    }

    /** L'alimentateur d'essai : un plein de réserve par tic pour chaque bloc sous courant. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || SOUS_COURANT.isEmpty()) {
            return;
        }
        ServerLevel level = event.getServer().overworld();
        for (BlockPos pos : SOUS_COURANT) {
            BlockEntity be = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
            if (be instanceof AlarmTransmitterBlockEntity alarme) {
                ((MachineEnergyStorage) alarme.energy()).setStored(AlertConfig.alarmCapacity());
            } else if (be instanceof PassageRecorderBlockEntity enregistreur) {
                ((MachineEnergyStorage) enregistreur.energy()).setStored(AlertConfig.recorderCapacity());
            }
        }
    }

    private static int dire(CommandContext<CommandSourceStack> ctx, String texte) {
        ctx.getSource().sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }

    private static String liste(List<String> l) {
        return "[" + String.join(";", l) + "]";
    }

    private static String sansEspace(String s) {
        return s.replace(' ', '_');
    }

    private static int poserAlarme(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getServer().overworld();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ServerPlayer joueur = ctx.getSource().getServer().getPlayerList()
                .getPlayerByName(StringArgumentType.getString(ctx, "joueur"));
        level.setBlockAndUpdate(pos, PoliceRegistry.ALARM_TRANSMITTER.get().defaultBlockState());
        if (level.getBlockEntity(pos) instanceof AlarmTransmitterBlockEntity alarme) {
            if (joueur != null) {
                alarme.setOwner(joueur.getUUID(), joueur.getGameProfile().getName());
            }
            alarme.setLabel(StringArgumentType.getString(ctx, "nom"));
            return dire(ctx, "P5_ALARME ok=true nom=" + sansEspace(alarme.displayName()));
        }
        return dire(ctx, "P5_ALARME ok=false");
    }

    private static int poserEnregistreur(CommandContext<CommandSourceStack> ctx, boolean autre)
            throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getServer().overworld();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        ServerPlayer joueur = ctx.getSource().getServer().getPlayerList()
                .getPlayerByName(StringArgumentType.getString(ctx, "joueur"));
        level.setBlockAndUpdate(pos, PoliceRegistry.PASSAGE_RECORDER.get().defaultBlockState());
        if (level.getBlockEntity(pos) instanceof PassageRecorderBlockEntity enregistreur) {
            if (autre) {
                // Un propriétaire absent : le joueur qui lit n'est ni lui, ni l'équipe désopée.
                enregistreur.setOwner(UUID.nameUUIDFromBytes("e2e-p5-proprietaire".getBytes()), "Proprietaire");
            } else if (joueur != null) {
                enregistreur.setOwner(joueur.getUUID(), joueur.getGameProfile().getName());
            }
            return dire(ctx, "P5_ENREGISTREUR ok=true");
        }
        return dire(ctx, "P5_ENREGISTREUR ok=false");
    }

    private static int courant(CommandContext<CommandSourceStack> ctx, boolean allume) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        if (allume) {
            SOUS_COURANT.add(pos.immutable());
        } else {
            SOUS_COURANT.remove(pos);
            BlockEntity be = ctx.getSource().getServer().overworld().getBlockEntity(pos);
            if (be instanceof AlarmTransmitterBlockEntity alarme) {
                ((MachineEnergyStorage) alarme.energy()).setStored(0);
            } else if (be instanceof PassageRecorderBlockEntity enregistreur) {
                ((MachineEnergyStorage) enregistreur.energy()).setStored(0);
            }
        }
        return dire(ctx, "P5_COURANT sous=" + allume);
    }

    private static int zone(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        if (ctx.getSource().getServer().overworld().getBlockEntity(pos) instanceof PassageRecorderBlockEntity e) {
            e.setZone(new RecorderRules.Zone(IntegerArgumentType.getInteger(ctx, "x"),
                    IntegerArgumentType.getInteger(ctx, "y"), IntegerArgumentType.getInteger(ctx, "z")));
            return dire(ctx, "P5_ZONE ok=true zone=" + e.zone().x() + "x" + e.zone().y() + "x" + e.zone().z());
        }
        return dire(ctx, "P5_ZONE ok=false");
    }

    private static int etat(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        BlockEntity be = ctx.getSource().getServer().overworld().getBlockEntity(pos);
        if (be instanceof AlarmTransmitterBlockEntity alarme) {
            return dire(ctx, "P5_ETAT genre=alarme etat=" + alarme.state().name() + " nom="
                    + sansEspace(alarme.displayName()) + " sous=" + alarme.isPowered());
        }
        if (be instanceof PassageRecorderBlockEntity e) {
            List<RecorderLog.Entry> lignes = e.log().entries();
            long entrees = lignes.stream().filter(l -> l.kind() == RecorderLog.Kind.ENTER).count();
            long trous = lignes.stream().filter(l -> l.kind() == RecorderLog.Kind.GAP).count();
            long masques = lignes.stream().filter(l -> l.kind() == RecorderLog.Kind.ENTER && l.masked()).count();
            List<String> noms = lignes.stream().filter(l -> l.kind() == RecorderLog.Kind.ENTER)
                    .map(l -> l.masked() ? "MASQUE" : sansEspace(l.name())).collect(Collectors.toList());
            return dire(ctx, "P5_ETAT genre=enregistreur etat=" + e.state().name() + " zone=" + e.zone().x() + "x"
                    + e.zone().y() + "x" + e.zone().z() + " lignes=" + lignes.size() + " entrees=" + entrees
                    + " trous=" + trous + " masques=" + masques + " noms=" + liste(noms) + " impulsion="
                    + e.isPulsing());
        }
        return dire(ctx, "P5_ETAT genre=aucun");
    }

    private static int alertes(CommandContext<CommandSourceStack> ctx) {
        List<Alert> ouvertes = RoleAlerts.open();
        return dire(ctx, "P5_ALERTES n=" + ouvertes.size() + " types="
                + liste(ouvertes.stream().map(a -> a.kind().name()).collect(Collectors.toList())) + " noms="
                + liste(ouvertes.stream().map(a -> sansEspace(a.label())).collect(Collectors.toList())));
    }

    /** Le nombre de lignes du journal de la police pour une action (par son nom : WHISTLE, ALARM, RECORDER_READ). */
    private static int journal(CommandContext<CommandSourceStack> ctx) {
        String action = StringArgumentType.getString(ctx, "action");
        long n = PoliceJournal.get(ctx.getSource().getServer()).all().stream()
                .filter(e -> e.action().name().equals(action)).count();
        return dire(ctx, "P5_JOURNAL action=" + action + " n=" + n);
    }
}
