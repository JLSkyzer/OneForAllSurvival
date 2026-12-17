package dev.oneforallsurvival.casino.fairness;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceLog;
import dev.oneforallsurvival.role.RoleGate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;

/**
 * Le contrôle d'un jeu par un policier (cahier du casino, feature 123) : quelques secondes devant le jeu, le contrôleur en
 * main, puis le rapport ; puis, au choix, le procès-verbal. Le contrôle ne change rien au jeu. En mémoire seulement : un
 * redémarrage fait recommencer.
 */
public final class FairnessControl {

    /** La durée d'un contrôle : quatre secondes. */
    public static final int DURATION_TICKS = 80;
    private static final double REACH_SQR = 5.0D * 5.0D;
    private static final String K = "message.oneforallsurvival.casino.fair.";
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Running(FairnessService.GameRef ref, InteractionHand hand, int left) {}

    private static final Map<UUID, Running> RUNNING = new LinkedHashMap<>();
    private static final Map<UUID, FairReport> LAST = new LinkedHashMap<>();

    private FairnessControl() {}

    /** Commence le contrôle de ce jeu ; faux si le joueur n'en a pas le droit ou en fait déjà un. */
    public static boolean start(ServerPlayer police, FairnessService.GameRef ref, InteractionHand hand) {
        if (police instanceof FakePlayer || !RoleGate.requirePolice(police) || RUNNING.containsKey(police.getUUID())) {
            return false;
        }
        RUNNING.put(police.getUUID(), new Running(ref, hand, DURATION_TICKS));
        police.displayClientMessage(Component.translatable(K + "running", 0), true);
        return true;
    }

    public static boolean running(UUID police) {
        return RUNNING.containsKey(police);
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !RUNNING.isEmpty()) {
            for (UUID id : List.copyOf(RUNNING.keySet())) {
                ServerPlayer player = event.getServer().getPlayerList().getPlayer(id);
                if (player == null) {
                    RUNNING.remove(id);
                } else {
                    tick(player);
                }
            }
        }
    }

    /** Un tic du contrôle de ce policier (essais compris). */
    public static void tick(ServerPlayer police) {
        Running run = RUNNING.get(police.getUUID());
        if (run == null) {
            return;
        }
        ItemStack held = police.getItemInHand(run.hand);
        net.minecraft.core.BlockPos pos = run.ref.pos().pos();
        if (!police.isAlive() || !held.is(CasinoRegistry.FAIRNESS_TESTER.get())
                || !police.level().dimension().equals(run.ref.pos().dimension())
                || police.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > REACH_SQR
                || FairnessService.at(police.server, run.ref.game(), run.ref.pos()).isEmpty()) {
            RUNNING.remove(police.getUUID());
            police.displayClientMessage(Component.translatable(K + "cancelled"), true);
            return;
        }
        int left = run.left - 1;
        if (left > 0) {
            RUNNING.put(police.getUUID(), new Running(run.ref, run.hand, left));
            if (left % 10 == 0) {
                police.displayClientMessage(
                        Component.translatable(K + "running", 100 * (DURATION_TICKS - left) / DURATION_TICKS), true);
            }
            return;
        }
        RUNNING.remove(police.getUUID());
        finish(police, run.ref);
    }

    private static void finish(ServerPlayer police, FairnessService.GameRef ref) {
        MinecraftServer server = police.server;
        FairReport report = report(server, ref,
                NameVisibility.hidesName(police) ? "" : police.getGameProfile().getName());
        LAST.put(police.getUUID(), report);
        PoliceLog.gesture(police, null, PoliceAction.FAIRNESS_CHECK,
                "casino " + ref.casino() + ", " + ref.game().id() + " " + report.position() + " : " + report.verdict()
                        + ", " + report.setting().mode());
        LOGGER.info("Casino {} : {} controle par {} : {}, reglage {}, {} parties, z {}", ref.casino(), ref.game().id(),
                police.getGameProfile().getName(), report.verdict(), report.setting().mode(), report.rounds(),
                String.format(java.util.Locale.ROOT, "%.2f", report.z()));
        tellManagers(server, ref);
        police.displayClientMessage(Component.translatable(K + "done"), true);
        send(police, report, true);
    }

    public static FairReport report(MinecraftServer server, FairnessService.GameRef ref, String officer) {
        FairnessData data = FairnessData.get(server);
        net.minecraft.core.BlockPos pos = ref.pos().pos();
        return FairReport.of(FairnessService.book(server, ref), data.removed(ref.casino(), ref.game()),
                pos.getX() + " " + pos.getY() + " " + pos.getZ(), System.currentTimeMillis(), officer);
    }

    /** Les gérants apprennent qu'un contrôle a eu lieu, sans voir le rapport. */
    private static void tellManagers(MinecraftServer server, FairnessService.GameRef ref) {
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Component notice = Component.translatable(K + "notice", ref.casino(),
                Component.translatable(ref.game().nameKey()));
        for (UUID id : accounts.managers(ref.casino())) {
            ServerPlayer online = server.getPlayerList().getPlayer(id);
            if (online != null) {
                online.sendSystemMessage(notice);
            } else {
                accounts.addNotice(id, Component.Serializer.toJson(notice));
            }
        }
    }

    public static void send(ServerPlayer player, FairReport report, boolean canSeal) {
        if (player.connection != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new RiggingPackets.Report(report.toTag(), canSeal));
        }
    }

    /** Dresse le procès-verbal du dernier contrôle de ce policier : un seul par contrôle, avec un numéro d'affaire. */
    public static Optional<ItemStack> seal(ServerPlayer police) {
        if (police instanceof FakePlayer || !RoleGate.requirePolice(police)) {
            return Optional.empty();
        }
        FairReport report = LAST.remove(police.getUUID());
        if (report == null) {
            police.displayClientMessage(Component.translatable(K + "no_report"), true);
            return Optional.empty();
        }
        String number = CriminalRecords.get(police.server)
                .nextCaseNumber(Instant.ofEpochMilli(EconomyClock.now()).atZone(ZoneOffset.UTC).getYear());
        ItemStack item = FairnessReportItem.of(report.sealed(number));
        ItemStack given = item.copy();
        if (!police.getInventory().add(given)) {
            police.drop(given, false);
        }
        PoliceLog.gesture(police, null, PoliceAction.FAIRNESS_REPORT, "affaire " + number + " : PV d'équité, casino "
                + report.casino() + ", " + report.game().id());
        police.displayClientMessage(Component.translatable(K + "sealed", number), true);
        return Optional.of(item);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        RUNNING.remove(event.getEntity().getUUID());
        LAST.remove(event.getEntity().getUUID());
    }

    /** Ce que la pile contient (essais). */
    public static CompoundTag lastOf(UUID police) {
        FairReport report = LAST.get(police);
        return report == null ? new CompoundTag() : report.toTag();
    }
}
