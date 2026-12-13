package dev.oneforallsurvival.police;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.identity.NameVisibility;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

/**
 * Le casier : pour chaque personne, les lignes que les gestes de la police y ont laissées (une ligne par geste sur elle,
 * une par objet confisqué) et les notes qu'un policier y écrit. Plafonné par personne ({@code recordMaxLinesPerPlayer}) :
 * la ligne la plus ancienne part. Tient aussi le compteur des numéros d'affaire ({@code AAAA-NNNN}), qui repart à 1 chaque
 * année. Le registre ne fait aucune règle d'accès : l'appelant a déjà vérifié le rôle.
 */
public final class CriminalRecords extends SavedData {

    /** Une ligne du casier. */
    public record Line(long seq, long time, PoliceAction action, UUID author, String authorName, String text) {

        @Override
        public String toString() {
            return "Line[#" + seq + " " + action + "]";
        }
    }

    static final String KEY = "oneforallsurvival_criminal_records";
    /** L'auteur d'une ligne écrite sous cagoule : ni identifiant ni nom (le journal de l'équipe garde le vrai). */
    static final UUID NOBODY = new UUID(0L, 0L);
    private static final Logger LOGGER = LogUtils.getLogger();

    private final Map<UUID, List<Line>> records = new LinkedHashMap<>();
    /** Le dernier nom connu de chaque personne qui a un casier : il se lit absente, même oubliée du cache des profils. */
    private final Map<UUID, String> names = new LinkedHashMap<>();
    private final Map<Integer, Integer> caseCounters = new TreeMap<>();
    private long nextSeq = 1;

    public CriminalRecords() {}

    public static CriminalRecords get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CriminalRecords::load, CriminalRecords::new, KEY);
    }

    // --- Écriture --------------------------------------------------------------------------------------------------

    /**
     * La ligne d'un geste sur une personne présente. Faux, sans rien écrire, si elle cache son nom (cagoule) au moment du
     * geste : le mod ne désigne pas un masqué (règle du lot P1, question 4).
     */
    public static boolean noteAbout(ServerPlayer target, PoliceAction action, ServerPlayer author, String text) {
        if (NameVisibility.hidesName(target)) {
            return false;
        }
        CriminalRecords records = get(target.server);
        records.remember(target.getUUID(), target.getGameProfile().getName());
        records.add(target.getUUID(), draft(author, action, text));
        return true;
    }

    /**
     * Une ligne sur une personne peut-être absente (un mandat), signée de {@code author} s'il est un joueur, de l'équipe
     * sinon.
     */
    public void note(UUID person, String name, PoliceAction action, @javax.annotation.Nullable ServerPlayer author,
            String text) {
        remember(person, name);
        add(person, author == null ? new Line(0L, EconomyClock.now(), action, NOBODY, "", text)
                : draft(author, action, text));
    }

    /** La ligne que {@code author} écrit à l'heure de l'économie, sans son nom s'il le cache. */
    static Line draft(ServerPlayer author, PoliceAction action, String text) {
        boolean masked = NameVisibility.hidesName(author);
        return new Line(0L, EconomyClock.now(), action, masked ? NOBODY : author.getUUID(),
                masked ? "" : author.getGameProfile().getName(), text);
    }

    /** Retient le nom de cette personne, pour la retrouver par {@link #find}. */
    public void remember(UUID person, String name) {
        if (!name.equals(names.put(person, name))) {
            setDirty();
        }
    }

    /** La personne de ce nom qui a un casier (sans égard à la casse), avec le nom retenu. */
    public Optional<GameProfile> find(String name) {
        for (Map.Entry<UUID, String> one : names.entrySet()) {
            if (one.getValue().equalsIgnoreCase(name) && records.containsKey(one.getKey())) {
                return Optional.of(new GameProfile(one.getKey(), one.getValue()));
            }
        }
        return Optional.empty();
    }

    /**
     * Ajoute une ligne au casier de {@code person} ; son numéro est donné ici (celui de {@code draft} est ignoré) et ne
     * revient jamais. Rend la ligne gardée.
     */
    public Line add(UUID person, Line draft) {
        return add(person, draft, PoliceConfig.recordMaxLinesPerPlayer());
    }

    public Line add(UUID person, Line draft, int max) {
        Line line = new Line(nextSeq++, draft.time(), draft.action(), draft.author(), draft.authorName(), draft.text());
        List<Line> own = records.computeIfAbsent(person, k -> new ArrayList<>());
        own.add(line);
        while (own.size() > Math.max(1, max)) {
            own.remove(0);
        }
        setDirty();
        return line;
    }

    /** Efface la ligne de ce numéro du casier de cette personne ; faux si elle n'y est pas. */
    public boolean erase(UUID person, long seq) {
        List<Line> own = records.get(person);
        if (own == null || !own.removeIf(l -> l.seq() == seq)) {
            return false;
        }
        if (own.isEmpty()) {
            records.remove(person);
        }
        setDirty();
        return true;
    }

    /** Le numéro d'affaire suivant de cette année : {@code 2026-0001}, {@code 2026-0002}, puis {@code 2027-0001}. */
    public String nextCaseNumber(int year) {
        int n = caseCounters.merge(year, 1, Integer::sum);
        setDirty();
        return String.format(Locale.ROOT, "%d-%04d", year, n);
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Les lignes de cette personne, la plus ancienne d'abord (vide si elle n'a pas de casier). */
    public List<Line> lines(UUID person) {
        List<Line> own = records.get(person);
        return own == null ? List.of() : List.copyOf(own);
    }

    // --- Sauvegarde ------------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag people = new ListTag();
        for (Map.Entry<UUID, List<Line>> person : records.entrySet()) {
            CompoundTag one = new CompoundTag();
            one.putUUID("id", person.getKey());
            one.putString("name", names.getOrDefault(person.getKey(), ""));
            ListTag lines = new ListTag();
            for (Line l : person.getValue()) {
                CompoundTag line = new CompoundTag();
                line.putLong("s", l.seq);
                line.putLong("t", l.time);
                line.putString("a", l.action.name());
                line.putUUID("u", l.author);
                line.putString("un", l.authorName);
                line.putString("x", l.text);
                lines.add(line);
            }
            one.put("lines", lines);
            people.add(one);
        }
        tag.put("people", people);
        ListTag years = new ListTag();
        for (Map.Entry<Integer, Integer> year : caseCounters.entrySet()) {
            CompoundTag one = new CompoundTag();
            one.putInt("y", year.getKey());
            one.putInt("n", year.getValue());
            years.add(one);
        }
        tag.put("cases", years);
        tag.putLong("next", nextSeq);
        return tag;
    }

    public static CriminalRecords load(CompoundTag tag) {
        CriminalRecords out = new CriminalRecords();
        long highest = 0;
        for (Tag rawPerson : tag.getList("people", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) rawPerson;
            if (!one.hasUUID("id")) {
                continue;
            }
            List<Line> own = new ArrayList<>();
            for (Tag rawLine : one.getList("lines", Tag.TAG_COMPOUND)) {
                CompoundTag line = (CompoundTag) rawLine;
                PoliceAction action = PoliceAction.byName(line.getString("a"));
                if (action == null || !line.hasUUID("u")) {
                    LOGGER.warn("Casier : ligne ignorée (action « {} » inconnue ou auteur absent)",
                            line.getString("a"));
                    continue;
                }
                highest = Math.max(highest, line.getLong("s"));
                own.add(new Line(line.getLong("s"), line.getLong("t"), action, line.getUUID("u"),
                        line.getString("un"), line.getString("x")));
            }
            if (!own.isEmpty()) {
                out.records.put(one.getUUID("id"), own);
                if (!one.getString("name").isEmpty()) {
                    out.names.put(one.getUUID("id"), one.getString("name"));
                }
            }
        }
        for (Tag rawYear : tag.getList("cases", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) rawYear;
            out.caseCounters.put(one.getInt("y"), Math.max(0, one.getInt("n")));
        }
        out.nextSeq = Math.max(Math.max(1, tag.getLong("next")), highest + 1);
        return out;
    }
}
