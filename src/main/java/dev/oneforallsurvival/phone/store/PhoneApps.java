package dev.oneforallsurvival.phone.store;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les applis de chaque téléphone (lot T5), liées au {@code phone_id} : toute copie du même téléphone les partage, une
 * autre carte SIM ne change rien. Deux ensembles : les applis <b>installées</b>, et celles <b>payées</b> sur ce téléphone
 * (réinstaller une appli déjà payée est gratuit : pas de remboursement, pas de second paiement). Au plus une entrée par
 * appli connue et par téléphone. Fil du serveur seulement ; aucun identifiant de téléphone dans un {@code toString}.
 */
public final class PhoneApps extends SavedData {

    public static final String KEY = "oneforallsurvival_phone_apps";

    private static final class Entry {
        final Set<StoreApp> installed = EnumSet.noneOf(StoreApp.class);
        final Set<StoreApp> owned = EnumSet.noneOf(StoreApp.class);

        boolean empty() {
            return installed.isEmpty() && owned.isEmpty();
        }
    }

    private final Map<UUID, Entry> phones = new HashMap<>();

    public static PhoneApps get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PhoneApps::load, PhoneApps::new, KEY);
    }

    /** Les applis installées sur ce téléphone (copie). */
    public Set<StoreApp> installed(UUID phone) {
        Entry e = phones.get(phone);
        EnumSet<StoreApp> out = EnumSet.noneOf(StoreApp.class);
        if (e != null) {
            out.addAll(e.installed);
        }
        return out;
    }

    public boolean isInstalled(UUID phone, StoreApp app) {
        Entry e = phones.get(phone);
        return e != null && e.installed.contains(app);
    }

    /** Cette appli a-t-elle été payée sur ce téléphone ? */
    public boolean owned(UUID phone, StoreApp app) {
        Entry e = phones.get(phone);
        return e != null && e.owned.contains(app);
    }

    /** Installe l'appli, et la note payée si {@code paid}. Faux si elle l'était déjà (rien n'est écrit). */
    public boolean install(UUID phone, StoreApp app, boolean paid) {
        Entry e = phones.computeIfAbsent(phone, k -> new Entry());
        boolean changed = e.installed.add(app);
        if (paid) {
            changed |= e.owned.add(app);
        }
        if (changed) {
            setDirty();
        }
        return changed;
    }

    /** Désinstalle l'appli ; l'achat reste noté. Faux si elle n'était pas installée. */
    public boolean uninstall(UUID phone, StoreApp app) {
        Entry e = phones.get(phone);
        if (e == null || !e.installed.remove(app)) {
            return false;
        }
        if (e.empty()) {
            phones.remove(phone);
        }
        setDirty();
        return true;
    }

    /** Efface tout de ce téléphone (applis et achats), à la remise à zéro par l'équipe. */
    public void erase(UUID phone) {
        if (phones.remove(phone) != null) {
            setDirty();
        }
    }

    public int phones() {
        return phones.size();
    }

    @Override
    public String toString() {
        return "PhoneApps[" + phones.size() + " téléphones]";
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Entry> entry : phones.entrySet()) {
            if (entry.getValue().empty()) {
                continue;
            }
            CompoundTag t = new CompoundTag();
            t.putUUID("phone", entry.getKey());
            t.put("installed", ids(entry.getValue().installed));
            t.put("owned", ids(entry.getValue().owned));
            list.add(t);
        }
        tag.put("phones", list);
        return tag;
    }

    private static ListTag ids(Set<StoreApp> apps) {
        ListTag out = new ListTag();
        for (StoreApp app : apps) {
            out.add(net.minecraft.nbt.StringTag.valueOf(app.id()));
        }
        return out;
    }

    public static PhoneApps load(CompoundTag tag) {
        PhoneApps out = new PhoneApps();
        if (!tag.contains("phones", Tag.TAG_LIST)) {
            return out;
        }
        ListTag list = tag.getList("phones", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            if (!t.hasUUID("phone")) {
                continue;
            }
            Entry e = new Entry();
            read(t.getList("installed", Tag.TAG_STRING), e.installed);
            read(t.getList("owned", Tag.TAG_STRING), e.owned);
            if (!e.empty()) {
                out.phones.put(t.getUUID("phone"), e);
            }
        }
        return out;
    }

    private static void read(ListTag list, Set<StoreApp> into) {
        for (int i = 0; i < list.size(); i++) {
            StoreApp.fromId(list.getString(i)).ifPresent(into::add);
        }
    }
}
