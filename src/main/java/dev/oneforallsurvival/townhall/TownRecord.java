package dev.oneforallsurvival.townhall;

import dev.oneforallsurvival.economy.EconomyCalendar;
import dev.oneforallsurvival.economy.EconomyConfig;
import dev.oneforallsurvival.economy.EconomyLedger;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Le registre public des décisions de la mairie : chaque geste du maire (ou de l'équipe qui le remplace) qui change une
 * règle commune ou sort de l'argent du trésor y laisse une ligne, que tout le monde lit ({@code /townhall log}).
 * Donnée du monde.
 *
 * <p><b>Aucune ligne ne s'efface</b> : il n'y a aucune méthode publique de retrait ni de réécriture. Une correction de
 * l'équipe est une ligne de plus qui cite le numéro corrigé ({@link #correct}). Les numéros ({@code seq}) croissent
 * strictement et ne sont jamais réutilisés, même après un rechargement ou un débordement. Au-delà de
 * {@code townRecordLines}, les plus anciennes lignes sont <b>d'abord écrites</b> à l'archive
 * ({@link TownRecordArchive}) puis quittent la mémoire : après un arrêt brutal, une ligne peut être à la fois dans
 * l'archive et dans la donnée, jamais dans aucune des deux. Si l'archive ne s'écrit pas, les lignes restent en mémoire.
 */
public final class TownRecord extends SavedData {

    /** Lignes d'une page de {@link #page}. */
    public static final int PAGE_SIZE = 8;

    static final String KEY = "oneforallsurvival_town_record";

    private static final String LINES = "lines";
    private static final String NEXT_SEQ = "next";
    private static final int MAX_FIELD = 64;
    private static final int MAX_NAME = 32;
    /** Le texte d'une annonce, gardé à la place du motif : le plus haut réglage de {@code announcementTextMax}. */
    public static final int MAX_ANNOUNCEMENT = 500;

    /**
     * Une ligne. {@code subject} est le nom d'un {@link RecordSubject} (ou, pour une ligne d'une version plus récente,
     * son nom brut) ; {@code corrects} vaut -1 sauf pour une correction. Les champs libres sont coupés à la construction.
     * {@code toString} ne dit aucun identifiant de joueur.
     */
    public record Entry(long seq, long epochMillis, RecordAuthor author, String subject, String target, String before,
            String after, long amount, @Nullable UUID beneficiary, String beneficiaryName, String reason,
            long corrects) {

        public Entry {
            subject = text(subject, MAX_FIELD);
            target = text(target, MAX_FIELD);
            before = text(before, MAX_FIELD);
            after = text(after, MAX_FIELD);
            beneficiaryName = text(beneficiaryName, MAX_NAME);
            reason = text(reason, RecordSubject.ANNOUNCEMENT.name().equals(subject) ? MAX_ANNOUNCEMENT
                    : EconomyLedger.MAX_REASON);
        }

        @Override
        public String toString() {
            return "Entry[n° " + seq + " " + subject + " " + author + "]";
        }

        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putLong("seq", seq);
            tag.putLong("t", epochMillis);
            if (author.id() != null) {
                tag.putUUID("who", author.id());
            }
            tag.putString("name", author.name());
            tag.putString("kind", author.kind().name());
            tag.putString("subject", subject);
            tag.putString("target", target);
            tag.putString("before", before);
            tag.putString("after", after);
            tag.putLong("sum", amount);
            if (beneficiary != null) {
                tag.putUUID("to", beneficiary);
            }
            tag.putString("toName", beneficiaryName);
            tag.putString("why", reason);
            tag.putLong("fix", corrects);
            return tag;
        }

        static Entry load(CompoundTag tag) {
            RecordAuthor.Kind kind;
            try {
                kind = RecordAuthor.Kind.valueOf(tag.getString("kind"));
            } catch (IllegalArgumentException e) {
                kind = RecordAuthor.Kind.STAFF;
            }
            RecordAuthor author = new RecordAuthor(tag.hasUUID("who") ? tag.getUUID("who") : null,
                    tag.getString("name"), kind);
            return new Entry(tag.getLong("seq"), tag.getLong("t"), author, tag.getString("subject"),
                    tag.getString("target"), tag.getString("before"), tag.getString("after"), tag.getLong("sum"),
                    tag.hasUUID("to") ? tag.getUUID("to") : null, tag.getString("toName"), tag.getString("why"),
                    tag.contains("fix") ? tag.getLong("fix") : -1L);
        }
    }

    private static String text(@Nullable String raw, int max) {
        String value = raw == null ? "" : raw;
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** Du plus ancien au plus récent. */
    private final List<Entry> entries = new ArrayList<>();
    private long nextSeq = 1L;
    /** 0 : la valeur de la configuration, lue à chaque écriture. */
    private final int fixedMaxLines;
    @Nullable
    private TownRecordArchive archive;

    public TownRecord() {
        this(0, null);
    }

    private TownRecord(int fixedMaxLines, @Nullable TownRecordArchive archive) {
        this.fixedMaxLines = fixedMaxLines;
        this.archive = archive;
    }

    /** Le registre du serveur. */
    public static TownRecord get(MinecraftServer server) {
        TownRecord record = server.overworld().getDataStorage().computeIfAbsent(TownRecord::load, TownRecord::new, KEY);
        if (record.archive == null) {
            record.archive = TownRecordArchive.forServer(server);
        }
        return record;
    }

    /** Un registre à part, rattaché à aucun monde ni à aucune archive (essais). */
    public static TownRecord detached() {
        return new TownRecord();
    }

    /** Un registre à part, au plafond et à l'archive donnés (essais). */
    public static TownRecord detached(int maxLines, @Nullable TownRecordArchive archive) {
        return new TownRecord(maxLines, archive);
    }

    // --- Écriture --------------------------------------------------------------------------------------------------

    /**
     * Ajoute une ligne. {@code target}, {@code before} et {@code after} sont du texte déjà prêt (≤ 64), {@code amount}
     * des cuivres (0 sans objet), {@code reason} le motif du geste (vide : « sans motif »).
     */
    public Entry add(RecordAuthor author, RecordSubject subject, String target, String before, String after,
            long amount, @Nullable UUID beneficiary, String beneficiaryName, String reason, long now) {
        return append(author, subject.name(), target, before, after, amount, beneficiary, beneficiaryName, reason, -1L,
                now);
    }

    /**
     * Une correction de l'équipe : une ligne de plus, qui cite la ligne {@code seq} (elle reste, intacte).
     *
     * @throws IllegalArgumentException si {@code seq} n'est pas une ligne gardée par ce registre
     */
    public Entry correct(RecordAuthor staff, long seq, String reason, long now) {
        if (bySeq(seq).isEmpty()) {
            throw new IllegalArgumentException("Aucune ligne n° " + seq + " au registre");
        }
        return append(staff, RecordSubject.CORRECTION.name(), "n° " + seq, "", "", 0L, null, "", reason, seq, now);
    }

    private Entry append(RecordAuthor author, String subject, String target, String before, String after, long amount,
            @Nullable UUID beneficiary, String beneficiaryName, String reason, long corrects, long now) {
        Entry entry = new Entry(nextSeq++, now, author, subject, target, before, after, amount, beneficiary,
                beneficiaryName, reason, corrects);
        entries.add(entry);
        overflow();
        setDirty();
        return entry;
    }

    /** Passe à l'archive les lignes au-delà du plafond ; elles ne quittent la mémoire qu'une fois écrites. */
    private void overflow() {
        int max = Math.max(1, fixedMaxLines > 0 ? fixedMaxLines : EconomyConfig.townRecordLines());
        int excess = entries.size() - max;
        if (excess <= 0 || archive == null) {
            return;
        }
        List<Entry> oldest = entries.subList(0, excess);
        ZoneId zone = EconomyCalendar.configuredZone();
        List<String> lines = new ArrayList<>(excess);
        for (Entry e : oldest) {
            lines.add(RecordText.line(e, zone));
        }
        if (archive.append(lines)) {
            oldest.clear();
        }
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    public int size() {
        return entries.size();
    }

    /** Le numéro de la dernière ligne écrite (0 si aucune ne l'a jamais été), même passée à l'archive. */
    public long lastSeq() {
        return nextSeq - 1L;
    }

    public Optional<Entry> bySeq(long seq) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry e = entries.get(i);
            if (e.seq() == seq) {
                return Optional.of(e);
            }
            if (e.seq() < seq) {
                break;
            }
        }
        return Optional.empty();
    }

    /** Le nombre de pages (au moins une, même vide). */
    public int pageCount() {
        return Math.max(1, (entries.size() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    /** Une page, la plus récente d'abord ; la page 0 est la plus récente, vide au-delà de la dernière. */
    public List<Entry> page(int page) {
        if (page < 0) {
            return List.of();
        }
        long skip = (long) page * PAGE_SIZE;
        if (skip >= entries.size()) {
            return List.of();
        }
        List<Entry> out = new ArrayList<>(PAGE_SIZE);
        for (int i = entries.size() - 1 - (int) skip; i >= 0 && out.size() < PAGE_SIZE; i--) {
            out.add(entries.get(i));
        }
        return out;
    }

    /** Les {@code n} dernières lignes, la plus récente d'abord. */
    public List<Entry> latest(int n) {
        List<Entry> out = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0 && out.size() < n; i--) {
            out.add(entries.get(i));
        }
        return out;
    }

    /** Les cuivres dépensés au trésor ce jour-là (fuseau réglé) par cet auteur, d'après ses lignes {@code TREASURY_SPEND}. */
    public long spentToday(UUID author, long now) {
        return spentToday(author, now, EconomyCalendar.configuredZone());
    }

    public long spentToday(UUID author, long now, ZoneId zone) {
        long day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay();
        long total = 0L;
        for (Entry e : entries) {
            if (e.subject().equals(RecordSubject.TREASURY_SPEND.name()) && author.equals(e.author().id())
                    && Instant.ofEpochMilli(e.epochMillis()).atZone(zone).toLocalDate().toEpochDay() == day) {
                total = Long.MAX_VALUE - total < e.amount() ? Long.MAX_VALUE : total + e.amount();
            }
        }
        return total;
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            list.add(e.save());
        }
        tag.put(LINES, list);
        tag.putLong(NEXT_SEQ, nextSeq);
        return tag;
    }

    public static TownRecord load(CompoundTag tag) {
        TownRecord record = new TownRecord();
        long highest = 0L;
        for (Tag raw : tag.getList(LINES, Tag.TAG_COMPOUND)) {
            Entry entry = Entry.load((CompoundTag) raw);
            record.entries.add(entry);
            highest = Math.max(highest, entry.seq());
        }
        record.nextSeq = Math.max(Math.max(1L, tag.getLong(NEXT_SEQ)), highest + 1L);
        return record;
    }
}
