package dev.oneforallsurvival.police;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

/**
 * Le journal de la police : une ligne par geste réservé réussi (auteur, cible, heure, lieu), lu par l'équipe du serveur
 * ({@code /police journal}). Données du monde, plafonnées ({@code journalMaxLines}) : la ligne la plus ancienne part, et
 * les numéros de ligne ({@code seq}) ne reviennent jamais. Il garde le <b>vrai</b> joueur, même masqué.
 */
public final class PoliceJournal extends SavedData {

    /** Une ligne. {@code toString} masque les identifiants de joueurs. */
    public record Entry(long seq, long time, PoliceAction action, UUID author, String authorName,
            @Nullable UUID target, String targetName, String dimension, int x, int y, int z, String detail) {

        @Override
        public String toString() {
            return "Entry[#" + seq + " " + action + " " + dimension + " " + x + " " + y + " " + z + "]";
        }
    }

    /** Lignes d'une page de {@link #latest}. */
    public static final int PAGE_SIZE = 10;

    static final String KEY = "oneforallsurvival_police_journal";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String LINES = "lines";
    private static final String NEXT_SEQ = "next";

    private final List<Entry> entries = new ArrayList<>();
    private long nextSeq = 1;

    public PoliceJournal() {}

    public static PoliceJournal get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PoliceJournal::load, PoliceJournal::new, KEY);
    }

    // --- Écriture --------------------------------------------------------------------------------------------------

    /**
     * Note un geste du joueur {@code author} (sur {@code target}, s'il y en a un) à l'heure de l'économie, là où se
     * trouve l'auteur. Aucun filtre ici : l'appelant a déjà vérifié que le geste a réussi.
     */
    public static Entry record(ServerPlayer author, @Nullable ServerPlayer target, PoliceAction action, String detail) {
        return record(author, target == null ? null : target.getUUID(),
                target == null ? "" : target.getGameProfile().getName(), action, detail);
    }

    private static Entry record(ServerPlayer author, @Nullable UUID target, String targetName, PoliceAction action,
            String detail) {
        PoliceJournal journal = get(author.server);
        return journal.add(EconomyClock.now(), action, author.getUUID(), author.getGameProfile().getName(), target,
                targetName, author.level().dimension().location().toString(), author.getBlockX(), author.getBlockY(),
                author.getBlockZ(), detail);
    }

    /** Un geste fait par une commande sur une personne peut-être absente ; l'auteur peut être la console. */
    public static Entry record(CommandSourceStack source, UUID target, String targetName, PoliceAction action,
            String detail) {
        ServerPlayer player = source.getPlayer();
        if (player != null) {
            return record(player, target, targetName, action, detail);
        }
        BlockPos at = BlockPos.containing(source.getPosition());
        return get(source.getServer()).add(EconomyClock.now(), action, CriminalRecords.NOBODY, source.getTextName(),
                target, targetName, source.getLevel().dimension().location().toString(), at.getX(), at.getY(), at.getZ(),
                detail);
    }

    public Entry add(long time, PoliceAction action, UUID author, String authorName, @Nullable UUID target,
            String targetName, String dimension, int x, int y, int z, String detail) {
        return add(time, action, author, authorName, target, targetName, dimension, x, y, z, detail,
                PoliceConfig.journalMaxLines());
    }

    public Entry add(long time, PoliceAction action, UUID author, String authorName, @Nullable UUID target,
            String targetName, String dimension, int x, int y, int z, String detail, int max) {
        Entry entry = new Entry(nextSeq++, time, action, author, authorName, target, targetName, dimension, x, y, z,
                detail);
        entries.add(entry);
        while (entries.size() > Math.max(1, max)) {
            entries.remove(0);
        }
        setDirty();
        return entry;
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    public int entryCount() {
        return entries.size();
    }

    /** Toutes les lignes, la plus ancienne d'abord. */
    public List<Entry> all() {
        return List.copyOf(entries);
    }

    /** Nombre de lignes qui concernent cette personne (auteur ou cible), ou toutes si {@code about} est nul. */
    public int count(@Nullable UUID about) {
        return (int) entries.stream().filter(e -> concerns(e, about)).count();
    }

    /**
     * Une page de lignes, la plus récente d'abord ; la page 1 est la première. {@code about} garde les lignes dont cette
     * personne est l'auteur ou la cible.
     */
    public List<Entry> latest(int page, @Nullable UUID about) {
        List<Entry> matching = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (concerns(entries.get(i), about)) {
                matching.add(entries.get(i));
            }
        }
        int from = (Math.max(1, page) - 1) * PAGE_SIZE;
        if (from >= matching.size()) {
            return List.of();
        }
        return List.copyOf(matching.subList(from, Math.min(matching.size(), from + PAGE_SIZE)));
    }

    private static boolean concerns(Entry entry, @Nullable UUID about) {
        return about == null || about.equals(entry.author()) || about.equals(entry.target());
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : entries) {
            CompoundTag line = new CompoundTag();
            line.putLong("s", e.seq);
            line.putLong("t", e.time);
            line.putString("a", e.action.name());
            line.putUUID("u", e.author);
            line.putString("un", e.authorName);
            if (e.target != null) {
                line.putUUID("v", e.target);
            }
            line.putString("vn", e.targetName);
            line.putString("d", e.dimension);
            line.putInt("x", e.x);
            line.putInt("y", e.y);
            line.putInt("z", e.z);
            line.putString("x2", e.detail);
            list.add(line);
        }
        tag.put(LINES, list);
        tag.putLong(NEXT_SEQ, nextSeq);
        return tag;
    }

    public static PoliceJournal load(CompoundTag tag) {
        PoliceJournal journal = new PoliceJournal();
        long highest = 0;
        for (Tag raw : tag.getList(LINES, Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            PoliceAction action = PoliceAction.byName(line.getString("a"));
            if (action == null || !line.hasUUID("u")) {
                LOGGER.warn("Journal de la police : ligne ignorée (action « {} » inconnue ou auteur absent)",
                        line.getString("a"));
                continue;
            }
            long seq = line.getLong("s");
            highest = Math.max(highest, seq);
            journal.entries.add(new Entry(seq, line.getLong("t"), action, line.getUUID("u"), line.getString("un"),
                    line.hasUUID("v") ? line.getUUID("v") : null, line.getString("vn"), line.getString("d"),
                    line.getInt("x"), line.getInt("y"), line.getInt("z"), line.getString("x2")));
        }
        journal.nextSeq = Math.max(Math.max(1, tag.getLong(NEXT_SEQ)), highest + 1);
        return journal;
    }
}
