package dev.oneforallsurvival.phone.photo;

import dev.oneforallsurvival.phone.PhoneConfig;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * L'index léger des photos du serveur (les images sont des fichiers, voir {@link PhotoFiles}) : qui l'a prise, avec quel
 * téléphone, quand, combien d'octets, et si l'équipe l'a retirée. Le quota se compte ici. Ne se touche que depuis le fil
 * du serveur. Aucun {@code toString} ne sort un auteur ni un téléphone.
 *
 * <p>Les photos retirées par l'équipe restent à l'index comme « retirées » (pour que les fils et galeries disent « Photo
 * retirée par l'équipe ») sans compter dans aucun quota ; au plus {@value #MAX_REMOVED} restent, la plus ancienne
 * s'oublie. Le chargement ne plante jamais : une entrée illisible est ignorée, les bornes sont relues.
 */
public final class PhotoIndex extends SavedData {

    public static final String KEY = "oneforallsurvival_photos";

    /** Retraits gardés à l'index. */
    public static final int MAX_REMOVED = 2_000;
    /** Entrées relues au plus à la lecture du disque, quelle que soit la configuration. */
    static final int HARD_CAP = 100_000;
    /** Avis gardés au plus par auteur absent, et auteurs avec avis. */
    static final int MAX_NOTICES_PER_AUTHOR = 50;
    static final int MAX_NOTICE_AUTHORS = 1_000;
    static final int MAX_NAME = 32;

    /** Le retrait d'une photo par l'équipe. */
    public record Removal(UUID staff, long atMillis) {
        @Override
        public String toString() {
            return "Removal[at=" + atMillis + "]";
        }
    }

    /** Une photo rangée ({@code video} : une vidéo, suite de JPEG de {@link VideoContainer}). */
    public record Entry(UUID id, UUID author, String authorName, UUID phoneId, long atMillis, int bytes,
            boolean selfie, @Nullable Removal removed, boolean video) {

        /** Une photo (pas une vidéo). */
        public Entry(UUID id, UUID author, String authorName, UUID phoneId, long atMillis, int bytes, boolean selfie,
                @Nullable Removal removed) {
            this(id, author, authorName, phoneId, atMillis, bytes, selfie, removed, false);
        }

        public boolean live() {
            return removed == null;
        }

        @Override
        public String toString() {
            return "Photo[" + id + ", " + bytes + " octets" + (removed != null ? ", retiree" : "") + "]";
        }
    }

    /** Place pour une photo de plus d'un auteur. */
    public enum Room {
        YES,
        PLAYER_FULL,
        SERVER_FULL
    }

    private final Map<UUID, Entry> entries = new LinkedHashMap<>();
    private final Map<UUID, List<UUID>> notices = new LinkedHashMap<>();

    public static PhotoIndex get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PhotoIndex::load, PhotoIndex::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Lecture
    // ---------------------------------------------------------------------------------------------

    /** Photos gardées de cet auteur : les retirées ne comptent pas. */
    public int countBy(UUID author) {
        int n = 0;
        for (Entry e : entries.values()) {
            if (e.live() && e.author().equals(author)) {
                n++;
            }
        }
        return n;
    }

    /** Photos gardées sur le serveur : les retirées ne comptent pas. */
    public int liveCount() {
        int n = 0;
        for (Entry e : entries.values()) {
            if (e.live()) {
                n++;
            }
        }
        return n;
    }

    public int size() {
        return entries.size();
    }

    /** Y a-t-il de la place pour une photo de plus de cet auteur, aux plafonds de la configuration ? */
    public Room room(UUID author) {
        return room(author, PhoneConfig.photosPerPlayer(), PhoneConfig.photosServerMax());
    }

    /** Y a-t-il de la place pour une photo de plus de cet auteur, à ces plafonds ? */
    public Room room(UUID author, int perPlayer, int serverMax) {
        if (countBy(author) >= perPlayer) {
            return Room.PLAYER_FULL;
        }
        if (liveCount() >= serverMax) {
            return Room.SERVER_FULL;
        }
        return Room.YES;
    }

    /** Vidéos gardées de cet auteur : les retirées ne comptent pas. */
    public int videoCountBy(UUID author) {
        int n = 0;
        for (Entry e : entries.values()) {
            if (e.live() && e.video() && e.author().equals(author)) {
                n++;
            }
        }
        return n;
    }

    /** Vidéos gardées sur le serveur : les retirées ne comptent pas. */
    public int liveVideoCount() {
        int n = 0;
        for (Entry e : entries.values()) {
            if (e.live() && e.video()) {
                n++;
            }
        }
        return n;
    }

    /**
     * Y a-t-il de la place pour une vidéo de plus de cet auteur ? Une vidéo compte d'abord comme une photo
     * ({@link #room(UUID, int, int)}), puis aux plafonds propres aux vidéos.
     */
    public Room videoRoom(UUID author, int photosPerPlayer, int photosServerMax, int videosPerPlayer,
            int videosServerMax) {
        Room room = room(author, photosPerPlayer, photosServerMax);
        if (room != Room.YES) {
            return room;
        }
        if (videoCountBy(author) >= videosPerPlayer) {
            return Room.PLAYER_FULL;
        }
        return liveVideoCount() >= videosServerMax ? Room.SERVER_FULL : Room.YES;
    }

    public Optional<Entry> get(UUID id) {
        return Optional.ofNullable(entries.get(id));
    }

    /** Les photos de cet auteur, retirées comprises, la plus récente en tête. */
    public List<Entry> by(UUID author) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (e.author().equals(author)) {
                out.add(e);
            }
        }
        out.sort(Comparator.comparingLong(Entry::atMillis).reversed());
        return out;
    }

    /** Toutes les entrées, retirées comprises (copie). */
    public List<Entry> all() {
        return new ArrayList<>(entries.values());
    }

    /** Les identifiants des photos gardées (les retirées n'en sont pas). */
    public Set<UUID> live() {
        Set<UUID> out = new HashSet<>();
        for (Entry e : entries.values()) {
            if (e.live()) {
                out.add(e.id());
            }
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Écriture
    // ---------------------------------------------------------------------------------------------

    /** Range une photo ; refusée (faux) si l'identifiant existe déjà. */
    public boolean add(Entry entry) {
        if (entries.containsKey(entry.id())) {
            return false;
        }
        entries.put(entry.id(), entry);
        setDirty();
        return true;
    }

    /** Marque la photo comme retirée par l'équipe ; faux si inconnue ou déjà retirée. */
    public boolean markRemoved(UUID id, Removal removal) {
        Entry e = entries.get(id);
        if (e == null || !e.live()) {
            return false;
        }
        entries.put(id, new Entry(e.id(), e.author(), e.authorName(), e.phoneId(), e.atMillis(), e.bytes(),
                e.selfie(), removal, e.video()));
        trimRemoved();
        setDirty();
        return true;
    }

    /** Oublie tout de cette photo (balayage, échec d'écriture) ; l'entrée retirée si elle existait. */
    public Optional<Entry> remove(UUID id) {
        Entry e = entries.remove(id);
        if (e != null) {
            setDirty();
        }
        return Optional.ofNullable(e);
    }

    private void trimRemoved() {
        List<Entry> removed = new ArrayList<>();
        for (Entry e : entries.values()) {
            if (!e.live()) {
                removed.add(e);
            }
        }
        if (removed.size() <= MAX_REMOVED) {
            return;
        }
        removed.sort(Comparator.comparingLong(e -> e.removed().atMillis()));
        for (int i = 0; i < removed.size() - MAX_REMOVED; i++) {
            entries.remove(removed.get(i).id());
        }
    }

    /** Garde un avis de retrait pour un auteur absent (au plus {@value #MAX_NOTICES_PER_AUTHOR} par auteur). */
    public void addNotice(UUID author, UUID photo) {
        if (!notices.containsKey(author) && notices.size() >= MAX_NOTICE_AUTHORS) {
            return;
        }
        List<UUID> list = notices.computeIfAbsent(author, id -> new ArrayList<>());
        if (list.size() < MAX_NOTICES_PER_AUTHOR && !list.contains(photo)) {
            list.add(photo);
            setDirty();
        }
    }

    /** Rend et oublie les avis gardés pour cet auteur. */
    public List<UUID> takeNotices(UUID author) {
        List<UUID> list = notices.remove(author);
        if (list == null) {
            return List.of();
        }
        setDirty();
        return list;
    }

    public int pendingNotices(UUID author) {
        List<UUID> list = notices.get(author);
        return list == null ? 0 : list.size();
    }

    // ---------------------------------------------------------------------------------------------
    // Disque
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : entries.values()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("id", e.id());
            row.putUUID("author", e.author());
            row.putString("name", e.authorName());
            row.putUUID("phone", e.phoneId());
            row.putLong("at", e.atMillis());
            row.putInt("bytes", e.bytes());
            row.putBoolean("selfie", e.selfie());
            if (e.video()) {
                row.putBoolean("video", true);
            }
            if (e.removed() != null) {
                row.putUUID("staff", e.removed().staff());
                row.putLong("removedAt", e.removed().atMillis());
            }
            list.add(row);
        }
        tag.put("photos", list);
        ListTag notes = new ListTag();
        for (Map.Entry<UUID, List<UUID>> n : notices.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("author", n.getKey());
            ListTag ids = new ListTag();
            for (UUID id : n.getValue()) {
                CompoundTag one = new CompoundTag();
                one.putUUID("id", id);
                ids.add(one);
            }
            row.put("ids", ids);
            notes.add(row);
        }
        tag.put("notices", notes);
        return tag;
    }

    /** Relit l'index sans jamais planter : une entrée sans identifiant ou en double est ignorée. */
    public static PhotoIndex load(CompoundTag tag) {
        PhotoIndex index = new PhotoIndex();
        for (Tag t : tag.getList("photos", Tag.TAG_COMPOUND)) {
            if (index.entries.size() >= HARD_CAP) {
                break;
            }
            CompoundTag row = (CompoundTag) t;
            if (!row.hasUUID("id") || !row.hasUUID("author") || !row.hasUUID("phone")
                    || index.entries.containsKey(row.getUUID("id"))) {
                continue;
            }
            Removal removal = row.hasUUID("staff") ? new Removal(row.getUUID("staff"), row.getLong("removedAt")) : null;
            String name = row.getString("name");
            if (name.length() > MAX_NAME) {
                name = name.substring(0, MAX_NAME);
            }
            UUID id = row.getUUID("id");
            index.entries.put(id, new Entry(id, row.getUUID("author"), name, row.getUUID("phone"),
                    row.getLong("at"), Math.max(0, row.getInt("bytes")), row.getBoolean("selfie"), removal,
                    row.getBoolean("video")));
        }
        index.trimRemoved();
        for (Tag t : tag.getList("notices", Tag.TAG_COMPOUND)) {
            if (index.notices.size() >= MAX_NOTICE_AUTHORS) {
                break;
            }
            CompoundTag row = (CompoundTag) t;
            if (!row.hasUUID("author")) {
                continue;
            }
            List<UUID> ids = new ArrayList<>();
            for (Tag one : row.getList("ids", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) one;
                if (c.hasUUID("id") && ids.size() < MAX_NOTICES_PER_AUTHOR) {
                    ids.add(c.getUUID("id"));
                }
            }
            if (!ids.isEmpty()) {
                index.notices.put(row.getUUID("author"), ids);
            }
        }
        return index;
    }
}
