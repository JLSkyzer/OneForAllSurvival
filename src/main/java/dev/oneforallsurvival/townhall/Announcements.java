package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les annonces de la mairie (lot M1, tâche 4), gardées avec le monde : les {@value #MAX_KEPT} dernières, qui les a déjà
 * vues, et les deux freins. Une annonce du maire (ou de l'équipe) compte au plafond du jour
 * ({@code mayorAnnouncementsPerDay}) ; une annonce automatique n'y compte pas et a son propre frein
 * ({@code autoAnnouncementsPerHour}).
 *
 * <p>Une annonce est montrée à la connexion pendant {@code announcementLoginHours}. Passé ce délai elle est
 * <b>close</b> : ses « vues » s'oublient et elle ne sera plus jamais montrée à la connexion, même si l'horloge recule.
 * Le texte d'une annonce du maire reste au registre public ({@link TownRecord}). Fil du serveur.
 */
public final class Announcements extends SavedData {

    /** Annonces gardées au plus. */
    public static final int MAX_KEPT = 100;

    private static final String KEY = "oneforallsurvival_town_announcements";
    private static final long HOUR = 3_600_000L;

    /** Une annonce : {@code seq} est son numéro d'annonce (pas celui du registre). */
    public record Announcement(long seq, long epochMillis, RecordAuthor author, boolean automatic, String title,
            String text) {}

    /** Les issues d'une annonce écrite à la main ; {@code NO_SEPARATOR} vient de la commande. */
    public enum Outcome { PUBLISHED, NOT_ALLOWED, EMPTY, TOO_LONG, NO_SEPARATOR, DAILY_LIMIT }

    /** @param announcement l'annonce née, nulle à un refus */
    public record Published(Outcome outcome, @Nullable Announcement announcement) {}

    private static final class Kept {
        final Announcement announcement;
        final Set<UUID> seen = new HashSet<>();
        boolean closed;

        Kept(Announcement announcement) {
            this.announcement = announcement;
        }
    }

    /** De la plus ancienne à la plus récente. */
    private final List<Kept> kept = new ArrayList<>();
    /** Les instants des annonces automatiques de la dernière heure. */
    private final List<Long> autoTimes = new ArrayList<>();
    private long nextSeq = 1L;
    private long manualDay = Long.MIN_VALUE;
    private int manualCount;

    private Announcements() {}

    public static Announcements get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(Announcements::load, Announcements::new, KEY);
    }

    /** Des annonces à part, détachées du monde (essais). */
    public static Announcements detached() {
        return new Announcements();
    }

    // --- Publier ---------------------------------------------------------------------------------------------------

    /**
     * Une annonce du maire ou de l'équipe. Le droit se contrôle avant l'appel ({@code PowerCommands.mayGovern}) ; ici
     * sont refusés le système, un titre ou un texte vide ou trop long (jamais coupé) et le plafond du jour. Un refus
     * n'écrit ni ne compte rien.
     */
    public Published publish(RecordAuthor author, String rawTitle, String rawText, long now) {
        if (author.kind() == RecordAuthor.Kind.SYSTEM) {
            return new Published(Outcome.NOT_ALLOWED, null);
        }
        Optional<String> title = AnnouncementRules.cleanTitle(rawTitle, EconomyConfig.announcementTitleMax());
        Optional<String> text = AnnouncementRules.cleanText(rawText, EconomyConfig.announcementTextMax());
        if (title.isEmpty() || text.isEmpty()) {
            return new Published(Outcome.TOO_LONG, null);
        }
        if (title.get().isEmpty() || text.get().isEmpty()) {
            return new Published(Outcome.EMPTY, null);
        }
        if (manualToday(now) >= EconomyConfig.mayorAnnouncementsPerDay()) {
            return new Published(Outcome.DAILY_LIMIT, null);
        }
        long day = AnnouncementRules.dayOf(now, EconomyCalendar.configuredZone());
        manualCount = manualToday(now) + 1;
        manualDay = day;
        return new Published(Outcome.PUBLISHED, add(author, false, title.get(), text.get(), now));
    }

    /** Les annonces écrites à la main le jour de {@code now} (maire et équipe ensemble). */
    public int manualToday(long now) {
        return AnnouncementRules.dayOf(now, EconomyCalendar.configuredZone()) == manualDay ? manualCount : 0;
    }

    /**
     * Une annonce composée par la mairie (textes coupés au besoin) ; vide au-delà de
     * {@code autoAnnouncementsPerHour} sur l'heure écoulée.
     */
    public Optional<Announcement> automatic(String title, String text, long now) {
        autoTimes.removeIf(t -> Math.abs(now - t) >= HOUR);
        if (autoTimes.size() >= EconomyConfig.autoAnnouncementsPerHour()) {
            return Optional.empty();
        }
        autoTimes.add(now);
        return Optional.of(add(RecordAuthor.system(), true,
                AnnouncementRules.shorten(title, EconomyConfig.announcementTitleMax()),
                AnnouncementRules.shorten(text, EconomyConfig.announcementTextMax()), now));
    }

    private Announcement add(RecordAuthor author, boolean automatic, String title, String text, long now) {
        closeExpired(now);
        Announcement a = new Announcement(nextSeq++, now, author, automatic, title, text);
        kept.add(new Kept(a));
        while (kept.size() > MAX_KEPT) {
            kept.remove(0);
        }
        setDirty();
        return a;
    }

    // --- Connexion -------------------------------------------------------------------------------------------------

    private void closeExpired(long now) {
        long window = EconomyConfig.announcementLoginHours() * HOUR;
        for (Kept k : kept) {
            if (!k.closed && now - k.announcement.epochMillis() >= window) {
                k.closed = true;
                k.seen.clear();
                setDirty();
            }
        }
    }

    /** Les annonces encore ouvertes que ce joueur n'a pas vues, la plus ancienne d'abord. */
    public List<Announcement> dueAtLogin(UUID player, long now) {
        closeExpired(now);
        List<Announcement> due = new ArrayList<>();
        for (Kept k : kept) {
            if (!k.closed && !k.seen.contains(player)) {
                due.add(k.announcement);
            }
        }
        return due;
    }

    /** Ce joueur a vu l'annonce {@code seq} ; sans effet si elle est close ou n'est plus gardée. */
    public void markSeen(UUID player, long seq) {
        for (Kept k : kept) {
            if (k.announcement.seq() == seq && !k.closed && k.seen.add(player)) {
                setDirty();
            }
        }
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    public Optional<Announcement> latest() {
        return kept.isEmpty() ? Optional.empty() : Optional.of(kept.get(kept.size() - 1).announcement);
    }

    /** Les {@code n} dernières, la plus récente d'abord. */
    public List<Announcement> recent(int n) {
        List<Announcement> out = new ArrayList<>();
        for (int i = kept.size() - 1; i >= 0 && out.size() < n; i--) {
            out.add(kept.get(i).announcement);
        }
        return out;
    }

    /** Essais seulement : le frein des annonces automatiques remis à zéro, les annonces gardées. */
    public void resetAutoBrakeForTests() {
        autoTimes.clear();
        setDirty();
    }

    /** Essais seulement : plus aucune annonce, les deux freins remis à zéro. */
    public void resetForTests() {
        kept.clear();
        autoTimes.clear();
        manualDay = Long.MIN_VALUE;
        manualCount = 0;
        setDirty();
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Kept k : kept) {
            Announcement a = k.announcement;
            CompoundTag one = new CompoundTag();
            one.putLong("seq", a.seq());
            one.putLong("t", a.epochMillis());
            if (a.author().id() != null) {
                one.putUUID("who", a.author().id());
            }
            one.putString("name", a.author().name());
            one.putString("kind", a.author().kind().name());
            one.putBoolean("auto", a.automatic());
            one.putString("title", a.title());
            one.putString("text", a.text());
            one.putBoolean("closed", k.closed);
            ListTag seen = new ListTag();
            for (UUID id : k.seen) {
                seen.add(NbtUtils.createUUID(id));
            }
            one.put("seen", seen);
            list.add(one);
        }
        tag.put("items", list);
        tag.putLong("next", nextSeq);
        tag.putLongArray("auto", autoTimes.stream().mapToLong(Long::longValue).toArray());
        tag.putLong("day", manualDay);
        tag.putInt("count", manualCount);
        return tag;
    }

    public static Announcements load(CompoundTag tag) {
        Announcements out = new Announcements();
        long highest = 0L;
        for (Tag raw : tag.getList("items", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) raw;
            RecordAuthor.Kind kind;
            try {
                kind = RecordAuthor.Kind.valueOf(one.getString("kind"));
            } catch (IllegalArgumentException e) {
                kind = RecordAuthor.Kind.STAFF;
            }
            RecordAuthor author = new RecordAuthor(one.hasUUID("who") ? one.getUUID("who") : null,
                    one.getString("name"), kind);
            Kept k = new Kept(new Announcement(one.getLong("seq"), one.getLong("t"), author, one.getBoolean("auto"),
                    one.getString("title"), one.getString("text")));
            k.closed = one.getBoolean("closed");
            for (Tag id : one.getList("seen", Tag.TAG_INT_ARRAY)) {
                k.seen.add(NbtUtils.loadUUID(id));
            }
            out.kept.add(k);
            highest = Math.max(highest, k.announcement.seq());
        }
        for (long t : tag.getLongArray("auto")) {
            out.autoTimes.add(t);
        }
        out.nextSeq = Math.max(Math.max(1L, tag.getLong("next")), highest + 1L);
        out.manualDay = tag.contains("day") ? tag.getLong("day") : Long.MIN_VALUE;
        out.manualCount = tag.getInt("count");
        return out;
    }
}
