package dev.oneforallsurvival.townhall;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Ce que l'impôt garde avec le monde (lot M2, tâche 1) : les {@value #KEPT_DAYS} derniers jours clos (taux, seuil,
 * total prélevé, masse des coffres et, pour chaque absent, ce qui a déjà été compté), et les {@value #KEPT_LINES}
 * derniers prélèvements de chaque joueur. Fil du serveur.
 */
public final class TownLevyData extends SavedData {

    public static final int KEPT_DAYS = 30;
    public static final int KEPT_LINES = 30;
    private static final String KEY = "oneforallsurvival_town_levy";

    /** La part d'un absent déjà imposée à minuit : l'assiette (coffre et attente) et ce qui y a été pris. */
    public record Base(long base, long taken) {}

    /** Un prélèvement subi par un joueur. */
    public record Line(long epochMillis, long amount) {}

    /** Un jour clos. {@code taken} : le total entré au trésor à la clôture. */
    public static final class Day {
        private final LocalDate date;
        private final int percent;
        private final long exemption;
        private long taken;
        private long safeMass;
        private final Map<UUID, Base> bases = new HashMap<>();

        private Day(LocalDate date, int percent, long exemption) {
            this.date = date;
            this.percent = percent;
            this.exemption = exemption;
        }

        public LocalDate date() {
            return date;
        }

        public int percent() {
            return percent;
        }

        public long exemption() {
            return exemption;
        }

        public long taken() {
            return taken;
        }

        public long safeMass() {
            return safeMass;
        }

        public Base base(UUID player) {
            return bases.getOrDefault(player, new Base(0L, 0L));
        }
    }

    private final TreeMap<LocalDate, Day> days = new TreeMap<>();
    private final Map<UUID, List<Line>> lines = new LinkedHashMap<>();

    private TownLevyData() {}

    public static TownLevyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TownLevyData::load, TownLevyData::new, KEY);
    }

    /** Ouvre le jour {@code date} (le remplace s'il existe) ; les plus anciens tombent. */
    Day open(LocalDate date, int percent, long exemption) {
        Day day = new Day(date, percent, exemption);
        days.put(date, day);
        while (days.size() > KEPT_DAYS) {
            days.pollFirstEntry();
        }
        setDirty();
        return day;
    }

    void close(Day day, long taken, long safeMass) {
        day.taken = taken;
        day.safeMass = safeMass;
        setDirty();
    }

    void base(Day day, UUID player, long base, long taken) {
        day.bases.put(player, new Base(base, taken));
        setDirty();
    }

    /** Les jours gardés, du plus ancien au plus récent. */
    public List<Day> days() {
        return new ArrayList<>(days.values());
    }

    public Optional<Day> day(LocalDate date) {
        return Optional.ofNullable(days.get(date));
    }

    /** Le dernier jour clos (nombre de jours depuis 1970) ; 0 tant qu'aucun ne l'a été. */
    long lastEpochDay() {
        return days.isEmpty() ? 0L : days.lastKey().toEpochDay();
    }

    void note(UUID player, long epochMillis, long amount) {
        List<Line> mine = lines.computeIfAbsent(player, k -> new ArrayList<>());
        mine.add(new Line(epochMillis, amount));
        while (mine.size() > KEPT_LINES) {
            mine.remove(0);
        }
        setDirty();
    }

    /** Les prélèvements de ce joueur, le plus récent d'abord. */
    public List<Line> lines(UUID player) {
        List<Line> out = new ArrayList<>(lines.getOrDefault(player, List.of()));
        java.util.Collections.reverse(out);
        return out;
    }

    /** Essais seulement : plus aucun jour ni aucune ligne. */
    public void resetForTests() {
        days.clear();
        lines.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag dayList = new ListTag();
        for (Day day : days.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("date", day.date.toEpochDay());
            t.putInt("percent", day.percent);
            t.putLong("exemption", day.exemption);
            t.putLong("taken", day.taken);
            t.putLong("safeMass", day.safeMass);
            ListTag bases = new ListTag();
            day.bases.forEach((player, base) -> {
                CompoundTag b = new CompoundTag();
                b.putUUID("player", player);
                b.putLong("base", base.base());
                b.putLong("taken", base.taken());
                bases.add(b);
            });
            t.put("bases", bases);
            dayList.add(t);
        }
        tag.put("days", dayList);
        ListTag players = new ListTag();
        lines.forEach((player, mine) -> {
            CompoundTag p = new CompoundTag();
            p.putUUID("player", player);
            ListTag list = new ListTag();
            for (Line line : mine) {
                CompoundTag l = new CompoundTag();
                l.putLong("time", line.epochMillis());
                l.putLong("amount", line.amount());
                list.add(l);
            }
            p.put("lines", list);
            players.add(p);
        });
        tag.put("players", players);
        return tag;
    }

    public static TownLevyData load(CompoundTag tag) {
        TownLevyData data = new TownLevyData();
        for (Tag raw : tag.getList("days", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            Day day = new Day(LocalDate.ofEpochDay(t.getLong("date")), t.getInt("percent"), t.getLong("exemption"));
            day.taken = t.getLong("taken");
            day.safeMass = t.getLong("safeMass");
            for (Tag rawBase : t.getList("bases", Tag.TAG_COMPOUND)) {
                CompoundTag b = (CompoundTag) rawBase;
                day.bases.put(b.getUUID("player"), new Base(b.getLong("base"), b.getLong("taken")));
            }
            data.days.put(day.date, day);
        }
        for (Tag raw : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag p = (CompoundTag) raw;
            List<Line> mine = new ArrayList<>();
            for (Tag rawLine : p.getList("lines", Tag.TAG_COMPOUND)) {
                CompoundTag l = (CompoundTag) rawLine;
                mine.add(new Line(l.getLong("time"), l.getLong("amount")));
            }
            data.lines.put(p.getUUID("player"), mine);
        }
        return data;
    }
}
