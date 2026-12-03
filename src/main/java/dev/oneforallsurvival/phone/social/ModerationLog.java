package dev.oneforallsurvival.phone.social;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le journal de modération de la vie sociale du téléphone (lot T5) : une famille par appli (Écho, Ombre, App Store,
 * annonces), {@value #MAX_PER_FAMILY} lignes au plus chacune, les plus anciennes tombent. Données du monde principal,
 * écrites par le jeu avec le reste du monde.
 *
 * <p>Une ligne dit <b>qui</b> (l'auteur réel : c'est le rôle de ce journal, lu par les commandes de l'équipe seulement),
 * <b>quoi</b> ({@link Kind}), <b>sur quoi</b> (un identifiant de publication, de canal, d'appli ou de joueur) et par
 * quel membre de l'équipe. Aucun texte de publication, de message, de note ni d'annonce n'y entre. Rien n'en sort dans
 * un {@code toString} ni dans le journal du serveur. Fil du serveur seulement.
 */
public final class ModerationLog extends SavedData {

    public static final String KEY = "oneforallsurvival_moderation";

    /** Lignes gardées par famille. */
    public static final int MAX_PER_FAMILY = 2_000;

    /** L'appli dont relève la ligne. */
    public enum Family { ECHO, SHADOW, STORE, ADS }

    /** Ce qui s'est passé. Un genre inconnu à la relecture fait ignorer la ligne. */
    public enum Kind {
        POSTED, OFFICIAL_POSTED, DELETED, REMOVED, SUSPENDED, LIFTED,
        BANNED, UNBANNED, CHANNEL_CLOSED, PSEUDO_RELEASED,
        PUBLISHED, PRICE_SET, WITHDRAWN, PURCHASED,
        /** L'équipe a levé l'anonymat d'un pseudo d'Ombre (qui a regardé quoi). */
        UNMASKED,
        /** L'équipe a lu les messages d'un canal d'Ombre avec leurs auteurs réels. */
        CHANNEL_READ
    }

    /**
     * Une ligne du journal.
     *
     * @param at l'instant (millisecondes, {@code EconomyClock.now()}), jamais négatif
     * @param target l'identifiant de ce qui est concerné (publication, canal, appli, annonce, ou joueur)
     * @param author l'auteur réel du texte ou du geste concerné, ou nul
     * @param authorName son nom au moment des faits (borné à {@value #MAX_NAME} caractères), vide s'il n'y en a pas
     * @param staff le membre de l'équipe qui a agi, ou nul (un geste du joueur lui-même)
     */
    public record Line(long at, Family family, Kind kind, UUID target, @Nullable UUID author, String authorName,
            @Nullable UUID staff) {

        public static final int MAX_NAME = 64;

        public Line {
            at = Math.max(0L, at);
            if (family == null || kind == null || target == null) {
                throw new IllegalArgumentException("ligne de modération incomplète");
            }
            authorName = authorName == null ? ""
                    : authorName.length() > MAX_NAME ? authorName.substring(0, MAX_NAME) : authorName;
        }

        /** Ni l'auteur, ni son nom, ni un identifiant : la famille et le genre seulement. */
        @Override
        public String toString() {
            return "Line[" + family + ", " + kind + "]";
        }
    }

    private final Map<Family, Deque<Line>> lines = new EnumMap<>(Family.class);

    public ModerationLog() {
        for (Family f : Family.values()) {
            lines.put(f, new ArrayDeque<>());
        }
    }

    public static ModerationLog get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ModerationLog::load, ModerationLog::new, KEY);
    }

    /** Écrit une ligne ; au plafond de la famille, la plus ancienne tombe. */
    public void add(Line line) {
        Deque<Line> family = lines.get(line.family());
        family.addLast(line);
        while (family.size() > MAX_PER_FAMILY) {
            family.pollFirst();
        }
        setDirty();
    }

    /** Les {@code max} dernières lignes écrites de cette famille, la plus récente d'abord (ordre d'écriture). Copie. */
    public List<Line> recent(Family family, int max) {
        List<Line> out = new ArrayList<>();
        if (max <= 0) {
            return out;
        }
        for (java.util.Iterator<Line> it = lines.get(family).descendingIterator(); it.hasNext() && out.size() < max;) {
            out.add(it.next());
        }
        return out;
    }

    public int size(Family family) {
        return lines.get(family).size();
    }

    @Override
    public String toString() {
        return "ModerationLog[" + lines.values().stream().mapToInt(Deque::size).sum() + " lignes]";
    }

    // ---------------------------------------------------------------------------------------------
    // Disque
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Deque<Line> family : lines.values()) {
            for (Line l : family) {
                CompoundTag t = new CompoundTag();
                t.putLong("at", l.at());
                t.putString("family", l.family().name());
                t.putString("kind", l.kind().name());
                t.putUUID("target", l.target());
                if (l.author() != null) {
                    t.putUUID("author", l.author());
                }
                if (!l.authorName().isEmpty()) {
                    t.putString("authorName", l.authorName());
                }
                if (l.staff() != null) {
                    t.putUUID("staff", l.staff());
                }
                list.add(t);
            }
        }
        tag.put("lines", list);
        return tag;
    }

    /** Relit le journal ; une ligne illisible est ignorée, une famille trop longue est ramenée à son plafond. */
    public static ModerationLog load(CompoundTag tag) {
        ModerationLog log = new ModerationLog();
        if (!tag.contains("lines", Tag.TAG_LIST)) {
            return log;
        }
        ListTag list = tag.getList("lines", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Family family = enumOf(Family.class, t.getString("family"));
            Kind kind = enumOf(Kind.class, t.getString("kind"));
            if (family == null || kind == null || !t.hasUUID("target")) {
                continue;
            }
            Deque<Line> into = log.lines.get(family);
            into.addLast(new Line(t.getLong("at"), family, kind, t.getUUID("target"),
                    t.hasUUID("author") ? t.getUUID("author") : null, t.getString("authorName"),
                    t.hasUUID("staff") ? t.getUUID("staff") : null));
            while (into.size() > MAX_PER_FAMILY) {
                into.pollFirst();
            }
        }
        return log;
    }

    @Nullable
    private static <E extends Enum<E>> E enumOf(Class<E> type, String name) {
        for (E value : type.getEnumConstants()) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        return null;
    }
}
