package dev.oneforallsurvival.police.recorder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Le registre d'un enregistreur de passage (lot P5, tâche 5), sans monde : les entrées dans la zone, les <b>trous</b> et le
 * plafond de lignes. Les heures sont celles de l'horloge du serveur (millisecondes) ; l'appelant donne l'heure à chaque pas.
 *
 * <ul>
 *   <li>Une entrée est notée une fois, quand le joueur passe de dehors à dedans. Un joueur masqué est noté « inconnu masqué »
 *       sans nom ({@link Entry#masked()}) : le nom n'est jamais gardé.
 *   <li>Une coupure ou une panne (l'enregistreur ne tourne pas) laisse un <b>trou</b> « aucun relevé de… à… », noté à la
 *       reprise, s'il a duré au moins le seuil. Rien ne se note avant que l'enregistreur ait tourné une première fois
 *       (une machine neuve qu'on branche tard n'a pas de trou). Le temps où personne ne charge le bloc n'est pas un trou :
 *       il ne tourne pas, donc ne compte pas, et personne n'a pu entrer.
 *   <li>Après un trou, ceux qui sont déjà dans la zone à la reprise ne sont pas notés (ils n'y sont pas « entrés » devant
 *       lui) : c'est le trou lui-même qui est l'indice.
 *   <li>Le premier pas après la création ou le chargement du bloc lit qui est dans la zone sans rien noter : un
 *       redémarrage du serveur n'invente pas d'entrées.
 *   <li>Au plafond, la ligne la plus ancienne part.
 * </ul>
 */
public final class RecorderLog {

    /** Une ligne du registre. */
    public enum Kind { ENTER, GAP }

    /**
     * Une entrée ({@code from} = l'heure, {@code to} = {@code from}) ou un trou (de {@code from} à {@code to}).
     * {@code name} : le nom que le Tab montrait, vide pour un masqué et pour un trou.
     */
    public record Entry(Kind kind, long from, long to, String name, boolean masked) {

        public static Entry enter(long at, String name, boolean masked) {
            return new Entry(Kind.ENTER, at, at, masked ? "" : name, masked);
        }

        public static Entry gap(long from, long to) {
            return new Entry(Kind.GAP, from, Math.max(from, to), "", false);
        }

        /** {@code toString} ne montre aucun nom. */
        @Override
        public String toString() {
            return "Entry[" + kind + (masked ? ", masqué" : "") + "]";
        }
    }

    /** Un joueur présent dans la zone : son identifiant, le nom que ses voisins lisent, et s'il est masqué. */
    public record Seen(UUID id, String name, boolean masked) {}

    private static final String TAG_ENTRIES = "entries";
    private static final String TAG_KIND = "k";
    private static final String TAG_FROM = "f";
    private static final String TAG_TO = "t";
    private static final String TAG_NAME = "n";
    private static final String TAG_MASKED = "m";
    private static final String TAG_ARMED = "armed";
    private static final String TAG_DOWN_SINCE = "down_since";
    private static final String TAG_LAST_DOWN = "last_down";

    private final List<Entry> entries = new ArrayList<>();
    private final Set<UUID> inside = new HashSet<>();
    private boolean armed;
    /** Pas encore de relevé depuis la création ou la lecture : le premier pas lit qui est dedans sans rien noter. */
    private boolean fresh = true;
    private long downSince = -1;
    private long lastDown = -1;

    /** Les lignes, la plus ancienne d'abord. */
    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    /** Une coupure est en cours (une reprise doit relire qui est dans la zone). */
    public boolean gapOpen() {
        return downSince >= 0;
    }

    /** L'enregistreur a-t-il déjà tourné ? */
    public boolean armed() {
        return armed;
    }

    /** Oublie qui est dedans, sans rien noter (la zone a changé de taille). */
    public void resync(Collection<Seen> present) {
        inside.clear();
        present.forEach(p -> inside.add(p.id()));
    }

    /**
     * Un pas. {@code recording} : l'enregistreur tourne (sous courant, hors panne) ; {@code present} : qui est dans la zone
     * (relu seulement quand il tourne). Renvoie le nombre d'entrées nouvellement notées.
     */
    public int step(long now, boolean recording, Collection<Seen> present, long minGapMillis, int maxLines) {
        if (!recording) {
            if (armed) {
                if (downSince < 0) {
                    downSince = now;
                }
                lastDown = now;
            }
            return 0;
        }
        armed = true;
        boolean longGap = false;
        if (downSince >= 0) {
            if (lastDown - downSince >= minGapMillis) {
                add(Entry.gap(downSince, lastDown), maxLines);
                longGap = true;
            }
            downSince = -1;
            lastDown = -1;
        }
        if (longGap || fresh) {
            fresh = false;
            resync(present);
            return 0;
        }
        int added = 0;
        Set<UUID> now2 = new HashSet<>();
        for (Seen seen : present) {
            now2.add(seen.id());
            if (!inside.contains(seen.id())) {
                add(Entry.enter(now, seen.name(), seen.masked()), maxLines);
                added++;
            }
        }
        inside.clear();
        inside.addAll(now2);
        return added;
    }

    private void add(Entry entry, int maxLines) {
        entries.add(entry);
        while (entries.size() > Math.max(1, maxLines)) {
            entries.remove(0);
        }
    }

    /** Réduit le registre à ce plafond (un réglage abaissé). */
    public void trim(int maxLines) {
        while (entries.size() > Math.max(1, maxLines)) {
            entries.remove(0);
        }
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag line = new CompoundTag();
            line.putString(TAG_KIND, e.kind().name());
            line.putLong(TAG_FROM, e.from());
            line.putLong(TAG_TO, e.to());
            if (!e.name().isEmpty()) {
                line.putString(TAG_NAME, e.name());
            }
            line.putBoolean(TAG_MASKED, e.masked());
            list.add(line);
        }
        tag.put(TAG_ENTRIES, list);
        tag.putBoolean(TAG_ARMED, armed);
        tag.putLong(TAG_DOWN_SINCE, downSince);
        tag.putLong(TAG_LAST_DOWN, lastDown);
        return tag;
    }

    public static RecorderLog load(@Nullable CompoundTag tag) {
        RecorderLog log = new RecorderLog();
        if (tag == null) {
            return log;
        }
        for (Tag raw : tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            Kind kind;
            try {
                kind = Kind.valueOf(line.getString(TAG_KIND));
            } catch (IllegalArgumentException e) {
                continue;
            }
            log.entries.add(new Entry(kind, line.getLong(TAG_FROM), line.getLong(TAG_TO), line.getString(TAG_NAME),
                    line.getBoolean(TAG_MASKED)));
        }
        log.armed = tag.getBoolean(TAG_ARMED);
        log.downSince = tag.contains(TAG_DOWN_SINCE) ? tag.getLong(TAG_DOWN_SINCE) : -1;
        log.lastDown = tag.contains(TAG_LAST_DOWN) ? tag.getLong(TAG_LAST_DOWN) : -1;
        return log;
    }
}
