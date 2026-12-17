package dev.oneforallsurvival.casino.roulette;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoAlerts;
import dev.oneforallsurvival.casino.CasinoConfig;
import dev.oneforallsurvival.casino.CasinoLedger;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import dev.oneforallsurvival.casino.CountdownDraw;
import dev.oneforallsurvival.casino.CasinoTrade;
import dev.oneforallsurvival.casino.ChipMath;
import dev.oneforallsurvival.casino.ChipValue;
import dev.oneforallsurvival.bench.BenchNetwork;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Les tables de roulette du serveur (cahier du casino, feature 114) : pour chacune son casino, ses bornes et son état
 * ({@link RouletteTable}). Tout vit dans les données du monde : les mises (jetons déjà sortis de l'inventaire) survivent
 * à un redémarrage, et un joueur absent au paiement retrouve ses gains à sa connexion. Le tirage est fait ici, sur le fil
 * du serveur, au tic où le compte à rebours finit ; le paiement suit à la fin de l'affichage du résultat.
 *
 * <p>Comptes du casino : les jetons misés comptent encore en circulation jusqu'au paiement ; au paiement
 * {@code recordRound(misé, payé)} les sort et y remet ce qui revient aux gagnants (mise rendue comprise). Le registre note le
 * lancer et la trésorerie est relue. Rien n'entre au registre global de l'économie : le casino ne crée ni ne détruit
 * de pièces.
 */
public final class RouletteTables extends net.minecraft.world.level.saveddata.SavedData {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String KEY = "oneforallsurvival_roulettes";
    public static final String MESSAGE = "message.oneforallsurvival.casino.roulette.";
    /** Jetons au plus par geste (Maj + clic). */
    public static final int MAX_CHIPS_PER_CLICK = 50;
    /** Les joueurs à cette distance au plus voient la roue tourner (la roue et la bille se dessinent dans le monde). */
    public static final double NEAR_RANGE = 64.0D;
    /** Tics entre deux rappels de l'état de la roue aux joueurs proches : un arrivant le reçoit sans attendre. */
    public static final int NEAR_REFRESH_TICKS = 20;

    /** Ce que devient un geste du joueur à la table. */
    public enum Outcome {
        DONE, NO_TABLE, CLOSED, BELOW_MIN, ABOVE_MAX, NO_CHIPS, INVALID, DENIED, BAD_LIMITS, NOTHING
    }

    public static final class Entry {
        final String casino;
        final RouletteTable table;
        /** Pour chaque joueur, ce que le dernier lancer lui a coûté et rapporté (affichage seulement, non gardé). */
        final Map<UUID, long[]> last = new LinkedHashMap<>();
        /** La roue du lancer en cours s'est arrêtée et les tapis ouverts ont été prévenus. */
        boolean revealed;

        Entry(String casino, RouletteTable table) {
            this.casino = casino;
            this.table = table;
        }

        public String casino() {
            return casino;
        }

        public RouletteTable table() {
            return table;
        }

        public long[] lastOf(UUID player) {
            return last.get(player);
        }
    }

    private final Map<GlobalPos, Entry> tables = new LinkedHashMap<>();
    private final Map<UUID, EnumMap<ChipValue, Long>> pending = new LinkedHashMap<>();

    RouletteTables() {}

    public static RouletteTables get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RouletteTables::load, RouletteTables::new, KEY);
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

    /** Déclare une table posée, reliée à ce casino. */
    public void register(GlobalPos pos, String casino) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (tables.containsKey(pos) && server != null) {
            remove(server, pos);
        }
        tables.put(pos, new Entry(casino, new RouletteTable(CasinoConfig.defaultMinBet(), CasinoConfig.defaultMaxBet())));
        setDirty();
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Un délai avant le lancer, tiré entre les deux bornes réglées ; seule la première mise d'une table au repos s'en sert. */
    public static long countdownTicks() {
        return CountdownDraw.ticks(CasinoConfig.rouletteCountdownMinSeconds(), CasinoConfig.rouletteCountdownMaxSeconds(),
                java.util.concurrent.ThreadLocalRandom.current());
    }

    public static int spinTicks() {
        return CasinoConfig.rouletteSpinSeconds() * 20;
    }

    public static long resultTicks() {
        return CasinoConfig.rouletteResultSeconds() * 20L;
    }

    /** La table est retirée (bloc cassé) : ce qui était misé revient aux joueurs, le registre le note. */
    public void remove(MinecraftServer server, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        if (entry.table.phase() == RouletteTable.Phase.RESULT) {
            // Le numéro est tiré : on paie ce qui est dû avant de retirer la table, au lieu de rendre les mises brutes.
            settle(server, pos, entry);
        }
        tables.remove(pos);
        dev.oneforallsurvival.casino.fairness.FairnessData.get(server).retire(pos);
        setDirty();
        Map<UUID, Long> back = entry.table.refundAll();
        back.forEach((player, units) -> credit(server, player, units));
        if (!back.isEmpty()) {
            long total = back.values().stream().mapToLong(Long::longValue).sum();
            CasinoAccounts accounts = CasinoAccounts.get(server);
            accounts.displayName(entry.casino).ifPresent(name -> accounts.note(name, new CasinoLedger.Line(
                    System.currentTimeMillis(), null, "", CasinoLedger.Kind.REMOVED, 0L,
                    "table " + pos.pos().toShortString() + " retirée : " + total + " jetons rendus")));
            LOGGER.info("Casino : table {} retiree, {} jetons rendus", pos.pos().toShortString(), total);
        }
        broadcast(server, pos);
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes du joueur
    // ---------------------------------------------------------------------------------------------

    /** Pose {@code count} jetons de cette valeur sur cette mise. Les jetons quittent l'inventaire tout de suite. */
    public Outcome place(ServerPlayer player, GlobalPos pos, RouletteBet bet, ChipValue chip, int count) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        if (bet == null || chip == null || count < 1 || count > MAX_CHIPS_PER_CLICK) {
            return Outcome.INVALID;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        long units = (long) count * chip.units();
        RouletteTable.Placement check = entry.table.check(player.getUUID(), bet, units, now);
        if (check != RouletteTable.Placement.OK) {
            return switch (check) {
                case CLOSED -> Outcome.CLOSED;
                case BELOW_MIN -> Outcome.BELOW_MIN;
                case ABOVE_MAX -> Outcome.ABOVE_MAX;
                default -> Outcome.INVALID;
            };
        }
        if (CasinoTrade.held(player).getOrDefault(chip, 0L) < count) {
            return Outcome.NO_CHIPS;
        }
        CasinoTrade.removeChips(player, Map.of(chip, (long) count));
        entry.table.place(player.getUUID(), bet, units, now, countdownTicks());
        entry.last.remove(player.getUUID());
        setDirty();
        broadcast(server, pos);
        return Outcome.DONE;
    }

    /** Retire tout ce que ce joueur a misé sur cette mise ; les jetons lui reviennent. */
    public Outcome clear(ServerPlayer player, GlobalPos pos, @Nullable RouletteBet bet) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return Outcome.NO_TABLE;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        if (!entry.table.open(now)) {
            return Outcome.CLOSED;
        }
        long units = bet == null ? entry.table.clearAll(player.getUUID(), now)
                : entry.table.clear(player.getUUID(), bet, now);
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

    // ---------------------------------------------------------------------------------------------
    // Le temps : tirage, résultat, paiement
    // ---------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        RouletteTables data = get(server);
        if (!data.tables.isEmpty()) {
            data.tick(server, now(server));
        }
    }

    /** Les tirages et les paiements dus à ce tic (appelé par le tic du serveur, et par les essais). */
    public void tick(MinecraftServer server, long now) {
        for (GlobalPos pos : new ArrayList<>(tables.keySet())) {
            tickAt(server, pos, now, null);
        }
    }

    /**
     * Le tirage et le paiement dus à une seule table à l'heure {@code now}. {@code draw} remplace le générateur sûr (essais
     * seulement : il ne peut venir d'aucun joueur) ; nul, le tirage est celui de {@link RouletteDraw#next()}.
     */
    public void tickAt(MinecraftServer server, GlobalPos pos, long now, @Nullable java.util.function.IntSupplier draw) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return;
        }
        if (now % 100L == 0L && !blockPresent(server, pos)) {
            // Le bloc a disparu sans passer par sa casse (commande, explosion) : les mises sont rendues.
            remove(server, pos);
            return;
        }
        if (entry.table.drawDue(now)) {
            int number = draw == null
                    ? dev.oneforallsurvival.casino.fairness.FairnessService.rouletteNumber(server, pos, entry.casino, entry.table)
                    : draw.getAsInt();
            RouletteTable.Round round = entry.table.close(number, now, RouletteDraw.nextSeed(), spinTicks(), resultTicks());
            entry.revealed = false;
            setDirty();
            LOGGER.info("Casino {} : roulette {} tire le {} ({} jetons mises)", entry.casino,
                    pos.pos().toShortString(), number, round.staked());
            broadcast(server, pos);
            announceSpin(server, pos, entry);
        }
        if (!entry.revealed && entry.table.phase() == RouletteTable.Phase.RESULT && !entry.table.spinning(now)) {
            // La bille est posée : les tapis ouverts peuvent maintenant lire le numéro.
            entry.revealed = true;
            broadcast(server, pos);
        }
        if (entry.table.settleDue(now)) {
            settle(server, pos, entry);
        }
        if (now % NEAR_REFRESH_TICKS == 0L && tables.containsKey(pos)) {
            announceSpin(server, pos, entry);
            announceBoard(server, pos);
        }
    }

    /** Ce que les joueurs proches ont besoin de savoir pour dessiner la roue et la bille. */
    public RouletteSpinPacket spinPacket(MinecraftServer server, GlobalPos pos) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return null;
        }
        RouletteTable table = entry.table;
        int hold = (int) resultTicks();
        int done = table.spinTicks() + hold + 1;
        long age = table.phase() == RouletteTable.Phase.RESULT ? now(server) - table.spinStart() : done;
        int winning = table.spinTicks() > 0 ? table.winning() : -1;
        return new RouletteSpinPacket(pos.pos(), winning, table.spinSeed(), (int) Math.max(0L, Math.min(done, age)),
                table.spinTicks(), hold);
    }

    private void announceSpin(MinecraftServer server, GlobalPos pos, Entry entry) {
        RouletteSpinPacket packet = null;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension().equals(pos.dimension())
                    && player.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= NEAR_RANGE * NEAR_RANGE) {
                if (packet == null) {
                    packet = spinPacket(server, pos);
                }
                RouletteSpinPacket sent = packet;
                BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), sent);
            }
        }
    }

    /** Les jetons posés et le temps avant le lancer, tels que ce joueur les reçoit ; nul si la table n'existe pas. */
    @Nullable
    public RouletteBoardPacket boardPacket(MinecraftServer server, GlobalPos pos, UUID viewer) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return null;
        }
        RouletteTable table = entry.table;
        List<RouletteBoardPacket.Chip> chips = new ArrayList<>();
        for (UUID id : table.players()) {
            int color = table.colorOf(id);
            table.betsOf(id).forEach((bet, units) -> chips.add(
                    new RouletteBoardPacket.Chip(color, bet.kind().ordinal(), bet.wireP0(), bet.wireP1(), units)));
        }
        int remaining = table.phase() == RouletteTable.Phase.BETTING ? (int) Math.max(0L, table.deadline() - now(server)) : 0;
        return new RouletteBoardPacket(pos.pos(), remaining, table.colorOf(viewer), chips);
    }

    /** Envoie les jetons de la table à tous les joueurs proches, arrivés après la mise compris. */
    private void announceBoard(MinecraftServer server, GlobalPos pos) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level().dimension().equals(pos.dimension())
                    && player.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= NEAR_RANGE * NEAR_RANGE) {
                RouletteBoardPacket packet = boardPacket(server, pos, player.getUUID());
                if (packet != null) {
                    BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
                }
            }
        }
    }

    private void settle(MinecraftServer server, GlobalPos pos, Entry entry) {
        // Avant de vider les mises : la partie est notée au livre d'équité.
        dev.oneforallsurvival.casino.fairness.FairnessService.recordRoulette(server, pos, entry.casino, entry.table);
        RouletteTable.Round round = entry.table.settle();
        entry.last.clear();
        for (RouletteTable.Share share : round.shares()) {
            entry.last.put(share.player(), new long[] {share.staked(), share.paid()});
            if (share.paid() > 0L) {
                credit(server, share.player(), share.paid());
            }
        }
        setDirty();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Optional<String> casino = accounts.displayName(entry.casino);
        if (casino.isPresent()) {
            accounts.recordRound(casino.get(), round.staked(), round.paid());
            accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(), null, "",
                    CasinoLedger.Kind.ROUND, ChipMath.price(round.paid(), CasinoConfig.chipPrice()),
                    "table " + pos.pos().toShortString() + " : n°" + round.number() + ", misé " + round.staked()
                            + ", payé " + round.paid() + " (jetons), " + round.shares().size() + " joueur(s)"));
            CasinoAlerts.evaluate(server, casino.get());
        }
        LOGGER.info("Casino {} : roulette {} payee, numero {}, mise {}, paye {}", entry.casino, pos.pos().toShortString(),
                round.number(), round.staked(), round.paid());
        broadcast(server, pos);
    }

    // ---------------------------------------------------------------------------------------------
    // Jetons rendus ou gagnés
    // ---------------------------------------------------------------------------------------------

    /** Donne ces unités en jetons (le moins possible) : dans l'inventaire du joueur en ligne, sinon gardés pour sa connexion. */
    private void credit(MinecraftServer server, UUID id, long units) {
        EnumMap<ChipValue, Long> chips = ChipMath.fewest(units);
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null && !(online instanceof FakePlayer) && online.isAlive() && online.connection != null) {
            CasinoTrade.giveChips(online, chips);
            online.sendSystemMessage(Component.translatable(MESSAGE + "paid", units));
        } else {
            EnumMap<ChipValue, Long> stored = pending.computeIfAbsent(id, k -> new EnumMap<>(ChipValue.class));
            chips.forEach((value, count) -> stored.merge(value, count, Long::sum));
        }
        setDirty();
    }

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
        if (player instanceof FakePlayer) {
            return;
        }
        RouletteTables data = get(player.server);
        EnumMap<ChipValue, Long> chips = data.pending.remove(player.getUUID());
        if (chips != null) {
            data.setDirty();
            long units = ChipMath.units(chips);
            CasinoTrade.giveChips(player, chips);
            player.sendSystemMessage(Component.translatable(MESSAGE + "paid_late", units));
        }
    }

    /** Les jetons gardés pour ce joueur absent (essais). */
    public long pendingUnits(UUID player) {
        EnumMap<ChipValue, Long> chips = pending.get(player);
        return chips == null ? 0L : ChipMath.units(chips);
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi aux joueurs qui regardent la table
    // ---------------------------------------------------------------------------------------------

    /** Envoie l'état de la table à chaque joueur dont l'écran de cette table est ouvert. */
    public void broadcast(MinecraftServer server, GlobalPos pos) {
        announceBoard(server, pos);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof RouletteMenu menu && menu.pos().equals(pos.pos())
                    && player.level().dimension().equals(pos.dimension())) {
                send(player, pos, 0);
            }
        }
    }

    public void send(ServerPlayer player, GlobalPos pos, int code) {
        RouletteStatePacket packet = stateFor(player, pos, code);
        if (packet != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    @Nullable
    public RouletteStatePacket stateFor(ServerPlayer player, GlobalPos pos, int code) {
        Entry entry = tables.get(pos);
        if (entry == null) {
            return null;
        }
        MinecraftServer server = player.server;
        long now = now(server);
        RouletteTable table = entry.table;
        List<RouletteStatePacket.Mine> mine = new ArrayList<>();
        table.betsOf(player.getUUID()).forEach((bet, units) -> mine.add(
                new RouletteStatePacket.Mine(bet.kind().ordinal(), bet.wireP0(), bet.wireP1(), units)));
        long[] last = entry.last.get(player.getUUID());
        int remaining = table.phase() == RouletteTable.Phase.IDLE ? 0 : (int) Math.max(0L, table.deadline() - now);
        // Tant que la roue tourne, le tapis ne dit pas le numéro : la bille l'annonce.
        boolean spinning = table.spinning(now);
        List<Integer> history = table.history();
        if (spinning && !history.isEmpty()) {
            history.remove(0);
        }
        return new RouletteStatePacket(pos.pos(), CasinoAccounts.get(server).displayName(entry.casino).orElse(entry.casino),
                table.phase().ordinal(), remaining, spinning ? -1 : table.winning(), history, table.min(), table.max(),
                CasinoConfig.betFloor(), CasinoConfig.betCeiling(), CasinoRules.mayOpen(player, entry.casino), mine,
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
            RouletteTable table = e.getValue().table;
            line.putLong("min", table.min());
            line.putLong("max", table.max());
            line.putString("phase", table.phase().name());
            line.putLong("deadline", table.deadline());
            line.putInt("winning", table.winning());
            line.putLong("spinStart", table.spinStart());
            line.putInt("spinSeed", table.spinSeed());
            line.putInt("spinTicks", table.spinTicks());
            line.putIntArray("history", table.history().stream().mapToInt(Integer::intValue).toArray());
            ListTag players = new ListTag();
            for (UUID id : table.players()) {
                CompoundTag p = new CompoundTag();
                p.putUUID("id", id);
                ListTag bets = new ListTag();
                table.betsOf(id).forEach((bet, units) -> {
                    CompoundTag b = new CompoundTag();
                    b.putInt("k", bet.kind().ordinal());
                    b.putInt("a", bet.wireP0());
                    b.putInt("b", bet.wireP1());
                    b.putLong("u", units);
                    bets.add(b);
                });
                p.put("bets", bets);
                p.putInt("color", table.colorOf(id));
                players.add(p);
            }
            line.put("players", players);
            list.add(line);
        }
        tag.put("tables", list);
        ListTag waiting = new ListTag();
        for (Map.Entry<UUID, EnumMap<ChipValue, Long>> e : pending.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putUUID("id", e.getKey());
            e.getValue().forEach((value, count) -> line.putLong(value.name(), count));
            waiting.add(line);
        }
        tag.put("pending", waiting);
        return tag;
    }

    public static RouletteTables load(CompoundTag tag) {
        RouletteTables out = new RouletteTables();
        for (Tag raw : tag.getList("tables", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("dim"));
            if (dimension == null || !line.contains("pos", Tag.TAG_LONG)) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(line.getLong("pos")));
            RouletteTable table = new RouletteTable(line.getLong("min"), line.getLong("max"));
            Map<UUID, Map<RouletteBet, Long>> bets = new LinkedHashMap<>();
            Map<UUID, Integer> colors = new LinkedHashMap<>();
            for (Tag p : line.getList("players", Tag.TAG_COMPOUND)) {
                CompoundTag player = (CompoundTag) p;
                if (!player.hasUUID("id")) {
                    continue;
                }
                Map<RouletteBet, Long> own = new LinkedHashMap<>();
                for (Tag b : player.getList("bets", Tag.TAG_COMPOUND)) {
                    CompoundTag bet = (CompoundTag) b;
                    RouletteBet.fromWire(bet.getInt("k"), bet.getInt("a"), bet.getInt("b"))
                            .ifPresent(parsed -> own.merge(parsed, Math.max(0L, bet.getLong("u")), Long::sum));
                }
                own.values().removeIf(units -> units <= 0L);
                bets.put(player.getUUID("id"), own);
                if (player.contains("color", Tag.TAG_INT)) {
                    colors.put(player.getUUID("id"), player.getInt("color"));
                }
            }
            RouletteTable.Phase phase;
            try {
                phase = RouletteTable.Phase.valueOf(line.getString("phase"));
            } catch (IllegalArgumentException e) {
                phase = RouletteTable.Phase.IDLE;
            }
            List<Integer> history = new ArrayList<>();
            for (int n : line.getIntArray("history")) {
                if (n >= 0 && n < RouletteBet.NUMBERS) {
                    history.add(n);
                }
            }
            table.restore(phase, line.getLong("deadline"), line.getInt("winning"), history, bets);
            colors.forEach(table::restoreColor);
            table.restoreSpin(line.getLong("spinStart"), line.getInt("spinSeed"), line.getInt("spinTicks"));
            out.tables.put(pos, new Entry(line.getString("casino"), table));
        }
        for (Tag raw : tag.getList("pending", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            if (!line.hasUUID("id")) {
                continue;
            }
            EnumMap<ChipValue, Long> chips = new EnumMap<>(ChipValue.class);
            for (ChipValue value : ChipValue.values()) {
                long count = line.getLong(value.name());
                if (count > 0L) {
                    chips.put(value, count);
                }
            }
            if (!chips.isEmpty()) {
                out.pending.put(line.getUUID("id"), chips);
            }
        }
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
                || level.getBlockState(pos.pos()).is(CasinoRegistry.ROULETTE_TABLE.get());
    }
}
