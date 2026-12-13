package dev.oneforallsurvival.farm.granary;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Le registre d'un grenier : chaque dépôt et chaque retrait, du plus ancien au plus récent, plafonné. Deux mouvements
 * qui se suivent, du même joueur sur le même objet en quelques secondes, n'en font qu'un (le net) : déplacer une pile
 * d'une case à l'autre ne laisse pas de trace, et un entonnoir n'écrit pas une ligne par objet.
 */
public final class GranaryLedger {

    /** Fenêtre de regroupement, en millisecondes de temps réel. */
    public static final long MERGE_MILLIS = 10_000L;

    private static final int MAX_NAME = 32;
    private static final int MAX_ITEM = 128;

    public enum Kind {
        DEPOSIT, WITHDRAW
    }

    /**
     * @param actor qui a agi ; {@code null} pour une entrée automatique (trémie, entonnoir)
     * @param day le jour du monde
     */
    public record Line(long epochMillis, long day, @Nullable UUID actor, String actorName, Kind kind, String itemId,
            int count) {
        public Line {
            actorName = clip(actorName, MAX_NAME);
            itemId = clip(itemId, MAX_ITEM);
        }

        public boolean automatic() {
            return actor == null;
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("t", epochMillis);
            tag.putLong("d", day);
            if (actor != null) {
                tag.putUUID("who", actor);
            }
            tag.putString("name", actorName);
            tag.putString("kind", kind.name().toLowerCase(Locale.ROOT));
            tag.putString("item", itemId);
            tag.putInt("n", count);
            return tag;
        }

        /** Une ligne relue, ou {@code null} si elle est abîmée. */
        @Nullable
        static Line load(CompoundTag tag) {
            Kind kind;
            try {
                kind = Kind.valueOf(tag.getString("kind").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return null;
            }
            if (tag.getString("item").isEmpty() || tag.getInt("n") <= 0) {
                return null;
            }
            return new Line(tag.getLong("t"), tag.getLong("d"), tag.hasUUID("who") ? tag.getUUID("who") : null,
                    tag.getString("name"), kind, tag.getString("item"), tag.getInt("n"));
        }
    }

    private static String clip(String text, int max) {
        String value = text == null ? "" : text;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private final ArrayDeque<Line> lines = new ArrayDeque<>();

    public void record(Line line, int maxLines) {
        Line last = lines.peekLast();
        if (last != null && Objects.equals(last.actor(), line.actor()) && last.itemId().equals(line.itemId())
                && last.day() == line.day() && line.epochMillis() - last.epochMillis() <= MERGE_MILLIS
                && line.epochMillis() >= last.epochMillis()) {
            lines.removeLast();
            int net = (last.kind() == line.kind() ? last.count() + line.count() : last.count() - line.count());
            if (net != 0) {
                Kind kind = net > 0 ? last.kind() : line.kind();
                lines.addLast(new Line(line.epochMillis(), line.day(), line.actor(), line.actorName(), kind,
                        line.itemId(), Math.abs(net)));
            }
        } else {
            lines.addLast(line);
        }
        while (lines.size() > Math.max(1, maxLines)) {
            lines.removeFirst();
        }
    }

    public int size() {
        return lines.size();
    }

    /** Jusqu'à {@code count} lignes à partir de la {@code skip}-ième, la plus récente d'abord. */
    public List<Line> newest(int skip, int count) {
        List<Line> out = new ArrayList<>();
        Iterator<Line> newestFirst = lines.descendingIterator();
        int index = 0;
        while (newestFirst.hasNext() && out.size() < count) {
            Line line = newestFirst.next();
            if (index++ >= skip) {
                out.add(line);
            }
        }
        return out;
    }

    public ListTag save() {
        ListTag list = new ListTag();
        lines.forEach(line -> list.add(line.save()));
        return list;
    }

    public void load(ListTag list) {
        lines.clear();
        for (int i = 0; i < list.size(); i++) {
            Tag tag = list.get(i);
            if (tag instanceof CompoundTag compound) {
                Line line = Line.load(compound);
                if (line != null) {
                    lines.addLast(line);
                }
            }
        }
    }
}
