package dev.oneforallsurvival.casino.slots;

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
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntUnaryOperator;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;

/**
 * Les machines à sous du serveur (cahier du casino, feature 120) : pour chacune son casino, ses bornes, sa cagnotte et son tour
 * en cours ({@link SlotMachine}). Tout vit dans les données du monde : la mise (jetons déjà sortis de l'inventaire), le tirage
 * déjà fait et la cagnotte survivent à un redémarrage, et un joueur absent au paiement retrouve ses gains à sa connexion.
 *
 * <p>Comptes du casino, comme aux autres jeux : la mise compte encore en circulation jusqu'au paiement ;
 * {@code recordRound(misé, payé)} la sort au paiement et y remet ce qui revient au joueur (le jackpot compris). La cagnotte est
 * une réserve de la machine : elle n'est pas en circulation, elle est lue par le suivi ({@link #jackpotUnits}). Rien n'entre au
 * registre global de l'économie : le casino ne crée ni ne détruit de pièces.
 */
public final class SlotMachines extends net.minecraft.world.level.saveddata.SavedData {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String KEY = "oneforallsurvival_slots";
    public static final String MESSAGE = "message.oneforallsurvival.casino.slots.";
    /** Jetons au plus de chaque valeur dans une mise. */
    public static final int MAX_CHIPS_PER_VALUE = 99;
    /** Un joueur à cette distance (en blocs) ou moins reçoit l'état de la machine, pour voir les rouleaux. */
    public static final double NEAR_RANGE = 32.0D;

    private static final SecureRandom SECURE = new SecureRandom();
    private static final IntUnaryOperator DEFAULT_SOURCE = SECURE::nextInt;
    private static volatile IntUnaryOperator source = DEFAULT_SOURCE;

    /** Ce que devient un geste du joueur à la machine. */
    public enum Outcome { DONE, NO_MACHINE, BUSY, BELOW_MIN, ABOVE_MAX, NO_CHIPS, INVALID, DENIED, BAD_LIMITS }

    public static final class Entry {
        final String casino;
        final SlotMachine machine;
        /** Pour chaque joueur, ce que son dernier tour a coûté et rapporté (affichage seulement, non gardé). */
        final Map<UUID, long[]> last = new LinkedHashMap<>();
        /** Le numéro de l'état envoyé en dernier à chaque joueur (non gardé). */
        final Map<UUID, Integer> sent = new LinkedHashMap<>();
        int version;

        Entry(String casino, SlotMachine machine) {
            this.casino = casino;
            this.machine = machine;
        }

        public String casino() {
            return casino;
        }

        public SlotMachine machine() {
            return machine;
        }

        public long[] lastOf(UUID player) {
            return last.get(player);
        }
    }

    private final Map<GlobalPos, Entry> machines = new LinkedHashMap<>();
    private final Map<UUID, EnumMap<ChipValue, Long>> pending = new LinkedHashMap<>();

    SlotMachines() {}

    public static SlotMachines get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(SlotMachines::load, SlotMachines::new, KEY);
    }

    /** Remplace le générateur du tirage (essais du serveur) ; nul remet le générateur sûr. Aucun joueur ne peut l'appeler. */
    public static void useSource(@Nullable IntUnaryOperator replacement) {
        source = replacement == null ? DEFAULT_SOURCE : replacement;
    }

    // ---------------------------------------------------------------------------------------------
    // Réglages lus de la configuration
    // ---------------------------------------------------------------------------------------------

    /** Les chances de la machine : le taux de retour de base est le taux visé moins la part qui va au jackpot. */
    public static SlotOdds currentOdds() {
        long base = CasinoConfig.slotsReturnTenThousandths() - CasinoConfig.slotsJackpotPermille() * 10L;
        return SlotOdds.forBaseReturn(Math.max(0L, base));
    }

    public static SlotMachine.Settings settings() {
        return new SlotMachine.Settings(currentOdds(), CasinoConfig.slotsJackpotPermille(), CasinoConfig.slotsJackpotSeed(),
                CasinoConfig.slotsJackpotFullStake(), CasinoConfig.slotsSpinSeconds() * 20,
                CasinoConfig.slotsResultSeconds() * 20);
    }

    /** Le taux de retour annoncé aux joueurs, jackpot compris (dix-millièmes) : celui des chances réellement choisies. */
    public static int announcedReturn() {
        return (int) Math.round((currentOdds().baseReturn() * 10_000.0D) + CasinoConfig.slotsJackpotPermille() * 10.0D);
    }

    // ---------------------------------------------------------------------------------------------
    // Les machines
    // ---------------------------------------------------------------------------------------------

    public Optional<Entry> at(GlobalPos pos) {
        return Optional.ofNullable(machines.get(pos));
    }

    public List<GlobalPos> positions() {
        return new ArrayList<>(machines.keySet());
    }

    /** Déclare une machine posée, reliée à ce casino ; une machine qui existe déjà paie d'abord son tour en cours. */
    public void register(GlobalPos pos, String casino) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (machines.containsKey(pos) && server != null) {
            remove(server, pos);
        }
        machines.put(pos, new Entry(casino, new SlotMachine(CasinoConfig.defaultMinBet(), CasinoConfig.defaultMaxBet(),
                CasinoConfig.slotsJackpotSeed())));
        setDirty();
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** La cagnotte totale des machines de ce casino, en jetons entiers (lue par le suivi du casino). */
    public static long jackpotUnits(MinecraftServer server, String casino) {
        long total = 0L;
        for (Entry entry : get(server).machines.values()) {
            if (entry.casino.equalsIgnoreCase(casino)) {
                total += entry.machine.poolUnits();
            }
        }
        return total;
    }

    /** Le nombre de machines de ce casino. */
    public static int count(MinecraftServer server, String casino) {
        int n = 0;
        for (Entry entry : get(server).machines.values()) {
            if (entry.casino.equalsIgnoreCase(casino)) {
                n++;
            }
        }
        return n;
    }

    /**
     * La machine est retirée (bloc cassé) : un tour en cours est payé selon le tirage déjà fait ; la cagnotte, qui n'a jamais
     * été en circulation, disparaît avec la machine ; le registre le note.
     */
    public void remove(MinecraftServer server, GlobalPos pos) {
        Entry entry = machines.get(pos);
        if (entry == null) {
            return;
        }
        if (entry.machine.phase() == SlotMachine.Phase.SPINNING) {
            settle(server, pos, entry);
        }
        machines.remove(pos);
        dev.oneforallsurvival.casino.fairness.FairnessData.get(server).retire(pos);
        setDirty();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        accounts.displayName(entry.casino).ifPresent(name -> accounts.note(name, new CasinoLedger.Line(
                System.currentTimeMillis(), null, "", CasinoLedger.Kind.REMOVED, 0L,
                "machine à sous " + pos.pos().toShortString() + " retirée : cagnotte de " + entry.machine.poolUnits()
                        + " jetons perdue")));
        LOGGER.info("Casino : machine a sous {} retiree, cagnotte {} jetons", pos.pos().toShortString(),
                entry.machine.poolUnits());
    }

    // ---------------------------------------------------------------------------------------------
    // Gestes du joueur
    // ---------------------------------------------------------------------------------------------

    /** Le levier : la mise est prise dans l'inventaire (jetons de 1, de 5 et de 25 donnés), le tour est tiré par le serveur. */
    public Outcome pull(ServerPlayer player, GlobalPos pos, int ones, int fives, int twentyFives) {
        Entry entry = machines.get(pos);
        if (entry == null || CasinoAccounts.get(player.server).displayName(entry.casino).isEmpty()) {
            return Outcome.NO_MACHINE;
        }
        if (ones < 0 || fives < 0 || twentyFives < 0 || ones > MAX_CHIPS_PER_VALUE || fives > MAX_CHIPS_PER_VALUE
                || twentyFives > MAX_CHIPS_PER_VALUE) {
            return Outcome.INVALID;
        }
        EnumMap<ChipValue, Long> chips = new EnumMap<>(ChipValue.class);
        if (ones > 0) {
            chips.put(ChipValue.ONE, (long) ones);
        }
        if (fives > 0) {
            chips.put(ChipValue.FIVE, (long) fives);
        }
        if (twentyFives > 0) {
            chips.put(ChipValue.TWENTY_FIVE, (long) twentyFives);
        }
        long stake = ChipMath.units(chips);
        if (stake <= 0L) {
            return Outcome.INVALID;
        }
        switch (entry.machine.check(stake)) {
            case BUSY -> {
                return Outcome.BUSY;
            }
            case BELOW_MIN -> {
                return Outcome.BELOW_MIN;
            }
            case ABOVE_MAX -> {
                return Outcome.ABOVE_MAX;
            }
            default -> { }
        }
        EnumMap<ChipValue, Long> held = CasinoTrade.held(player);
        for (Map.Entry<ChipValue, Long> need : chips.entrySet()) {
            if (held.getOrDefault(need.getKey(), 0L) < need.getValue()) {
                return Outcome.NO_CHIPS;
            }
        }
        MinecraftServer server = player.server;
        SlotMachine.Settings settings = settings();
        CasinoTrade.removeChips(player, chips);
        IntUnaryOperator random = source;
        SlotMachine.Spin spin = entry.machine.pull(player.getUUID(), stake, now(server), settings, random,
                odds -> dev.oneforallsurvival.casino.fairness.FairnessService.slotSymbols(server, pos, entry.casino,
                        player.getUUID(), odds, settings.jackpotPermille(), random));
        if (spin == null) {
            CasinoTrade.giveChips(player, chips);
            return Outcome.INVALID;
        }
        entry.last.remove(player.getUUID());
        setDirty();
        ServerLevel level = server.getLevel(pos.dimension());
        if (level != null) {
            level.playSound(null, pos.pos(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        LOGGER.info("Casino {} : machine a sous {} tiree, mise {}", entry.casino, pos.pos().toShortString(), stake);
        broadcast(server, pos);
        return Outcome.DONE;
    }

    /** Règle les bornes de la machine : un gérant du casino ou l'équipe, dans les bornes de l'équipe. */
    public Outcome setLimits(ServerPlayer player, GlobalPos pos, long min, long max) {
        Entry entry = machines.get(pos);
        if (entry == null) {
            return Outcome.NO_MACHINE;
        }
        if (!CasinoRules.mayOpen(player, entry.casino)) {
            return Outcome.DENIED;
        }
        if (min < CasinoConfig.betFloor() || max > CasinoConfig.betCeiling() || min > max) {
            return Outcome.BAD_LIMITS;
        }
        entry.machine.setLimits(min, max);
        setDirty();
        broadcast(player.server, pos);
        return Outcome.DONE;
    }

    // ---------------------------------------------------------------------------------------------
    // Le temps : fin du tour, paiement
    // ---------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        SlotMachines data = get(server);
        if (!data.machines.isEmpty()) {
            data.tick(server, now(server));
        }
    }

    /** Les paiements dus à ce tic (appelé par le tic du serveur, et par les essais). */
    public void tick(MinecraftServer server, long now) {
        for (GlobalPos pos : new ArrayList<>(machines.keySet())) {
            tickAt(server, pos, now);
        }
    }

    /** Ce qui est dû à une seule machine à l'heure {@code now} : le paiement, l'état aux joueurs proches. */
    public void tickAt(MinecraftServer server, GlobalPos pos, long now) {
        Entry entry = machines.get(pos);
        if (entry == null) {
            return;
        }
        if (now % 100L == 0L && !blockPresent(server, pos)) {
            // Le bloc a disparu sans passer par sa casse (commande, explosion) : le tour est payé, la machine retirée.
            remove(server, pos);
            return;
        }
        if (entry.machine.settleDue(now)) {
            settle(server, pos, entry);
        }
        if (now % 10L == 0L) {
            refreshNear(server, pos, entry);
        }
    }

    private void settle(MinecraftServer server, GlobalPos pos, Entry entry) {
        SlotMachine.Settlement done = entry.machine.settle();
        if (done == null) {
            return;
        }
        entry.last.clear();
        entry.last.put(done.player(), new long[] {done.staked(), done.paid()});
        dev.oneforallsurvival.casino.fairness.FairnessService.recordSlots(server, pos, entry.casino, done);
        if (done.paid() > 0L) {
            CasinoPayouts.credit(server, done.player(), done.paid(), pending, MESSAGE);
        }
        setDirty();
        CasinoAccounts accounts = CasinoAccounts.get(server);
        Optional<String> casino = accounts.displayName(entry.casino);
        String shown = done.symbols()[0].key() + " " + done.symbols()[1].key() + " " + done.symbols()[2].key();
        if (casino.isPresent()) {
            accounts.recordRound(casino.get(), done.staked(), done.paid());
            accounts.note(casino.get(), new CasinoLedger.Line(System.currentTimeMillis(), null, "",
                    CasinoLedger.Kind.ROUND, dev.oneforallsurvival.casino.ChipMath.price(done.paid(),
                            CasinoConfig.chipPrice()),
                    "machine à sous " + pos.pos().toShortString() + " : " + shown + ", misé " + done.staked() + ", payé "
                            + done.paid() + " (jetons)" + (done.jackpot() ? ", JACKPOT" : "")
                            + ", cagnotte " + entry.machine.poolUnits()));
            CasinoAlerts.evaluate(server, casino.get());
        }
        ServerLevel level = server.getLevel(pos.dimension());
        if (level != null && done.paid() > 0L) {
            level.playSound(null, pos.pos(), done.jackpot() ? SoundEvents.PLAYER_LEVELUP : SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        LOGGER.info("Casino {} : machine a sous {} paye, {}, mise {}, paye {}{}", entry.casino, pos.pos().toShortString(),
                shown, done.staked(), done.paid(), done.jackpot() ? " JACKPOT" : "");
        broadcast(server, pos);
    }

    // ---------------------------------------------------------------------------------------------
    // Jetons gagnés
    // ---------------------------------------------------------------------------------------------

    /** À la connexion : les gains gardés pendant l'absence. */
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
        SlotMachines data = get(player.server);
        if (CasinoPayouts.deliver(player, data.pending, MESSAGE) > 0L) {
            data.setDirty();
        }
    }

    /** Les jetons gardés pour ce joueur absent (essais). */
    public long pendingUnits(UUID player) {
        return CasinoPayouts.pendingUnits(pending, player);
    }

    // ---------------------------------------------------------------------------------------------
    // Envoi aux joueurs qui regardent la machine
    // ---------------------------------------------------------------------------------------------

    private static boolean interested(ServerPlayer player, GlobalPos pos) {
        if (!player.level().dimension().equals(pos.dimension())) {
            return false;
        }
        if (player.containerMenu instanceof SlotMenu menu && menu.pos().equals(pos.pos())) {
            return true;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos.pos())) <= NEAR_RANGE * NEAR_RANGE;
    }

    /** L'état de la machine a changé : il part à chaque joueur à portée ou qui en a l'écran ouvert. */
    public void broadcast(MinecraftServer server, GlobalPos pos) {
        Entry entry = machines.get(pos);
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
        SlotStatePacket packet = stateFor(player, pos, code);
        if (packet != null) {
            BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    @Nullable
    public SlotStatePacket stateFor(ServerPlayer player, GlobalPos pos, int code) {
        Entry entry = machines.get(pos);
        if (entry == null) {
            return null;
        }
        MinecraftServer server = player.server;
        SlotMachine machine = entry.machine;
        SlotMachine.Spin spin = machine.spin();
        int[] stops = spin == null ? machine.lastStops() : spin.stops();
        long[] last = entry.last.get(player.getUUID());
        return new SlotStatePacket(pos.pos(), CasinoAccounts.get(server).displayName(entry.casino).orElse(entry.casino),
                spin == null ? -1 : (int) Math.max(0L, now(server) - spin.startedAt()),
                spin == null ? 0 : spin.spinTicks(), spin == null ? 0 : spin.resultTicks(), stops,
                spin != null && spin.jackpot(), spin == null ? 0 : spin.multiple(), spin == null ? 0L : spin.stake(),
                spin == null ? 0L : spin.paid(), spin != null && spin.player().equals(player.getUUID()),
                machine.poolUnits(), machine.min(), machine.max(), CasinoConfig.betFloor(), CasinoConfig.betCeiling(),
                CasinoConfig.slotsJackpotFullStake(), CasinoRules.mayOpen(player, entry.casino),
                last == null ? -1L : last[0], last == null ? -1L : last[1], announcedReturn(), code);
    }

    // ---------------------------------------------------------------------------------------------
    // Sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<GlobalPos, Entry> e : machines.entrySet()) {
            CompoundTag line = new CompoundTag();
            line.putString("dim", e.getKey().dimension().location().toString());
            line.putLong("pos", e.getKey().pos().asLong());
            line.putString("casino", e.getValue().casino);
            line.put("machine", e.getValue().machine.toTag());
            list.add(line);
        }
        tag.put("machines", list);
        tag.put("pending", CasinoPayouts.save(pending));
        return tag;
    }

    public static SlotMachines load(CompoundTag tag) {
        SlotMachines out = new SlotMachines();
        for (Tag raw : tag.getList("machines", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) raw;
            ResourceLocation dimension = ResourceLocation.tryParse(line.getString("dim"));
            if (dimension == null || !line.contains("pos", Tag.TAG_LONG)) {
                continue;
            }
            GlobalPos pos = GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension),
                    BlockPos.of(line.getLong("pos")));
            out.machines.put(pos, new Entry(line.getString("casino"), SlotMachine.fromTag(line.getCompound("machine"),
                    CasinoConfig.defaultMinBet(), CasinoConfig.defaultMaxBet(), CasinoConfig.slotsJackpotSeed())));
        }
        CasinoPayouts.load(tag.getList("pending", Tag.TAG_COMPOUND), out.pending);
        return out;
    }

    /** Pour les essais : la machine posée en {@code pos}, si elle est notée. */
    public static Optional<Entry> find(ServerLevel level, BlockPos pos) {
        return get(level.getServer()).at(GlobalPos.of(level.dimension(), pos));
    }

    /** Le bloc d'une machine est-il toujours là ? Vrai si la zone n'est pas chargée (on ne retire jamais sur un doute). */
    public static boolean blockPresent(MinecraftServer server, GlobalPos pos) {
        ServerLevel level = server.getLevel(pos.dimension());
        return level == null || !level.isLoaded(pos.pos())
                || level.getBlockState(pos.pos()).is(CasinoRegistry.SLOT_MACHINE.get());
    }
}
