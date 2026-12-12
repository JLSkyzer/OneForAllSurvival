package dev.oneforallsurvival.phone.store;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le catalogue de l'App Store (lot T5) : parmi les applis connues du code ({@link StoreApp}), celles que l'équipe a
 * publiées, avec leur prix en cuivres. L'appli Mairie peut l'être à 0 (lot Maire M4). Vide au départ : rien n'est à vendre tant que l'équipe n'a rien publié
 * ({@code /phone store publier}). Le prix est borné ({@value #MIN_PRICE} à {@value #MAX_PRICE}) à l'écriture comme à la
 * relecture ; une appli inconnue du code, un prix hors bornes ou une ligne illisible sont ignorés au chargement.
 * Fil du serveur seulement.
 */
public final class StoreCatalog extends SavedData {

    public static final String KEY = "oneforallsurvival_store_catalog";

    /** Prix au moins (cuivres) : une appli n'est jamais gratuite par erreur. */
    public static final long MIN_PRICE = 1L;
    /** Prix au plus (cuivres). */
    public static final long MAX_PRICE = 1_000_000L;

    private final Map<StoreApp, Long> prices = new EnumMap<>(StoreApp.class);

    public static StoreCatalog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StoreCatalog::load, StoreCatalog::new, KEY);
    }

    /** Le prix le plus bas de cette appli : {@value #MIN_PRICE}, sauf la Mairie, qui peut être gratuite. */
    public static long minPrice(StoreApp app) {
        return app == StoreApp.MAIRIE ? 0L : MIN_PRICE;
    }

    public static boolean validPrice(StoreApp app, long price) {
        return app != null && price >= minPrice(app) && price <= MAX_PRICE;
    }

    /** Publie l'appli à ce prix, ou change son prix si elle l'était déjà. Faux (rien fait) si le prix est hors bornes. */
    public boolean publish(StoreApp app, long price) {
        if (!validPrice(app, price)) {
            return false;
        }
        Long old = prices.put(app, price);
        if (old == null || old != price) {
            setDirty();
        }
        return true;
    }

    /** Retire l'appli du catalogue ; les téléphones qui l'ont gardent leur appli. Faux si elle n'y était pas. */
    public boolean withdraw(StoreApp app) {
        if (prices.remove(app) == null) {
            return false;
        }
        setDirty();
        return true;
    }

    /** Le prix de l'appli si elle est publiée. */
    public OptionalLong price(StoreApp app) {
        Long p = prices.get(app);
        return p == null ? OptionalLong.empty() : OptionalLong.of(p);
    }

    public boolean published(StoreApp app) {
        return prices.containsKey(app);
    }

    /** Les applis publiées, dans l'ordre de {@link StoreApp}. */
    public List<StoreApp> apps() {
        return new ArrayList<>(prices.keySet());
    }

    public int size() {
        return prices.size();
    }

    @Override
    public String toString() {
        return "StoreCatalog[" + prices.size() + " applis]";
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<StoreApp, Long> entry : prices.entrySet()) {
            CompoundTag t = new CompoundTag();
            t.putString("app", entry.getKey().id());
            t.putLong("price", entry.getValue());
            list.add(t);
        }
        tag.put("apps", list);
        return tag;
    }

    public static StoreCatalog load(CompoundTag tag) {
        StoreCatalog catalog = new StoreCatalog();
        if (!tag.contains("apps", Tag.TAG_LIST)) {
            return catalog;
        }
        ListTag list = tag.getList("apps", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            StoreApp.fromId(t.getString("app")).ifPresent(app -> {
                long price = t.getLong("price");
                if (validPrice(app, price)) {
                    catalog.prices.put(app, price);
                }
            });
        }
        return catalog;
    }
}
