package dev.oneforallsurvival.casino.blackjack;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoPayouts;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import dev.oneforallsurvival.casino.CountdownDraw;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.ChipMath;
import dev.oneforallsurvival.casino.ChipValue;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
 * Les tables de blackjack du serveur (cahier du casino, feature 118) : pour chacune son casino, ses bornes et son état
 * ({@link BlackjackTable}). Tout vit dans les données du monde : les mises (jetons déjà sortis de l'inventaire), les mains et le
 * sabot survivent à un redémarrage, et un joueur absent au paiement retrouve ses gains à sa connexion. Les cartes sont tirées
 * ici, sur le fil du serveur, par la table ; l'état public (cartes retournées, avec leur âge) est envoyé à tout joueur à portée.
 *
 * <p>Comptes du casino, comme à la roulette : les jetons misés comptent encore en circulation jusqu'au paiement ;
 * {@code recordRound(misé, payé)} les sort au paiement et y remet ce qui revient aux gagnants (mise rendue comprise). Le registre
 * note la manche et la trésorerie est relue. Rien n'entre au registre global de l'économie : le casino ne crée ni ne détruit de
 * pièces.
 */
public final class BlackjackTables extends net.minecraft.world.level.saveddata.SavedData {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String KEY = "oneforallsurvival_blackjacks";
    public static final String MESSAGE = "message.oneforallsurvival.casino.blackjack.";
    /** Jetons au plus par geste (Maj + clic). */
    public static final int MAX_CHIPS_PER_CLICK = 50;
    /** Un joueur à cette distance (en blocs) ou moins reçoit l'état de la table, pour voir les cartes. */
    public static final double NEAR_RANGE = 32.0D;
    /** Tics entre deux cartes distribuées, et entre deux pas de la banque. */
    public static final long DEAL_STEP = 6L;
    public static final long DEALER_STEP = 20L;

    /** Ce que devient un geste du joueur à la table. */
    public enum Outcome {
        DONE, NO_TABLE, CLOSED, BELOW_MIN, ABOVE_MAX, NO_CHIPS, INVALID, DENIED, BAD_LIMITS, NOTHING, FULL, NOT_YOUR_TURN,
        ILLEGAL
    }

    public static final class Entry {
        final String casino;
        final BlackjackTable table;
        /** Pour chaque joueur, ce que la dernière manche lui a coûté et rapporté (affichage seulement, non gardé). */
        final Map<UUID, long[]> last = new LinkedHashMap<>();
        /** Le numéro de l'état envoyé en dernier à chaque joueur (non gardé) : rien n'est renvoyé s'il n'a pas changé. */
        final Map<UUID, Integer> sent = new LinkedHashMap<>();
        int version;

        Entry(String casino, BlackjackTable table) {
            this.casino = casino;
            this.table = table;
        }

        public String casino() {
            return casino;
        }

        public BlackjackTable table() {
            return table;
        }

        public long[] lastOf(UUID player) {
            return last.get(player);
        }
    }

    private final Map<GlobalPos, Entry> tables = new LinkedHashMap<>();
    private final Map<UUID, EnumMap<ChipValue, Long>> pending = new LinkedHashMap<>();

    BlackjackTables() {}

    public static BlackjackTables get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BlackjackTables::load, BlackjackTables::new, KEY);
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
        tables.put(pos, new Entry(casino, new BlackjackTable(CasinoConfig.defaultMinBet(), CasinoConfig.defaultMaxBet())));
        setDirty();
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Les durées de la manche, tirées de la configuration. */
    public static BlackjackTable.Timing timing() {
        return new BlackjackTable.Timing(CountdownDraw.ticks(CasinoConfig.blackjackCountdownMinSeconds(),
                CasinoConfig.blackjackCountdownMaxSeconds(), java.util.concurrent.ThreadLocalRandom.current()), DEAL_STEP,
                CasinoConfig.blackjackTurnSeconds() * 20L, DEALER_STEP, CasinoConfig.blackjackResultSeconds() * 20L);
    }

    /** La table est retirée (bloc cassé) : le résultat est payé, sinon ce qui était misé revient aux joueurs ; le registre le note. */
    public void remove(MinecraftServer server, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        if (entry.table.phase() == BlackjackTable.Phase.RESULT) {
            // Les mains sont jugées : on paie ce qui est dû avant de retirer la table, au lieu de rendre les mises brutes.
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
                    "blackjack " + pos.pos().toShortString() + " retirée : " + total + " jetons rendus")));
            LOGGER.info("Casino : table de blackjack {} retiree, {} jetons rendus", pos.pos().toShortString(), total);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes du joueur
    // ---------------------------------------------------------------------------------------------

    /** Pose {@code count} jetons de cette valeur sur la mise du joueur. Les jetons quittent l'inventaire tout de suite. */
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
        BlackjackTable.Placement check = entry.table.check(player.getUUID(), units, now);
        if (check != BlackjackTable.Placement.OK) {
            return switch (check) {
                case CLOSED -> Outcome.CLOSED;
                case BELOW_MIN -> Outcome.BELOW_MIN;
                case ABOVE_MAX -> Outcome.ABOVE_MAX;
                case FULL -> Outcome.FULL;
                default -> Outcome.INVALID;
            };
        }
        if (CasinoTrade.held(player).getOrDefault(chip, 0L) < count) {
            return Outcome.NO_CHIPS;
        }
        CasinoTrade.removeChips(player, Map.of(chip, (long) count));
        entry.table.place(player.getUUID(), units, now, timing().countdown());
        entry.last.remove(player.getUUID());
        setDirty();
        broadcast(server, pos);
        return Outcome.DONE;
    }

    /** Reprend la mise de ce joueur ; les jetons lui reviennent. */
    public Outcome clear(ServerPlayer player, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        if (!entry.table.open(now)) {
            return Outcome.CLOSED;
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

    /** Un des quatre gestes de la main. Doubler et partager prennent la mise en jetons de la valeur exacte, ou sont refusés. */
    public Outcome act(ServerPlayer player, GlobalPos pos, BlackjackTable.Action action) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        BlackjackTable table = entry.table;
        UUID id = player.getUUID();
        switch (table.legal(id, action)) {
            case NOT_YOUR_TURN -> {
                return Outcome.NOT_YOUR_TURN;
            }
            case ILLEGAL -> {
                return Outcome.ILLEGAL;
            }
            default -> { }
        }
        long extra = table.extraStake(id, action);
        EnumMap<ChipValue, Long> paid = null;
        if (extra > 0L) {
            Optional<EnumMap<ChipValue, Long>> exact = ChipMath.exact(extra, CasinoTrade.held(player));
            if (exact.isEmpty()) {
                return Outcome.NO_CHIPS;
            }
            paid = exact.get();
            CasinoTrade.removeChips(player, paid);
        }
        MinecraftServer server = player.server;
        watchCards(server, pos, entry);
        BlackjackTable.Move move = table.act(id, action, now(server), timing());
        if (move != BlackjackTable.Move.OK) {
            if (paid != null) {
                CasinoTrade.giveChips(player, paid);
            }
            return move == BlackjackTable.Move.ILLEGAL ? Outcome.ILLEGAL : Outcome.NOT_YOUR_TURN;
        }
        setDirty();
        broadcast(server, pos);
        return Outcome.DONE;
    }

    // ---------------------------------------------------------------------------------------------
    // Le temps : distribution, tours, banque, paiement
    // ---------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        BlackjackTables data = get(server);
        if (!data.tables.isEmpty()) {
            data.tick(server, now(server));
        }
    }

    /** Les cartes et les paiements dus à ce tic (appelé par le tic du serveur, et par les essais). */
    public void tick(MinecraftServer server, long now) {
        for (GlobalPos pos : new ArrayList<>(tables.keySet())) {
            tickAt(server, pos, now);
        }
    }

    /** Ce qui est dû à une seule table à l'heure {@code now} : la transition de la manche, le paiement, l'état aux joueurs proches. */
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
        BlackjackTable table = entry.table;
        if (table.due(now)) {
            BlackjackTable.Phase before = table.phase();
            watchCards(server, pos, entry);
            table.advance(now, timing());
            setDirty();
            if (before == BlackjackTable.Phase.BETTING) {
                LOGGER.info("Casino {} : blackjack {} distribue ({} joueur(s), {} jetons mises)", entry.casino,
                        pos.pos().toShortString(), table.playerCount(), table.stakedTotal());
            }
            broadcast(server, pos);
        }
        if (table.settleDue(now)) {
            settle(server, pos, entry);
        }
        if (now % 10L == 0L) {
            refreshNear(server, pos, entry);
        }
    }

    /** Chaque carte de la table passe par le livre d'équité du monde (triche et preuve, lot C8). */
    private void watchCards(MinecraftServer server, GlobalPos pos, Entry entry) {
        entry.table.useCardPicker((shoe, owner, hand) -> dev.oneforallsurvival.casino.fairness.FairnessService
                .blackjackCard(server, pos, entry.casino, shoe, owner, hand));
    }

    private void settle(MinecraftServer server, GlobalPos pos, Entry entry) {
        BlackjackTable.Round round = entry.table.settle();
        dev.oneforallsurvival.casino.fairness.FairnessService.recordBlackjack(server, pos, entry.casino, round);
        entry.last.clear();
        for (BlackjackTable.Share share : round.shares()) {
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
                    "blackjack " + pos.pos().toShortString() + " : banque " + round.dealerTotal() + ", misé "
                            + round.staked() + ", payé " + round.paid() + " (jetons), " + round.shares().size()
                            + " joueur(s)"));
            CasinoAlerts.evaluate(server, casino.get());
        }
        LOGGER.info("Casino {} : blackjack {} paye, banque {}, mise {}, paye {}", entry.casino, pos.pos().toShortString(),
                round.dealerTotal(), round.staked(), round.paid());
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
        BlackjackTables data = get(player.server);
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
        if (player.containerMenu instanceof BlackjackMenu menu && menu.pos().equals(pos.pos())) {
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
        BlackjackStatePacket packet = stateFor(player, pos, code);
        if (packet != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    @Nullable
    public BlackjackStatePacket stateFor(ServerPlayer player, GlobalPos pos, int code) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return null;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        BlackjackTable table = entry.table;
        UUID id = player.getUUID();
        BlackjackTable.Hand dealerHand = table.dealer();
        List<BlackjackStatePacket.CardView> dealer = new ArrayList<>();
        for (int i = 0; i < dealerHand.cards().size(); i++) {
            boolean hidden = i == 1 && !table.holeRevealed();
            dealer.add(new BlackjackStatePacket.CardView(hidden ? -1 : dealerHand.cards().get(i),
                    (int) (now - dealerHand.dealtAt().get(i))));
        }
        List<BlackjackStatePacket.SeatView> seats = new ArrayList<>();
        for (int s = 0; s < BlackjackTable.SEATS; s++) {
            BlackjackTable.Seat seat = table.seat(s);
            if (seat == null) {
                continue;
            }
            List<BlackjackStatePacket.HandView> hands = new ArrayList<>();
            for (int h = 0; h < seat.hands().size(); h++) {
                BlackjackTable.Hand hand = seat.hands().get(h);
                List<BlackjackStatePacket.CardView> cards = new ArrayList<>();
                for (int i = 0; i < hand.cards().size(); i++) {
                    cards.add(new BlackjackStatePacket.CardView(hand.cards().get(i), (int) (now - hand.dealtAt().get(i))));
                }
                BlackjackRules.Outcome outcome = table.outcomeOf(s, h);
                int flags = (hand.done() ? BlackjackStatePacket.DONE : 0) | (hand.doubled() ? BlackjackStatePacket.DOUBLED : 0)
                        | (hand.fromSplit() ? BlackjackStatePacket.SPLIT_HAND : 0);
                hands.add(new BlackjackStatePacket.HandView(cards, hand.stake(), flags,
                        outcome == null ? -1 : outcome.ordinal()));
            }
            seats.add(new BlackjackStatePacket.SeatView(s, seat.staked(), hands));
        }
        int mask = 0;
        for (BlackjackTable.Action action : BlackjackTable.Action.values()) {
            if (table.legal(id, action) == BlackjackTable.Move.OK && (table.extraStake(id, action) <= 0L
                    || ChipMath.exact(table.extraStake(id, action), CasinoTrade.held(player)).isPresent())) {
                mask |= 1 << action.ordinal();
            }
        }
        long[] last = entry.last.get(id);
        int remaining = table.phase() == BlackjackTable.Phase.IDLE ? 0 : (int) Math.max(0L, table.deadline() - now);
        return new BlackjackStatePacket(pos.pos(), CasinoAccounts.get(server).displayName(entry.casino).orElse(entry.casino),
                table.phase().ordinal(), remaining, dealer, table.holeRevealed() ? (int) (now - table.holeRevealedAt()) : -1,
                seats, table.turnSeat(), table.turnHand(), table.seatOf(id), mask, table.min(), table.max(),
                CasinoConfig.betFloor(), CasinoConfig.betCeiling(), CasinoRules.mayOpen(player, entry.casino),
                last == null ? -1L : last[0], last == null ? -1L : last[1], table.playerCount(), table.stakedTotal(), code);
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

    public static BlackjackTables load(CompoundTag tag) {
        BlackjackTables out = new BlackjackTables();
        for (Tag raw : tag.getList("tables", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("dim"));
            if (dimension == null || !line.contains("pos", Tag.TAG_LONG)) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(line.getLong("pos")));
            out.tables.put(pos, new Entry(line.getString("casino"), BlackjackTable.fromTag(line.getCompound("table"))));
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
                || level.getBlockState(pos.pos()).is(CasinoRegistry.BLACKJACK_TABLE.get());
    }
}
