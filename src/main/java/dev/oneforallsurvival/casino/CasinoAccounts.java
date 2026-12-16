package dev.oneforallsurvival.casino;

import dev.oneforallsurvival.economy.Coin;
import dev.oneforallsurvival.economy.CoinMath;
import dev.oneforallsurvival.economy.CoinStore;
import dev.oneforallsurvival.economy.SafeAccounts;
import dev.oneforallsurvival.economy.stall.CommerceMath;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Les casinos du serveur (cahier du casino, features 110, 117 et 121) : pour chacun son nom, les pièces de son coffre,
 * l'emplacement du bloc, ses gérants (statut casino), son registre, ses totaux de jetons et l'état de son alerte de
 * trésorerie. Le contenu est gardé par le serveur (données du monde principal) : il survit à une zone déchargée, à un
 * bloc cassé et à l'absence des gérants. Ne se touche que depuis le fil du serveur.
 *
 * <p>Le casino ne crée ni ne détruit jamais de pièces : tout ce qui entre dans le coffre a quitté un joueur, tout ce
 * qui en sort lui est donné. Rien n'entre donc au registre global de l'économie.
 */
public final class CasinoAccounts extends SavedData {

    public static final String KEY = "oneforallsurvival_casinos";
    public static final int MIN_NAME = 3;
    public static final int MAX_NAME = 24;
    /** Avis gardés par joueur absent : au-delà, les plus anciens tombent. */
    public static final int MAX_NOTICES = 20;

    public enum Created { OK, EXISTS, BAD_NAME }

    public sealed interface AddManager permits AddManager.Ok, AddManager.Already, AddManager.Elsewhere, AddManager.NoCasino {
        record Ok() implements AddManager {}
        record Already() implements AddManager {}
        record Elsewhere(String casino) implements AddManager {}
        record NoCasino() implements AddManager {}
    }

    static final class Casino {
        String name;
        final long[] coins = new long[Coin.values().length];
        @Nullable
        GlobalPos pos;
        final Set<UUID> managers = new HashSet<>();
        CasinoLedger ledger = new CasinoLedger();
        long sold;
        long redeemed;
        long staked;
        long paid;
        long rounds;
        AlertState alert = new AlertState();

        Casino(String name) {
            this.name = name;
        }
    }

    private final Map<String, Casino> casinos = new TreeMap<>();
    private final Map<UUID, List<String>> notices = new HashMap<>();

    CasinoAccounts() {}

    public static CasinoAccounts get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(CasinoAccounts::load, CasinoAccounts::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Noms
    // ---------------------------------------------------------------------------------------------

    static String key(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    /** Un nom valable : 3 à 24 caractères, sans caractère de contrôle, sans « § », sans blancs aux bords. */
    public static boolean validName(@Nullable String name) {
        if (name == null || !name.equals(name.strip())) {
            return false;
        }
        int length = name.codePointCount(0, name.length());
        return length >= MIN_NAME && length <= MAX_NAME
                && name.chars().noneMatch(c -> Character.isISOControl(c) || c == 0xA7 || c == '\n');
    }

    public Created create(String name) {
        if (!validName(name)) {
            return Created.BAD_NAME;
        }
        if (casinos.containsKey(key(name))) {
            return Created.EXISTS;
        }
        casinos.put(key(name), new Casino(name));
        setDirty();
        return Created.OK;
    }

    public boolean exists(String name) {
        return name != null && casinos.containsKey(key(name));
    }

    /** Le nom d'affichage, tel qu'il a été créé. */
    public Optional<String> displayName(@Nullable String name) {
        Casino casino = name == null ? null : casinos.get(key(name));
        return casino == null ? Optional.empty() : Optional.of(casino.name);
    }

    /** Les noms des casinos, dans l'ordre. */
    public List<String> names() {
        List<String> out = new ArrayList<>();
        for (Casino casino : casinos.values()) {
            out.add(casino.name);
        }
        return out;
    }

    private Casino need(String name) {
        Casino casino = casinos.get(key(name));
        if (casino == null) {
            throw new IllegalArgumentException("casino inconnu : " + name);
        }
        return casino;
    }

    // ---------------------------------------------------------------------------------------------
    // Pièces du coffre
    // ---------------------------------------------------------------------------------------------

    public long count(String name, Coin coin) {
        return need(name).coins[coin.ordinal()];
    }

    public long room(String name, Coin coin) {
        return Math.max(0L, CoinStore.MAX_PER_COIN - count(name, coin));
    }

    public void add(String name, Coin coin, long count) {
        if (count < 0L || count > room(name, coin)) {
            throw new IllegalArgumentException("ajout de " + count + " " + coin + " (place : " + room(name, coin) + ")");
        }
        if (count > 0L) {
            need(name).coins[coin.ordinal()] += count;
            setDirty();
        }
    }

    public boolean remove(String name, Coin coin, long count) {
        Casino casino = need(name);
        if (count < 0L || casino.coins[coin.ordinal()] < count) {
            return false;
        }
        if (count > 0L) {
            casino.coins[coin.ordinal()] -= count;
            setDirty();
        }
        return true;
    }

    public EnumMap<Coin, Long> balance(String name) {
        Casino casino = need(name);
        EnumMap<Coin, Long> out = new EnumMap<>(Coin.class);
        for (Coin coin : Coin.values()) {
            out.put(coin, casino.coins[coin.ordinal()]);
        }
        return out;
    }

    /** La valeur du coffre, en cuivres (jamais d'exception). */
    public long total(String name) {
        return SafeAccounts.saturatedValue(balance(name));
    }

    /** Verse ces pièces au coffre ; faux, sans rien écrire, si une coupure dépasserait le plafond. */
    public boolean deposit(String name, Map<Coin, Long> coins) {
        for (Map.Entry<Coin, Long> entry : coins.entrySet()) {
            if (entry.getValue() < 0L || entry.getValue() > room(name, entry.getKey())) {
                return false;
            }
        }
        coins.forEach((coin, count) -> add(name, coin, count));
        return true;
    }

    /**
     * Le coffre paie exactement {@code amount} cuivres, en cassant des pièces au besoin (la monnaie rendue y reste).
     * Faux, sans rien toucher, s'il n'a pas la valeur.
     */
    public boolean payValue(String name, long amount) {
        Casino casino = need(name);
        Optional<EnumMap<Coin, Long>> after = CommerceMath.payFromBox(balance(name), amount, Coin::value);
        if (after.isEmpty()) {
            return false;
        }
        for (Coin coin : Coin.values()) {
            casino.coins[coin.ordinal()] = after.get().getOrDefault(coin, 0L);
        }
        setDirty();
        return true;
    }

    /** Regroupe le contenu du coffre (10 pour 1) ; vrai s'il a changé. */
    public boolean group(String name) {
        Casino casino = need(name);
        EnumMap<Coin, Long> grouped = CoinMath.group(balance(name), Coin::value);
        for (long count : grouped.values()) {
            if (count > CoinStore.MAX_PER_COIN) {
                return false;
            }
        }
        boolean changed = false;
        for (Coin coin : Coin.values()) {
            long now = grouped.getOrDefault(coin, 0L);
            changed |= now != casino.coins[coin.ordinal()];
            casino.coins[coin.ordinal()] = now;
        }
        if (changed) {
            setDirty();
        }
        return changed;
    }

    // ---------------------------------------------------------------------------------------------
    // Emplacement du bloc
    // ---------------------------------------------------------------------------------------------

    public Optional<GlobalPos> position(String name) {
        return Optional.ofNullable(need(name).pos);
    }

    public void setPosition(String name, GlobalPos pos) {
        need(name).pos = pos;
        setDirty();
    }

    /** Efface l'emplacement si c'est bien {@code pos} qui est noté. */
    public void clearPosition(String name, GlobalPos pos) {
        Casino casino = need(name);
        if (pos.equals(casino.pos)) {
            casino.pos = null;
            setDirty();
        }
    }

    /** Le casino dont le coffre est noté en {@code pos}. */
    public Optional<String> casinoAt(GlobalPos pos) {
        for (Casino casino : casinos.values()) {
            if (pos.equals(casino.pos)) {
                return Optional.of(casino.name);
            }
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------------------------------------
    // Statut casino
    // ---------------------------------------------------------------------------------------------

    /** Le casino que ce joueur gère (un seul), s'il a le statut. */
    public Optional<String> casinoOf(UUID player) {
        for (Casino casino : casinos.values()) {
            if (casino.managers.contains(player)) {
                return Optional.of(casino.name);
            }
        }
        return Optional.empty();
    }

    public boolean isManager(String name, UUID player) {
        Casino casino = name == null ? null : casinos.get(key(name));
        return casino != null && casino.managers.contains(player);
    }

    public Set<UUID> managers(String name) {
        return Set.copyOf(need(name).managers);
    }

    /** Donne le statut : un joueur ne gère qu'un casino à la fois (décision de l'agent). */
    public AddManager addManager(UUID player, String name) {
        Casino casino = casinos.get(key(name));
        if (casino == null) {
            return new AddManager.NoCasino();
        }
        if (casino.managers.contains(player)) {
            return new AddManager.Already();
        }
        Optional<String> other = casinoOf(player);
        if (other.isPresent()) {
            return new AddManager.Elsewhere(other.get());
        }
        casino.managers.add(player);
        setDirty();
        return new AddManager.Ok();
    }

    public boolean removeManager(UUID player, String name) {
        Casino casino = casinos.get(key(name));
        if (casino != null && casino.managers.remove(player)) {
            setDirty();
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Registre et totaux de jetons
    // ---------------------------------------------------------------------------------------------

    public CasinoLedger ledger(String name) {
        return need(name).ledger;
    }

    public void note(String name, CasinoLedger.Line line) {
        need(name).ledger.add(line, CasinoConfig.ledgerLines());
        setDirty();
    }

    /** Unités de jeton vendues, rachetées, misées et payées par les jeux, par ce casino. */
    public long sold(String name) {
        return need(name).sold;
    }

    public long redeemed(String name) {
        return need(name).redeemed;
    }

    public long staked(String name) {
        return need(name).staked;
    }

    public long paid(String name) {
        return need(name).paid;
    }

    public long rounds(String name) {
        return need(name).rounds;
    }

    public void recordSale(String name, long units) {
        need(name).sold = Math.addExact(need(name).sold, units);
        setDirty();
    }

    public void recordRedeem(String name, long units) {
        need(name).redeemed = Math.addExact(need(name).redeemed, units);
        setDirty();
    }

    /** Un lancer d'un jeu : les jetons misés sortent de la circulation, les gains y entrent (socle des lots C2 à C6). */
    public void recordRound(String name, long stakedUnits, long paidUnits) {
        Casino casino = need(name);
        casino.staked = Math.addExact(casino.staked, Math.max(0L, stakedUnits));
        casino.paid = Math.addExact(casino.paid, Math.max(0L, paidUnits));
        casino.rounds++;
        setDirty();
    }

    /**
     * Les unités de jeton en circulation de ce casino : vendues, moins rachetées, moins misées, plus payées aux
     * gagnants. Un jeton vaut dans tous les casinos : le total peut être négatif (jetons d'un autre casino rachetés ici).
     */
    public long circulationUnits(String name) {
        Casino casino = need(name);
        return casino.sold - casino.redeemed - casino.staked + casino.paid;
    }

    /** La valeur en cuivres des jetons en circulation (jamais négative). */
    public long circulationValue(String name) {
        long units = circulationUnits(name);
        if (units <= 0L) {
            return 0L;
        }
        try {
            return ChipMath.price(units, CasinoConfig.chipPrice());
        } catch (ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }

    AlertState alert(String name) {
        return need(name).alert;
    }

    /** Appelé après toute écriture dans un {@link AlertState} (il vit dans ce fichier). */
    void alertChanged() {
        setDirty();
    }

    // ---------------------------------------------------------------------------------------------
    // Avis gardés pour un absent
    // ---------------------------------------------------------------------------------------------

    public void addNotice(UUID player, String json) {
        List<String> list = notices.computeIfAbsent(player, k -> new ArrayList<>());
        list.add(json);
        while (list.size() > MAX_NOTICES) {
            list.remove(0);
        }
        setDirty();
    }

    public List<String> takeNotices(UUID player) {
        List<String> list = notices.remove(player);
        if (list == null) {
            return List.of();
        }
        setDirty();
        return list;
    }

    public int pendingNotices(UUID player) {
        List<String> list = notices.get(player);
        return list == null ? 0 : list.size();
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Casino casino : casinos.values()) {
            CompoundTag line = new CompoundTag();
            line.putString("name", casino.name);
            CompoundTag coins = new CompoundTag();
            for (Coin coin : Coin.values()) {
                coins.putLong(coin.key(), casino.coins[coin.ordinal()]);
            }
            line.put("coins", coins);
            if (casino.pos != null) {
                line.putString("dim", casino.pos.dimension().location().toString());
                line.putLong("pos", casino.pos.pos().asLong());
            }
            ListTag managers = new ListTag();
            for (UUID id : casino.managers) {
                CompoundTag m = new CompoundTag();
                m.putUUID("id", id);
                managers.add(m);
            }
            line.put("managers", managers);
            line.put("ledger", casino.ledger.save());
            line.putLong("sold", casino.sold);
            line.putLong("redeemed", casino.redeemed);
            line.putLong("staked", casino.staked);
            line.putLong("paid", casino.paid);
            line.putLong("rounds", casino.rounds);
            line.put("alert", casino.alert.save());
            list.add(line);
        }
        tag.put("casinos", list);
        ListTag pending = new ListTag();
        for (Map.Entry<UUID, List<String>> entry : notices.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putUUID("id", entry.getKey());
            ListTag texts = new ListTag();
            entry.getValue().forEach(text -> texts.add(StringTag.valueOf(text)));
            line.put("texts", texts);
            pending.add(line);
        }
        tag.put("notices", pending);
        return tag;
    }

    public static CasinoAccounts load(CompoundTag tag) {
        CasinoAccounts out = new CasinoAccounts();
        for (Tag raw : tag.getList("casinos", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            String name = line.getString("name");
            if (!validName(name)) {
                continue;
            }
            Casino casino = new Casino(name);
            CompoundTag coins = line.getCompound("coins");
            for (Coin coin : Coin.values()) {
                casino.coins[coin.ordinal()] = Math.max(0L, Math.min(CoinStore.MAX_PER_COIN, coins.getLong(coin.key())));
            }
            ResourceLocation dimension = line.contains("dim", Tag.TAG_STRING)
                    ? ResourceLocation.tryParse(line.getString("dim")) : null;
            if (dimension != null && line.contains("pos", Tag.TAG_LONG)) {
                casino.pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                        BlockPos.of(line.getLong("pos")));
            }
            for (Tag m : line.getList("managers", Tag.TAG_COMPOUND)) {
                if (((CompoundTag) m).hasUUID("id")) {
                    casino.managers.add(((CompoundTag) m).getUUID("id"));
                }
            }
            casino.ledger = CasinoLedger.load(line.getList("ledger", Tag.TAG_COMPOUND));
            casino.sold = line.getLong("sold");
            casino.redeemed = line.getLong("redeemed");
            casino.staked = line.getLong("staked");
            casino.paid = line.getLong("paid");
            casino.rounds = line.getLong("rounds");
            casino.alert = AlertState.load(line.getCompound("alert"));
            out.casinos.put(key(name), casino);
        }
        for (Tag raw : tag.getList("notices", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            if (line.hasUUID("id")) {
                List<String> texts = new ArrayList<>();
                for (Tag t : line.getList("texts", Tag.TAG_STRING)) {
                    texts.add(t.getAsString());
                }
                if (!texts.isEmpty()) {
                    out.notices.put(line.getUUID("id"), texts);
                }
            }
        }
        return out;
    }
}
