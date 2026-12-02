package dev.oneforallsurvival.phone.photo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le journal des photos (envoi, retrait par l'équipe, suppression par balayage), pour l'équipe seulement : qui, avec
 * quel téléphone, quelle taille, quand. Borné à {@value #MAX_LINES} lignes, la plus ancienne tombe. Aucune image,
 * jamais ; aucun {@code toString} ne sort l'auteur ni le téléphone.
 */
public final class PhotoLog extends SavedData {

    public static final String KEY = "oneforallsurvival_photo_log";
    public static final int MAX_LINES = 2_000;
    static final int MAX_NAME = 32;

    public enum Kind {
        UPLOAD,
        STAFF_REMOVED,
        SWEPT
    }

    public record Line(long atMillis, Kind kind, UUID photo, UUID author, String authorName, UUID phoneId, int bytes) {
        @Override
        public String toString() {
            return "Ligne[" + kind + ", photo " + photo + ", " + bytes + " octets]";
        }
    }

    private final Deque<Line> lines = new ArrayDeque<>();

    public static PhotoLog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PhotoLog::load, PhotoLog::new, KEY);
    }

    /** Ajoute une ligne ; au plafond, la plus ancienne tombe. */
    public void append(Line line) {
        lines.addLast(line);
        while (lines.size() > MAX_LINES) {
            lines.pollFirst();
        }
        setDirty();
    }

    public int size() {
        return lines.size();
    }

    /** Les {@code n} lignes les plus récentes, la plus récente en tête. */
    public List<Line> latest(int n) {
        List<Line> out = new ArrayList<>();
        var it = lines.descendingIterator();
        while (it.hasNext() && out.size() < Math.max(0, n)) {
            out.add(it.next());
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Line l : lines) {
            CompoundTag row = new CompoundTag();
            row.putLong("at", l.atMillis());
            row.putString("kind", l.kind().name());
            row.putUUID("photo", l.photo());
            row.putUUID("author", l.author());
            row.putString("name", l.authorName());
            row.putUUID("phone", l.phoneId());
            row.putInt("bytes", l.bytes());
            list.add(row);
        }
        tag.put("lines", list);
        return tag;
    }

    /** Relit le journal sans jamais planter : une ligne illisible est ignorée, les {@value #MAX_LINES} dernières restent. */
    public static PhotoLog load(CompoundTag tag) {
        PhotoLog log = new PhotoLog();
        for (Tag t : tag.getList("lines", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) t;
            if (!row.hasUUID("photo") || !row.hasUUID("author") || !row.hasUUID("phone")) {
                continue;
            }
            Kind kind;
            try {
                kind = Kind.valueOf(row.getString("kind"));
            } catch (IllegalArgumentException e) {
                continue;
            }
            String name = row.getString("name");
            if (name.length() > MAX_NAME) {
                name = name.substring(0, MAX_NAME);
            }
            log.lines.addLast(new Line(row.getLong("at"), kind, row.getUUID("photo"), row.getUUID("author"), name,
                    row.getUUID("phone"), Math.max(0, row.getInt("bytes"))));
            while (log.lines.size() > MAX_LINES) {
                log.lines.pollFirst();
            }
        }
        return log;
    }
}
