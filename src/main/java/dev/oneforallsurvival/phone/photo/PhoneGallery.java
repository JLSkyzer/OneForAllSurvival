package dev.oneforallsurvival.phone.photo;

import dev.oneforallsurvival.phone.PhoneConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les galeries des téléphones (lot T4, tâche 4) : pour chaque téléphone ({@code phone_id}), les photos qu'il garde, la
 * plus récente en tête. La galerie suit le téléphone, pas son porteur : deux copies d'un même téléphone partagent la
 * leur, un téléphone volé garde ses photos (cahier §4). Elle ne retient que des identifiants (et la date et le selfie
 * pour les montrer) : l'image vit dans {@link PhotoFiles}, son auteur dans {@link PhotoIndex}.
 *
 * <p>Chargement tolérant : une entrée mal formée est sautée, les bornes sont relues ({@link #MAX_PER_PHONE},
 * {@link #MAX_PHONES}), jamais d'exception à la lecture.
 */
public final class PhoneGallery extends SavedData {

    public static final String KEY = "oneforallsurvival_photo_gallery";

    /** Borne dure d'une galerie à la lecture : le plafond réglable de {@code galleryMax}. */
    public static final int MAX_PER_PHONE = 2_000;
    /** Borne dure du nombre de galeries à la lecture. */
    static final int MAX_PHONES = 100_000;

    /** Ce que {@link #add} répond. */
    public enum AddResult { ADDED, ALREADY, FULL }

    private final Map<UUID, List<PhotoRef>> galleries = new LinkedHashMap<>();

    public static PhoneGallery get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PhoneGallery::load, PhoneGallery::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    /** Les photos de ce téléphone, la plus récente en tête (copie). */
    public List<PhotoRef> photos(UUID phoneId) {
        List<PhotoRef> list = galleries.get(phoneId);
        return list == null ? List.of() : List.copyOf(list);
    }

    public int count(UUID phoneId) {
        List<PhotoRef> list = galleries.get(phoneId);
        return list == null ? 0 : list.size();
    }

    public boolean contains(UUID phoneId, UUID photo) {
        List<PhotoRef> list = galleries.get(phoneId);
        if (list == null) {
            return false;
        }
        for (PhotoRef ref : list) {
            if (ref.id().equals(photo)) {
                return true;
            }
        }
        return false;
    }

    /** Toutes les photos qu'une galerie cite : la source de références du balayage. */
    public Set<UUID> referenced() {
        Set<UUID> out = new HashSet<>();
        for (List<PhotoRef> list : galleries.values()) {
            for (PhotoRef ref : list) {
                out.add(ref.id());
            }
        }
        return out;
    }

    public int phones() {
        return galleries.size();
    }

    // ---------------------------------------------------------------------------------------------
    // Écriture
    // ---------------------------------------------------------------------------------------------

    /** {@link #add(UUID, PhotoRef, int)} sous le plafond réglable {@code galleryMax}. */
    public AddResult add(UUID phoneId, PhotoRef ref) {
        return add(phoneId, ref, PhoneConfig.galleryMax());
    }

    /**
     * Range une photo en tête de la galerie : {@link AddResult#ALREADY} si elle y est, {@link AddResult#FULL} si la
     * galerie a déjà {@code max} photos (rien n'est changé).
     */
    public AddResult add(UUID phoneId, PhotoRef ref, int max) {
        if (contains(phoneId, ref.id())) {
            return AddResult.ALREADY;
        }
        List<PhotoRef> list = galleries.get(phoneId);
        if (list != null && list.size() >= Math.min(max, MAX_PER_PHONE)) {
            return AddResult.FULL;
        }
        if (list == null) {
            if (galleries.size() >= MAX_PHONES || max <= 0) {
                return AddResult.FULL;
            }
            list = new ArrayList<>();
            galleries.put(phoneId, list);
        }
        list.add(0, ref);
        setDirty();
        return AddResult.ADDED;
    }

    /** Retire une photo de cette galerie ; vrai si elle y était. */
    public boolean remove(UUID phoneId, UUID photo) {
        List<PhotoRef> list = galleries.get(phoneId);
        if (list == null || !list.removeIf(ref -> ref.id().equals(photo))) {
            return false;
        }
        if (list.isEmpty()) {
            galleries.remove(phoneId);
        }
        setDirty();
        return true;
    }

    /** Retire une photo de toutes les galeries (retrait par l'équipe) ; rend les téléphones qui la gardaient. */
    public Set<UUID> removeEverywhere(UUID photo) {
        Set<UUID> phones = new HashSet<>();
        for (var it = galleries.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            if (entry.getValue().removeIf(ref -> ref.id().equals(photo))) {
                phones.add(entry.getKey());
                if (entry.getValue().isEmpty()) {
                    it.remove();
                }
            }
        }
        if (!phones.isEmpty()) {
            setDirty();
        }
        return phones;
    }

    /** Vide la galerie d'un téléphone (effacement du téléphone). Rend les photos qu'elle gardait. */
    public List<PhotoRef> clear(UUID phoneId) {
        List<PhotoRef> removed = galleries.remove(phoneId);
        if (removed == null) {
            return List.of();
        }
        setDirty();
        return List.copyOf(removed);
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag phones = new ListTag();
        for (Map.Entry<UUID, List<PhotoRef>> entry : galleries.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putUUID("phone", entry.getKey());
            ListTag photos = new ListTag();
            for (PhotoRef ref : entry.getValue()) {
                CompoundTag p = new CompoundTag();
                p.putUUID("id", ref.id());
                p.putLong("at", ref.atMillis());
                p.putBoolean("selfie", ref.selfie());
                photos.add(p);
            }
            line.put("photos", photos);
            phones.add(line);
        }
        tag.put("phones", phones);
        return tag;
    }

    public static PhoneGallery load(CompoundTag tag) {
        PhoneGallery gallery = new PhoneGallery();
        if (!tag.contains("phones", Tag.TAG_LIST)) {
            return gallery;
        }
        ListTag phones = tag.getList("phones", Tag.TAG_COMPOUND);
        for (int i = 0; i < phones.size() && gallery.galleries.size() < MAX_PHONES; i++) {
            CompoundTag line = phones.getCompound(i);
            if (!line.hasUUID("phone") || !line.contains("photos", Tag.TAG_LIST)) {
                continue;
            }
            ListTag photos = line.getList("photos", Tag.TAG_COMPOUND);
            List<PhotoRef> list = new ArrayList<>();
            Set<UUID> seen = new HashSet<>();
            for (int j = 0; j < photos.size() && list.size() < MAX_PER_PHONE; j++) {
                CompoundTag p = photos.getCompound(j);
                if (p.hasUUID("id") && seen.add(p.getUUID("id"))) {
                    list.add(new PhotoRef(p.getUUID("id"), Math.max(0L, p.getLong("at")), p.getBoolean("selfie")));
                }
            }
            if (!list.isEmpty()) {
                gallery.galleries.put(line.getUUID("phone"), list);
            }
        }
        return gallery;
    }
}
