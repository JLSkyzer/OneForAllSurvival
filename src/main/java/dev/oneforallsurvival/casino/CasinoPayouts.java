package dev.oneforallsurvival.casino;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Le paiement en jetons des jeux, commun aux tables qui gardent leur état dans une donnée du monde (blackjack, puis dés et
 * machine à sous) : les unités sont données en jetons, le moins possible ; un joueur absent, mort ou simulé ne reçoit rien tout de
 * suite, ses jetons sont gardés dans la table {@code pending} de l'appelant, sauvegardée avec lui, et livrés à sa connexion ou à sa
 * réapparition. Les messages sont {@code <base>paid} (reçu tout de suite) et {@code <base>paid_late} (livré après coup).
 * La roulette (lot C2) a la même mécanique dans {@code RouletteTables}.
 */
public final class CasinoPayouts {

    private CasinoPayouts() {}

    /** Donne ces unités en jetons au joueur en ligne et vivant, sinon les garde pour plus tard. Rend vrai si elles sont données. */
    public static boolean credit(MinecraftServer server, UUID id, long units, Map<UUID, EnumMap<ChipValue, Long>> pending,
            String messageBase) {
        if (units <= 0L) {
            return true;
        }
        EnumMap<ChipValue, Long> chips = ChipMath.fewest(units);
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null && !(online instanceof FakePlayer) && online.isAlive() && online.connection != null) {
            CasinoTrade.giveChips(online, chips);
            online.sendSystemMessage(Component.translatable(messageBase + "paid", units));
            return true;
        }
        EnumMap<ChipValue, Long> stored = pending.computeIfAbsent(id, k -> new EnumMap<>(ChipValue.class));
        chips.forEach((value, count) -> stored.merge(value, count, Long::sum));
        return false;
    }

    /** Livre ce qui attendait ce joueur ; rend les unités livrées (0 si rien). */
    public static long deliver(ServerPlayer player, Map<UUID, EnumMap<ChipValue, Long>> pending, String messageBase) {
        if (player instanceof FakePlayer) {
            return 0L;
        }
        EnumMap<ChipValue, Long> chips = pending.remove(player.getUUID());
        if (chips == null) {
            return 0L;
        }
        long units = ChipMath.units(chips);
        CasinoTrade.giveChips(player, chips);
        player.sendSystemMessage(Component.translatable(messageBase + "paid_late", units));
        return units;
    }

    public static long pendingUnits(Map<UUID, EnumMap<ChipValue, Long>> pending, UUID player) {
        EnumMap<ChipValue, Long> chips = pending.get(player);
        return chips == null ? 0L : ChipMath.units(chips);
    }

    public static ListTag save(Map<UUID, EnumMap<ChipValue, Long>> pending) {
        ListTag waiting = new ListTag();
        for (Map.Entry<UUID, EnumMap<ChipValue, Long>> e : pending.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putUUID("id", e.getKey());
            e.getValue().forEach((value, count) -> line.putLong(value.name(), count));
            waiting.add(line);
        }
        return waiting;
    }

    public static void load(ListTag saved, Map<UUID, EnumMap<ChipValue, Long>> pending) {
        for (Tag raw : saved) {
            CompoundTag line = (CompoundTag) raw;
            if (!line.hasUUID("id")) {
                continue;
            }
            EnumMap<ChipValue, Long> chips = new EnumMap<>(ChipValue.class);
            for (ChipValue value : ChipValue.values()) {
                long count = line.getLong(value.name());
                if (count > 0L) {
                    chips.put(value, count);
                }
            }
            if (!chips.isEmpty()) {
                pending.put(line.getUUID("id"), chips);
            }
        }
    }
}
