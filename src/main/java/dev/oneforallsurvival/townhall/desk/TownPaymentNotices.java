package dev.oneforallsurvival.townhall.desk;

import dev.oneforallsurvival.economy.CoinMath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Les avis de versement des absents ({@link TownPayment}) : dits une fois à la prochaine connexion, gardés avec le monde
 * (les {@value #MAX_PER_PLAYER} derniers par joueur). L'argent, lui, est déjà arrivé. Fil du serveur.
 */
public final class TownPaymentNotices extends SavedData {

    private static final String KEY = "oneforallsurvival_town_payments";
    private static final int MAX_PER_PLAYER = 30;

    private record Notice(long amount, String reason) {}

    private final Map<UUID, List<Notice>> waiting = new LinkedHashMap<>();

    private TownPaymentNotices() {}

    static TownPaymentNotices get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(TownPaymentNotices::load, TownPaymentNotices::new, KEY);
    }

    void add(UUID player, long amount, String reason) {
        List<Notice> mine = waiting.computeIfAbsent(player, id -> new ArrayList<>());
        mine.add(new Notice(amount, reason));
        while (mine.size() > MAX_PER_PLAYER) {
            mine.remove(0);
        }
        setDirty();
    }

    /** À la connexion : les versements reçus en son absence. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        TownPaymentNotices notices = get(player.server);
        List<Notice> mine = notices.waiting.remove(player.getUUID());
        if (mine == null) {
            return;
        }
        notices.setDirty();
        for (Notice n : mine) {
            player.sendSystemMessage(Component.translatable("message.oneforallsurvival.townhall.paid",
                    CoinMath.format(n.amount()), n.reason()));
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        waiting.forEach((id, mine) -> mine.forEach(n -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("who", id);
            one.putLong("sum", n.amount());
            one.putString("why", n.reason());
            list.add(one);
        }));
        tag.put("waiting", list);
        return tag;
    }

    private static TownPaymentNotices load(CompoundTag tag) {
        TownPaymentNotices out = new TownPaymentNotices();
        for (Tag raw : tag.getList("waiting", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            if (one.hasUUID("who")) {
                out.add(one.getUUID("who"), one.getLong("sum"), one.getString("why"));
            }
        }
        return out;
    }
}
