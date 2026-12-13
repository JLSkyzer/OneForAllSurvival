package dev.oneforallsurvival.police.warrant;

import dev.oneforallsurvival.police.CriminalRecords;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.lock.LockProtection;
import dev.oneforallsurvival.police.lock.LockStore;
import dev.oneforallsurvival.police.lock.Locks;
import dev.oneforallsurvival.role.RoleGate;
import dev.oneforallsurvival.townhall.RecordSubject;
import dev.oneforallsurvival.townhall.TownHall;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.UsernameCache;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Délivrer, annuler et exécuter les mandats de perquisition (feature 62). Un mandat ouvre des serrures, des
 * coffres-forts et le stock des étals à un policier qui en porte le papier ; jamais le trésor, et rien ne se casse.
 */
public final class Warrants {

    static final String MESSAGE = "message.oneforallsurvival.warrant.";

    /** Les coffres verrouillés ouverts par mandat, refermés quand il meurt. */
    private static final Map<UUID, BlockPos> OPENED = new HashMap<>();

    private Warrants() {}

    private static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    public static List<WarrantStore.Warrant> active(MinecraftServer server) {
        return WarrantStore.get(server).active(now(server));
    }

    /** La personne de ce nom : connectée, déjà venue, ou au casier. */
    public static Optional<Map.Entry<UUID, String>> person(MinecraftServer server, String name) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.getGameProfile().getName().equalsIgnoreCase(name)) {
                return Optional.of(Map.entry(player.getUUID(), player.getGameProfile().getName()));
            }
        }
        for (Map.Entry<UUID, String> known : UsernameCache.getMap().entrySet()) {
            if (known.getValue().equalsIgnoreCase(name)) {
                return Optional.of(Map.entry(known.getKey(), known.getValue()));
            }
        }
        return CriminalRecords.get(server).find(name).map(p -> Map.entry(p.getId(), p.getName()));
    }

    /** Un mandat sur les serrures d'une personne. Vide au-delà de {@link WarrantRules#MAX_ACTIVE}. */
    public static Optional<WarrantStore.Warrant> issueForPlayer(CommandSourceStack source, UUID target,
            String targetName, String reason) {
        return issue(source, false, target, targetName, 0, 0, 0, reason);
    }

    /** Un mandat sur une zone de la dimension de la source. */
    public static Optional<WarrantStore.Warrant> issueForZone(CommandSourceStack source, int x, int z, int radius,
            String reason) {
        int clamped = Math.max(WarrantRules.RADIUS_MIN, Math.min(radius, WarrantRules.RADIUS_MAX));
        return issue(source, true, Util.NIL_UUID, "", x, z, clamped, reason);
    }

    private static Optional<WarrantStore.Warrant> issue(CommandSourceStack source, boolean zone, UUID target,
            String targetName, int x, int z, int radius, String reason) {
        MinecraftServer server = source.getServer();
        WarrantStore store = WarrantStore.get(server);
        if (store.active(now(server)).size() >= WarrantRules.MAX_ACTIVE) {
            return Optional.empty();
        }
        WarrantStore.Warrant warrant = new WarrantStore.Warrant(store.newId(), zone, target, targetName,
                source.getLevel().dimension().location().toString(), x, z, radius,
                now(server) + PoliceConfig.warrantMinutes() * 1200L, reason, source.getTextName(),
                new LinkedHashSet<>());
        store.put(warrant);
        TownHall.decided(source, RecordSubject.WARRANT, warrant.label(), zone ? "zone" : "player", "", warrant.id(),
                reason);
        PoliceJournal.record(source, target, zone ? warrant.label() : targetName, PoliceAction.WARRANT_ISSUE,
                "mandat n° " + warrant.id());
        if (!zone) {
            CriminalRecords.get(server).note(target, targetName, PoliceAction.WARRANT_ISSUE, source.getPlayer(),
                    "Mandat de perquisition n° " + warrant.id() + " : " + reason);
        }
        return Optional.of(warrant);
    }

    public static boolean revoke(CommandSourceStack source, int id, String reason) {
        MinecraftServer server = source.getServer();
        WarrantStore store = WarrantStore.get(server);
        store.active(now(server));
        WarrantStore.Warrant warrant = store.byId(id);
        if (warrant == null) {
            return false;
        }
        store.remove(id);
        TownHall.decided(source, RecordSubject.WARRANT_REVOKED, warrant.label(), warrant.zone() ? "zone" : "player",
                "", id, reason);
        PoliceJournal.record(source, warrant.target(), warrant.label(), PoliceAction.WARRANT_REVOKE,
                "mandat n° " + id);
        return true;
    }

    /** Remet un papier de ce mandat ; au sol si le sac est plein. */
    public static boolean give(ServerPlayer player, int id) {
        WarrantStore.Warrant warrant = active(player.server).stream().filter(w -> w.id() == id).findFirst()
                .orElse(null);
        if (warrant == null) {
            return false;
        }
        ItemStack paper = new ItemStack(PoliceRegistry.WARRANT.get());
        WarrantItem.write(paper, warrant);
        if (!player.getInventory().add(paper)) {
            player.drop(paper, false);
        }
        return true;
    }

    /**
     * Le mandat qui ouvre à ce policier ce que {@code owner} possède sur cette case : il est policier, libre, debout, et
     * en porte le papier.
     */
    public static Optional<WarrantStore.Warrant> covering(ServerPlayer officer, @Nullable UUID owner, BlockPos pos) {
        if (owner == null || owner.equals(officer.getUUID()) || !RoleGate.canDoPoliceWork(officer)
                || !LockProtection.able(officer)) {
            return Optional.empty();
        }
        Set<Integer> carried = new LinkedHashSet<>();
        for (int slot = 0; slot < officer.getInventory().getContainerSize(); slot++) {
            ItemStack stack = officer.getInventory().getItem(slot);
            if (stack.is(PoliceRegistry.WARRANT.get())) {
                carried.add(WarrantItem.id(stack));
            }
        }
        if (carried.isEmpty()) {
            return Optional.empty();
        }
        String dimension = officer.level().dimension().location().toString();
        return active(officer.server).stream().filter(w -> carried.contains(w.id()))
                .filter(w -> w.zone() ? w.dimension().equals(dimension)
                        && WarrantRules.inZone(w.x(), w.z(), w.radius(), pos.getX(), pos.getZ())
                        : WarrantRules.onOwner(w.target(), owner))
                .findFirst();
    }

    /** La serrure de cette case, ouverte par mandat ({@link Locks#useWarrant}). */
    public static boolean coversLock(ServerPlayer officer, BlockPos pos) {
        return Locks.lockAt(officer.serverLevel(), pos)
                .map(lock -> covering(officer, lock.owner(), pos).isPresent()).orElse(false);
    }

    /** Le policier vient de se servir du mandat sur cette serrure. */
    public static void useOnLock(ServerPlayer officer, BlockPos pos, LockStore.Lock lock) {
        covering(officer, lock.owner(), pos).ifPresent(warrant -> {
            OPENED.put(officer.getUUID(), pos.immutable());
            executed(officer, warrant, lock.owner(), lock.ownerName());
        });
    }

    /**
     * Inscrit l'exécution, une fois par mandat et par propriétaire : casier, journal, et l'avis au propriétaire, tout de
     * suite s'il est là, sinon à sa prochaine connexion.
     */
    public static void executed(ServerPlayer officer, WarrantStore.Warrant warrant, UUID owner, String ownerName) {
        if (!warrant.executed().add(owner)) {
            return;
        }
        MinecraftServer server = officer.server;
        WarrantStore store = WarrantStore.get(server);
        store.setDirty();
        String name = ownerName.isEmpty() ? UsernameCache.getMap().getOrDefault(owner, "") : ownerName;
        CriminalRecords.get(server).note(owner, name, PoliceAction.WARRANT_EXECUTE, officer,
                "Perquisition sous mandat n° " + warrant.id() + " : " + warrant.reason());
        PoliceJournal.record(officer.createCommandSourceStack(), owner, name, PoliceAction.WARRANT_EXECUTE,
                "mandat n° " + warrant.id());
        store.notice(owner, warrant.id() + "\n" + warrant.reason());
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online != null) {
            deliver(online);
        }
        officer.displayClientMessage(Component.translatable(MESSAGE + "executed", warrant.id()), true);
    }

    private static void deliver(ServerPlayer player) {
        for (String notice : WarrantStore.get(player.server).takeNotices(player.getUUID())) {
            String[] parts = notice.split("\n", 2);
            player.sendSystemMessage(Component.translatable(MESSAGE + "notice", parts[0],
                    parts.length > 1 ? parts[1] : ""));
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliver(player);
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !OPENED.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
            closeDead(event.getServer());
        }
    }

    /** Referme les coffres verrouillés ouverts par un mandat qui n'ouvre plus. */
    public static void closeDead(MinecraftServer server) {
        OPENED.entrySet().removeIf(entry -> {
            ServerPlayer officer = server.getPlayerList().getPlayer(entry.getKey());
            if (officer == null || !(officer.containerMenu instanceof ChestMenu)) {
                return true;
            }
            if (!Locks.mayOpen(officer, officer.serverLevel(), entry.getValue())) {
                officer.closeContainer();
                return true;
            }
            return false;
        });
    }
}
