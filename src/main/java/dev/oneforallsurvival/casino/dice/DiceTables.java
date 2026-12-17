package dev.oneforallsurvival.casino.dice;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoPayouts;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.ChipMath;
import dev.oneforallsurvival.casino.ChipValue;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Les tables de dés du serveur (cahier du casino, feature 119) : pour chacune son casino, ses bornes, sa commission et son état
 * ({@link DiceTable}). Tout vit dans les données du monde : les mises (jetons déjà sortis de l'inventaire) et les lancers
 * survivent à un redémarrage, et un joueur absent au paiement retrouve ses gains à sa connexion. Les dés sont tirés ici, sur le fil
 * du serveur, par {@link DiceDraw} ; l'état public (mises, dés lancés avec leur âge) est envoyé à tout joueur à portée.
 *
 * <p>Comptes du casino, comme à la roulette : les jetons misés comptent encore en circulation jusqu'au paiement ;
 * {@code recordRound(misé, payé)} les sort au paiement et y remet le gain du gagnant. La commission est la différence : des jetons
 * qui ne reviennent à personne, donc des pièces du coffre qui n'ont plus de jeton en face (le casino les garde). Rien n'entre au
 * registre global de l'économie : le casino ne crée ni ne détruit de pièces.
 */
public final class DiceTables extends net.minecraft.world.level.saveddata.SavedData {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String KEY = "oneforallsurvival_dice";
    public static final String MESSAGE = "message.oneforallsurvival.casino.dice.";
    /** Jetons au plus par geste (Maj + clic). */
    public static final int MAX_CHIPS_PER_CLICK = 50;
    /** Un joueur à cette distance (en blocs) ou moins reçoit l'état de la table, pour voir les dés. */
    public static final double NEAR_RANGE = 32.0D;

    /** Ce que devient un geste du joueur à la table. */
    public enum Outcome {
        DONE, NO_TABLE, CLOSED, BELOW_MIN, ABOVE_MAX, NO_CHIPS, INVALID, DENIED, BAD_LIMITS, NOTHING, FULL, OVER_STAKE, LOCKED,
        CANNOT_THROW, BAD_COMMISSION
    }

    /** Après un redémarrage, 60 s pour se reconnecter avant d'être jugé parti. */
    private static final long RECONNECT_GRACE_NANOS = 60_000_000_000L;

    public static final class Entry {
        final String casino;
        final DiceTable table;
        /** Pour chaque joueur, ce que le dernier duel lui a coûté et rapporté (affichage seulement, non gardé). */
        final Map<UUID, long[]> last = new LinkedHashMap<>();
        /** Le numéro de l'état envoyé en dernier à chaque joueur (non gardé) : rien n'est renvoyé s'il n'a pas changé. */
        final Map<UUID, Integer> sent = new LinkedHashMap<>();
        int version;
        /** Table relue du disque : les joueurs absents ne perdent rien avant cette heure (nanosecondes), le temps de se reconnecter. */
        long graceUntil;

        Entry(String casino, DiceTable table) {
            this.casino = casino;
            this.table = table;
        }

        public String casino() {
            return casino;
        }

        public DiceTable table() {
            return table;
        }

        public long[] lastOf(UUID player) {
            return last.get(player);
        }
    }

    private final Map<GlobalPos, Entry> tables = new LinkedHashMap<>();
    private final Map<UUID, EnumMap<ChipValue, Long>> pending = new LinkedHashMap<>();

    DiceTables() {}

    public static DiceTables get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(DiceTables::load, DiceTables::new, KEY);
    }

    // ---------------------------------------------------------------------------------------------
    // Les tables
    // ---------------------------------------------------------------------------------------------

    public Optional<Entry> at(GlobalPos pos) {
        return Optional.ofNullable(tables.get(pos));
    }

    public List<GlobalPos> positions() {
        return new ArrayList<>(tables.keySet());
    }

    /** Déclare une table posée, reliée à ce casino ; une table qui existe déjà rend d'abord ses mises. */
    public void register(GlobalPos pos, String casino) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (tables.containsKey(pos) && server != null) {
            remove(server, pos);
        }
        tables.put(pos, new Entry(casino, new DiceTable(CasinoConfig.defaultMinBet(), CasinoConfig.defaultMaxBet(),
                CasinoConfig.defaultDiceCommission())));
        setDirty();
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Les durées du duel, tirées de la configuration. */
    public static DiceTable.Timing timing() {
        return new DiceTable.Timing(CasinoConfig.diceOfferSeconds() * 20L, CasinoConfig.diceRollSeconds() * 20L,
                CasinoConfig.diceTieSeconds() * 20L, CasinoConfig.diceResultSeconds() * 20L);
    }

    /** La table est retirée (bloc cassé) : le résultat est payé, sinon ce qui était misé revient aux joueurs ; le registre le note. */
    public void remove(MinecraftServer server, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        if (entry.table.phase() == DiceTable.Phase.RESULT) {
            // Le duel est jugé : on paie ce qui est dû avant de retirer la table, au lieu de rendre les mises brutes.
            settle(server, pos, entry);
        }
        tables.remove(pos);
        dev.oneforallsurvival.casino.fairness.FairnessData.get(server).retire(pos);
        setDirty();
        Map<UUID, Long> back = entry.table.refundAll();
        back.forEach((player, units) -> CasinoPayouts.credit(server, player, units, pending, MESSAGE));
        if (!back.isEmpty()) {
            long total = back.values().stream().mapToLong(Long::longValue).sum();
            CasinoAccounts accounts = CasinoAccounts.get(server);
            accounts.displayName(entry.casino).ifPresent(name -> accounts.note(name, new CasinoLedger.Line(
                    System.currentTimeMillis(), null, "", CasinoLedger.Kind.REMOVED, 0L,
                    "dés " + pos.pos().toShortString() + " retirée : " + total + " jetons rendus")));
            LOGGER.info("Casino : table de dés {} retiree, {} jetons rendus", pos.pos().toShortString(), total);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes du joueur
    // ---------------------------------------------------------------------------------------------

    private static Outcome outcomeOf(DiceTable.Placement check) {
        return switch (check) {
            case OK -> Outcome.DONE;
            case CLOSED -> Outcome.CLOSED;
            case BELOW_MIN -> Outcome.BELOW_MIN;
            case ABOVE_MAX -> Outcome.ABOVE_MAX;
            case FULL -> Outcome.FULL;
            case OVER_STAKE -> Outcome.OVER_STAKE;
            case LOCKED -> Outcome.LOCKED;
            default -> Outcome.INVALID;
        };
    }

    /**
     * Pose {@code count} jetons de cette valeur : la mise du premier joueur (qui ouvre l'offre), ou celle du second qui doit égaler
     * la première. Les jetons quittent l'inventaire tout de suite ; rien n'est pris si la mise est refusée.
     */
    public Outcome bet(ServerPlayer player, GlobalPos pos, ChipValue chip, int count) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        if (chip == null || count < 1 || count > MAX_CHIPS_PER_CLICK) {
            return Outcome.INVALID;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        long units = (long) count * chip.units();
        DiceTable.Placement check = entry.table.check(player.getUUID(), units, now);
        if (check != DiceTable.Placement.OK) {
            return outcomeOf(check);
        }
        if (CasinoTrade.held(player).getOrDefault(chip, 0L) < count) {
            return Outcome.NO_CHIPS;
        }
        CasinoTrade.removeChips(player, Map.of(chip, (long) count));
        DiceTable.Phase before = entry.table.phase();
        entry.table.place(player.getUUID(), units, now, timing());
        entry.last.remove(player.getUUID());
        setDirty();
        if (before == DiceTable.Phase.OFFER && entry.table.phase() == DiceTable.Phase.ROLLING) {
            LOGGER.info("Casino {} : dés {} duel accepte, mise {} chacun, commission {} %", entry.casino,
                    pos.pos().toShortString(), entry.table.offered(), entry.table.lockedPercent());
        }
        broadcast(server, pos);
        return Outcome.DONE;
    }

    /** Reprend la mise de ce joueur ; les jetons lui reviennent. Le premier joueur ne reprend plus la sienne dès que le second a posé. */
    public Outcome clear(ServerPlayer player, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        switch (entry.table.releasable(player.getUUID(), now)) {
            case CLOSED -> {
                return Outcome.CLOSED;
            }
            case NOTHING -> {
                return Outcome.NOTHING;
            }
            case LOCKED -> {
                return Outcome.LOCKED;
            }
            default -> { }
        }
        long units = entry.table.clear(player.getUUID(), now);
        if (units <= 0L) {
            return Outcome.NOTHING;
        }
        CasinoTrade.giveChips(player, ChipMath.fewest(units));
        setDirty();
        broadcast(server, pos);
        return Outcome.DONE;
    }

    /** Règle les bornes de la table : un gérant du casino ou l'équipe, dans les bornes de l'équipe. */
    public Outcome setLimits(ServerPlayer player, GlobalPos pos, long min, long max) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        if (!CasinoRules.mayOpen(player, entry.casino)) {
            return Outcome.DENIED;
        }
        if (min < CasinoConfig.betFloor() || max > CasinoConfig.betCeiling() || min > max) {
            return Outcome.BAD_LIMITS;
        }
        entry.table.setLimits(min, max);
        setDirty();
        broadcast(player.server, pos);
        return Outcome.DONE;
    }

    /** Règle la commission du casino sur cette table (pour cent) : un gérant ou l'équipe, dans les bornes de l'équipe. */
    public Outcome setCommission(ServerPlayer player, GlobalPos pos, int percent) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        if (!CasinoRules.mayOpen(player, entry.casino)) {
            return Outcome.DENIED;
        }
        if (percent < CasinoConfig.diceCommissionFloor() || percent > CasinoConfig.diceCommissionCeiling()) {
            return Outcome.BAD_COMMISSION;
        }
        entry.table.setPercent(percent);
        setDirty();
        broadcast(player.server, pos);
        return Outcome.DONE;
    }

    /** Le joueur lance ses deux dés : tirés ici par {@link DiceDraw}, jamais par le client. */
    public Outcome throwDice(ServerPlayer player, GlobalPos pos) {
        return throwDice(player, pos, DiceDraw::nextFace);
    }

    /** Comme {@link #throwDice(ServerPlayer, GlobalPos)}, avec ce tirage (essais). */
    public Outcome throwDice(ServerPlayer player, GlobalPos pos, IntSupplier faces) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        IntSupplier drawn = dev.oneforallsurvival.casino.fairness.FairnessService.diceFaces(server, pos, entry.casino,
                player.getUUID(), faces);
        if (!entry.table.throwDice(player.getUUID(), now, timing(), drawn)) {
            return Outcome.CANNOT_THROW;
        }
        setDirty();
        DiceTable.Seat seat = entry.table.seat(entry.table.seatOf(player.getUUID()));
        LOGGER.info("Casino {} : des {} lancer de la place {} : {} + {}", entry.casino, pos.pos().toShortString(),
                entry.table.seatOf(player.getUUID()) + 1, seat.first(), seat.second());
        broadcast(server, pos);
        return Outcome.DONE;
    }

    // ---------------------------------------------------------------------------------------------
    // Le temps : offre expirée, délai de lancer, égalité, paiement
    // ---------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        DiceTables data = get(server);
        if (!data.tables.isEmpty()) {
            data.tick(server, now(server));
        }
    }

    /** Les transitions et les paiements dus à ce tic (appelé par le tic du serveur, et par les essais). */
    public void tick(MinecraftServer server, long now) {
        for (GlobalPos pos : new ArrayList<>(tables.keySet())) {
            tickAt(server, pos, now);
        }
    }

    /** Ce qui est dû à une seule table à l'heure {@code now} : départs, délais, paiement, état aux joueurs proches. */
    public void tickAt(MinecraftServer server, GlobalPos pos, long now) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        if (now % 100L == 0L && !blockPresent(server, pos)) {
            // Le bloc a disparu sans passer par sa casse (commande, explosion) : les mises sont rendues.
            remove(server, pos);
            return;
        }
        DiceTable table = entry.table;
        if (System.nanoTime() > entry.graceUntil && table.hasBets()
                && (table.phase() == DiceTable.Phase.OFFER || table.phase() == DiceTable.Phase.ROLLING)) {
            // Un joueur parti : l'offre est annulée, ou il perd s'il n'avait pas lancé.
            Set<UUID> online = new HashSet<>();
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.connection != null) {
                    online.add(player.getUUID());
                }
            }
            DiceTable.Round left = table.abandon(online, now, timing());
            if (left != null) {
                refund(server, pos, entry, left, "joueur parti");
            } else if (table.phase() == DiceTable.Phase.RESULT) {
                setDirty();
                broadcast(server, pos);
            }
        }
        if (table.due(now)) {
            DiceTable.Phase before = table.phase();
            DiceTable.Round cancelled = table.advance(now, timing());
            setDirty();
            if (cancelled != null) {
                refund(server, pos, entry, cancelled, before == DiceTable.Phase.OFFER ? "offre expiree" : "personne n'a lance");
            } else {
                if (before == DiceTable.Phase.ROLLING && table.phase() == DiceTable.Phase.RESULT) {
                    LOGGER.info("Casino {} : des {} un joueur n'a pas lance dans le delai", entry.casino, pos.pos().toShortString());
                }
                broadcast(server, pos);
            }
        }
        if (table.settleDue(now)) {
            settle(server, pos, entry);
        }
        if (now % 10L == 0L) {
            refreshNear(server, pos, entry);
        }
    }

    /** Duel annulé : chacun reprend sa mise ; le registre ne compte aucune partie. */
    private void refund(MinecraftServer server, GlobalPos pos, Entry entry, DiceTable.Round round, String why) {
        entry.last.clear();
        for (DiceTable.Share share : round.shares()) {
            CasinoPayouts.credit(server, share.player(), share.paid(), pending, MESSAGE);
        }
        setDirty();
        long total = round.shares().stream().mapToLong(DiceTable.Share::paid).sum();
        if (total > 0L) {
            CasinoAccounts accounts = CasinoAccounts.get(server);
            accounts.displayName(entry.casino).ifPresent(name -> accounts.note(name, new CasinoLedger.Line(
                    System.currentTimeMillis(), null, "", CasinoLedger.Kind.REMOVED, 0L,
                    "dés " + pos.pos().toShortString() + " annulee (" + why + ") : " + total + " jetons rendus")));
        }
        LOGGER.info("Casino {} : des {} annule ({}), {} jetons rendus", entry.casino, pos.pos().toShortString(), why, total);
        broadcast(server, pos);
    }

    private void settle(MinecraftServer server, GlobalPos pos, Entry entry) {
        DiceTable.Round round = entry.table.settle();
        if (round == null) {
            return;
        }
        dev.oneforallsurvival.casino.fairness.FairnessService.recordDice(server, pos, entry.casino, round);
        entry.last.clear();
        for (DiceTable.Share share : round.shares()) {
            entry.last.put(share.player(), new long[] {share.staked(), share.paid()});
            if (share.paid() > 0L) {
                CasinoPayouts.credit(server, share.player(), share.paid(), pending, MESSAGE);
            }
        }
        setDirty();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Optional<String> casino = accounts.displayName(entry.casino);
        if (casino.isPresent()) {
            accounts.recordRound(casino.get(), round.staked(), round.paid());
            accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(), null, "",
                    CasinoLedger.Kind.ROUND, ChipMath.price(round.paid(), CasinoConfig.chipPrice()),
                    "des " + pos.pos().toShortString() + " : pot " + round.staked() + ", commission " + round.commission()
                            + " (" + round.percent() + " %), gagnant place " + (round.winner() + 1)
                            + (round.forfeit() ? " (abandon)" : "") + ", payé " + round.paid() + " (jetons)"));
            CasinoAlerts.evaluate(server, casino.get());
        }
        LOGGER.info("Casino {} : des {} paye, pot {}, commission {}, gagnant place {}{}", entry.casino, pos.pos().toShortString(),
                round.staked(), round.commission(), round.winner() + 1, round.forfeit() ? " (abandon)" : "");
        broadcast(server, pos);
    }

    // ---------------------------------------------------------------------------------------------
    // Jetons gagnés ou rendus
    // ---------------------------------------------------------------------------------------------

    /** À la connexion : les gains et les mises rendues gardés pendant l'absence. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliverPending(player);
        }
    }

    /** À la réapparition : ce qui attendait un joueur mort à l'écran de mort. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            deliverPending(player);
        }
    }

    private static void deliverPending(ServerPlayer player) {
        DiceTables data = get(player.server);
        if (CasinoPayouts.deliver(player, data.pending, MESSAGE) > 0L) {
            data.setDirty();
        }
    }

    /** Les jetons gardés pour ce joueur absent (essais). */
    public long pendingUnits(UUID player) {
        return CasinoPayouts.pendingUnits(pending, player);
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi aux joueurs qui regardent la table
    // ---------------------------------------------------------------------------------------------

    private static boolean interested(ServerPlayer player, GlobalPos pos) {
        if (!player.level().dimension().equals(pos.dimension())) {
            return false;
        }
        if (player.containerMenu instanceof DiceMenu menu && menu.pos().equals(pos.pos())) {
            return true;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= NEAR_RANGE * NEAR_RANGE;
    }

    /** L'état de la table a changé : il part à chaque joueur à portée ou qui en a l'écran ouvert. */
    public void broadcast(MinecraftServer server, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        entry.version++;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (interested(player, pos)) {
                send(player, pos, 0);
                entry.sent.put(player.getUUID(), entry.version);
            }
        }
    }

    /** Un joueur qui arrive à portée reçoit l'état sans attendre le prochain changement. */
    private void refreshNear(MinecraftServer server, GlobalPos pos, Entry entry) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (interested(player, pos) && entry.sent.getOrDefault(player.getUUID(), -1) != entry.version) {
                send(player, pos, 0);
                entry.sent.put(player.getUUID(), entry.version);
            }
        }
        entry.sent.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    public void send(ServerPlayer player, GlobalPos pos, int code) {
        DiceStatePacket packet = stateFor(player, pos, code);
        if (packet != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    @Nullable
    public DiceStatePacket stateFor(ServerPlayer player, GlobalPos pos, int code) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return null;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        DiceTable table = entry.table;
        UUID id = player.getUUID();
        List<DiceStatePacket.SeatView> seats = new ArrayList<>();
        for (int s = 0; s < DiceTable.SEATS; s++) {
            DiceTable.Seat seat = table.seat(s);
            if (seat == null) {
                continue;
            }
            seats.add(new DiceStatePacket.SeatView(s, seat.stake(), seat.first(), seat.second(),
                    seat.thrown() ? (int) (now - seat.thrownAt()) : -1));
        }
        long[] last = entry.last.get(id);
        int remaining = table.phase() == DiceTable.Phase.IDLE ? 0 : (int) Math.max(0L, table.deadline() - now);
        return new DiceStatePacket(pos.pos(), CasinoAccounts.get(server).displayName(entry.casino).orElse(entry.casino),
                table.phase().ordinal(), remaining, seats, table.seatOf(id), table.canThrow(id, now), table.offered(),
                table.lockedPercent(), table.percent(), table.winner(), table.forfeited(), table.ties(), table.min(),
                table.max(), CasinoConfig.betFloor(), CasinoConfig.betCeiling(), CasinoConfig.diceCommissionFloor(),
                CasinoConfig.diceCommissionCeiling(), CasinoRules.mayOpen(player, entry.casino),
                last == null ? -1L : last[0], last == null ? -1L : last[1], code);
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<GlobalPos, Entry> e : tables.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putString("dim", e.getKey().dimension().location().toString());
            line.putLong("pos", e.getKey().pos().asLong());
            line.putString("casino", e.getValue().casino);
            line.put("table", e.getValue().table.toTag());
            list.add(line);
        }
        tag.put("tables", list);
        tag.put("pending", CasinoPayouts.save(pending));
        return tag;
    }

    public static DiceTables load(CompoundTag tag) {
        DiceTables out = new DiceTables();
        for (Tag raw : tag.getList("tables", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("dim"));
            if (dimension == null || !line.contains("pos", Tag.TAG_LONG)) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(line.getLong("pos")));
            Entry restored = new Entry(line.getString("casino"), DiceTable.fromTag(line.getCompound("table")));
            restored.graceUntil = System.nanoTime() + RECONNECT_GRACE_NANOS;
            out.tables.put(pos, restored);
        }
        CasinoPayouts.load(tag.getList("pending", Tag.TAG_COMPOUND), out.pending);
        return out;
    }

    /** Pour les essais : la table posée en {@code pos}, si elle est notée. */
    public static Optional<Entry> find(ServerLevel level, BlockPos pos) {
        return get(level.getServer()).at(GlobalPos.of(level.dimension(), pos));
    }

    /** Le bloc d'une table est-il toujours là ? Vrai si la zone n'est pas chargée (on ne retire jamais sur un doute). */
    public static boolean blockPresent(MinecraftServer server, GlobalPos pos) {
        ServerLevel level = server.getLevel(pos.dimension());
        return level == null || !level.isLoaded(pos.pos())
                || level.getBlockState(pos.pos()).is(CasinoRegistry.DICE_TABLE.get());
    }
}
