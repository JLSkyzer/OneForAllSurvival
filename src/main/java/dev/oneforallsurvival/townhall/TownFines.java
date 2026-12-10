package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

/**
 * Le barème des amendes (lot M2, feature 105). La liste des motifs est celle de la config ({@code fineMotifs},
 * « identifiant;libellé;montant ») ; le maire n'en règle que les montants, de 0 à {@code fineMaxAmount}, au lendemain
 * ({@link TownDay}). Tant qu'un montant n'a pas été fixé, celui de la config vaut. Un motif retiré de la config
 * disparaît du barème ; son montant fixé est gardé s'il revient. Fil du serveur.
 */
public final class TownFines extends SavedData {

    private static final String KEY = "oneforallsurvival_town_fines";
    private static final String LIST = "fines";
    /** Motifs au plus : ce que l'écran du bureau sait montrer. */
    public static final int MAX_MOTIFS = 32;
    private static final int MAX_LABEL = 48;
    /** Montants gardés au plus (motifs retirés de la config compris). */
    private static final int MAX_KEPT = 256;
    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Set<String> WARNED = new HashSet<>();

    /**
     * @param id l'identifiant stable du motif
     * @param label son libellé
     * @param amount le montant en vigueur, en cuivres
     * @param next le montant du lendemain, vide si rien n'attend
     */
    public record Motif(String id, String label, long amount, OptionalLong next) {}

    private record Entry(String id, String label, long start) {}

    private final Map<String, Long> current = new HashMap<>();
    private final Map<String, Long> next = new HashMap<>();
    private final Supplier<List<? extends String>> config;
    private final LongSupplier max;

    private TownFines(Supplier<List<? extends String>> config, LongSupplier max) {
        this.config = config;
        this.max = max;
    }

    private static TownFines fromConfig() {
        return new TownFines(EconomyConfig::fineMotifs, EconomyConfig::fineMaxAmount);
    }

    public static TownFines get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(tag -> fromConfig().read(tag), TownFines::fromConfig, KEY);
    }

    /** Un barème neuf, détaché du monde (essais). */
    public static TownFines detached() {
        return fromConfig();
    }

    /** Un barème détaché sur ces entrées de config et cette borne (essais). */
    static TownFines detached(Supplier<List<? extends String>> config, long max) {
        return new TownFines(config, () -> max);
    }

    private long bounded(long amount) {
        return Math.max(0L, Math.min(amount, max.getAsLong()));
    }

    /** Les motifs lisibles de la config, dans son ordre ; une entrée mal écrite ou en double est ignorée. */
    private List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String raw : config.get()) {
            Entry entry = parse(raw);
            if (entry == null || !seen.add(entry.id())) {
                if (WARNED.add(raw)) {
                    LOGGER.warn("Mairie : motif d'amende ignore (« identifiant;libelle;montant », identifiant "
                            + "unique en minuscules, chiffres et _) : {}", raw);
                }
                continue;
            }
            if (out.size() < MAX_MOTIFS) {
                out.add(entry);
            }
        }
        return out;
    }

    private static Entry parse(String raw) {
        String[] parts = raw == null ? new String[0] : raw.split(";", -1);
        if (parts.length != 3) {
            return null;
        }
        String id = parts[0].strip();
        String label = TownHall.clean(parts[1]);
        if (!ID.matcher(id).matches() || label.isEmpty() || label.length() > MAX_LABEL) {
            return null;
        }
        try {
            long amount = Long.parseLong(parts[2].strip());
            return amount < 0L ? null : new Entry(id, label, amount);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Motif motif(Entry entry) {
        long amount = bounded(current.getOrDefault(entry.id(), entry.start()));
        Long tomorrow = next.get(entry.id());
        return new Motif(entry.id(), entry.label(), amount,
                tomorrow == null ? OptionalLong.empty() : OptionalLong.of(bounded(tomorrow)));
    }

    /** Le barème, dans l'ordre de la config. */
    public List<Motif> motifs() {
        return entries().stream().map(this::motif).toList();
    }

    public Optional<Motif> motif(String id) {
        return entries().stream().filter(e -> e.id().equals(id)).findFirst().map(this::motif);
    }

    /** Le montant en vigueur de ce motif, vide s'il n'est pas au barème. */
    public OptionalLong amount(String id) {
        Optional<Motif> motif = motif(id);
        return motif.isPresent() ? OptionalLong.of(motif.get().amount()) : OptionalLong.empty();
    }

    /** Fixe le montant du lendemain (borné) ; faux, et rien ne change, si le motif n'est pas au barème. */
    public boolean setNext(String id, long amount) {
        if (motif(id).isEmpty()) {
            return false;
        }
        next.put(id, bounded(amount));
        setDirty();
        return true;
    }

    /** Fait entrer les montants du lendemain ; vrai si un montant en vigueur a changé. */
    public boolean applyNext() {
        if (next.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (Map.Entry<String, Long> wanted : next.entrySet()) {
            long before = amount(wanted.getKey()).orElse(-1L);
            current.put(wanted.getKey(), bounded(wanted.getValue()));
            changed |= before >= 0L && before != amount(wanted.getKey()).orElse(-1L);
        }
        next.clear();
        setDirty();
        return changed;
    }

    /** Essais seulement : plus rien de fixé, la config vaut de nouveau. */
    public void resetForTests() {
        current.clear();
        next.clear();
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        Set<String> ids = new HashSet<>(current.keySet());
        ids.addAll(next.keySet());
        ListTag list = new ListTag();
        for (String id : ids.stream().sorted().limit(MAX_KEPT).toList()) {
            CompoundTag one = new CompoundTag();
            one.putString("id", id);
            if (current.containsKey(id)) {
                one.putLong("now", current.get(id));
            }
            if (next.containsKey(id)) {
                one.putLong("next", next.get(id));
            }
            list.add(one);
        }
        tag.put(LIST, list);
        return tag;
    }

    /** Relit un barème détaché sur ces entrées de config (essais). */
    static TownFines load(CompoundTag tag, Supplier<List<? extends String>> config, long max) {
        return detached(config, max).read(tag);
    }

    private TownFines read(CompoundTag tag) {
        ListTag list = tag.getList(LIST, Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), MAX_KEPT); i++) {
            CompoundTag one = list.getCompound(i);
            String id = one.getString("id");
            if (!ID.matcher(id).matches()) {
                continue;
            }
            if (one.contains("now", Tag.TAG_LONG)) {
                current.put(id, bounded(one.getLong("now")));
            }
            if (one.contains("next", Tag.TAG_LONG)) {
                next.put(id, bounded(one.getLong("next")));
            }
        }
        return this;
    }
}
