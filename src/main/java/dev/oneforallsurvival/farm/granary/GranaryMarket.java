package dev.oneforallsurvival.farm.granary;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le rachat des réserves par la ville, pour tous les greniers : ses offres (prix à l'unité, quantité encore voulue),
 * fixées par le maire, et ce que chacun a retiré d'un grenier sans l'avoir rendu. Un dépôt commence par rendre ce qui
 * a été pris : reprendre et reposer n'est ni payé ni compté.
 */
public final class GranaryMarket extends SavedData {

    private static final String KEY = "oneforallsurvival_granary_market";
    public static final long MAX_PRICE = 1_000_000L;
    public static final int MAX_QUANTITY = 100_000;

    /**
     * @param price le prix à l'unité, en cuivres
     * @param remaining la quantité que la ville veut encore
     */
    public record Offer(long price, int remaining) {
        public Offer {
            price = Math.max(1L, Math.min(MAX_PRICE, price));
            remaining = Math.max(0, Math.min(MAX_QUANTITY, remaining));
        }
    }

    private final Map<String, Offer> offers = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Integer>> owed = new LinkedHashMap<>();

    public static GranaryMarket get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(GranaryMarket::load, GranaryMarket::new, KEY);
    }

    public Map<String, Offer> offers() {
        return Collections.unmodifiableMap(offers);
    }

    public Optional<Offer> offer(String item) {
        return Optional.ofNullable(offers.get(item));
    }

    public void setOffer(String item, Offer offer) {
        offers.put(item, offer);
        setDirty();
    }

    public boolean removeOffer(String item) {
        if (offers.remove(item) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    public int owed(UUID player, String item) {
        return owed.getOrDefault(player, Map.of()).getOrDefault(item, 0);
    }

    /** Ce joueur a retiré {@code count} objets d'un grenier. */
    public void took(UUID player, String item, int count) {
        if (count <= 0) {
            return;
        }
        owed.computeIfAbsent(player, k -> new LinkedHashMap<>()).merge(item, count, Integer::sum);
        setDirty();
    }

    /** Ce joueur dépose {@code count} objets : ce qui rend un retrait est absorbé ; rend le reste, le dépôt net. */
    public int gave(UUID player, String item, int count) {
        int absorbed = Math.min(Math.max(0, count), owed(player, item));
        if (absorbed > 0) {
            Map<String, Integer> mine = owed.get(player);
            mine.merge(item, -absorbed, Integer::sum);
            if (mine.get(item) <= 0) {
                mine.remove(item);
            }
            if (mine.isEmpty()) {
                owed.remove(player);
            }
            setDirty();
        }
        return count - absorbed;
    }

    /** Ce que la ville prend de {@code net} unités : limité à la quantité voulue et à ce que le trésor peut payer. */
    public static int affordable(int net, Offer offer, long treasury) {
        long byMoney = treasury / offer.price();
        return (int) Math.max(0L, Math.min(Math.min(net, offer.remaining()), byMoney));
    }

    /** La ville a pris {@code units} unités : la quantité voulue baisse, l'offre reste affichée à zéro. */
    public void bought(String item, int units) {
        Offer offer = offers.get(item);
        if (offer != null && units > 0) {
            offers.put(item, new Offer(offer.price(), offer.remaining() - units));
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        offers.forEach((item, offer) -> {
            CompoundTag entry = new CompoundTag();
            entry.putString("item", item);
            entry.putLong("price", offer.price());
            entry.putInt("remaining", offer.remaining());
            list.add(entry);
        });
        tag.put("offers", list);
        ListTag debts = new ListTag();
        owed.forEach((player, items) -> items.forEach((item, count) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("who", player);
            entry.putString("item", item);
            entry.putInt("n", count);
            debts.add(entry);
        }));
        tag.put("owed", debts);
        return tag;
    }

    public static GranaryMarket load(CompoundTag tag) {
        GranaryMarket market = new GranaryMarket();
        ListTag list = tag.getList("offers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.getString("item").isEmpty() && entry.getLong("price") > 0L) {
                market.offers.put(entry.getString("item"), new Offer(entry.getLong("price"), entry.getInt("remaining")));
            }
        }
        ListTag debts = tag.getList("owed", Tag.TAG_COMPOUND);
        for (int i = 0; i < debts.size(); i++) {
            CompoundTag entry = debts.getCompound(i);
            if (entry.hasUUID("who") && entry.getInt("n") > 0) {
                market.owed.computeIfAbsent(entry.getUUID("who"), k -> new LinkedHashMap<>())
                        .put(entry.getString("item"), entry.getInt("n"));
            }
        }
        return market;
    }
}
