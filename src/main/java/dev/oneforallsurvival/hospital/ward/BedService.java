package dev.oneforallsurvival.hospital.ward;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.HospitalEffects;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.lying.LyingState;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.medical.ConvalescenceRules;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.MedicalEffects;
import dev.oneforallsurvival.medical.MedicalRegistry;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le lit d'hôpital (lot M6, feature 44) : un clic droit à main vide y couche (tout joueur, sans courant), et tant qu'on y
 * reste, connecté, toutes les parties du corps guérissent lentement. Un moniteur cardiaque ou une unité de tête de lit
 * alimentés à côté doublent le repos (pas les deux ensemble), une perfusion le multiplie encore par un et demi, avec un
 * plafond. La convalescence y passe deux fois plus vite. Le lit ne guérit ni fracture, ni saignement, ni infection (une partie infectée y regagne pourtant de la vie : décision de Killian, 16/12), et
 * ne relève pas un joueur à terre.
 */
public final class BedService {

    static final String KEY = "message.oneforallsurvival.bed.";
    /** Tics pendant lesquels un bonus doit tenir avant d'être annoncé (un fil coupé se vide par à-coups). */
    private static final int STABLE_TICKS = 20;

    /** Le bonus annoncé à chaque patient, et celui qui attend d'être assez stable pour l'être. */
    private static final class Shown {
        private int told;
        private int pending;
        private int since;
    }

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    private BedService() {}

    /** Branche le geste du lit. Idempotent. */
    public static void bind() {
        StationEvents.register(StationKind.BED, new BedHandler());
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Qui est allongé sur ce lit ? Vide si personne. */
    public static Optional<UUID> occupant(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return Optional.empty();
        }
        String dimension = server.dimension().location().toString();
        for (ServerPlayer player : server.getServer().getPlayerList().getPlayers()) {
            Optional<LyingState> state = LyingState.get(player);
            if (state.isPresent() && state.get().cause() == LyingService.Cause.BED && state.get().anchor().equals(pos)
                    && state.get().dimension().equals(dimension)) {
                return Optional.of(player.getUUID());
            }
        }
        return Optional.empty();
    }

    // --- Le tic ----------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Set<BlockPos> drips = new HashSet<>();
        Set<BlockPos> beeped = new HashSet<>();
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!player.isAlive()) {
                continue;
            }
            Optional<LyingState> state = LyingState.get(player);
            if (state.isPresent() && state.get().cause() == LyingService.Cause.BED) {
                tick(player, state.get().anchor(), drips, beeped);
            } else {
                leave(player);
            }
        }
    }

    private static void tick(ServerPlayer player, BlockPos bed, Set<BlockPos> drips, Set<BlockPos> beeped) {
        ServerLevel level = player.serverLevel();
        BedData data = BedData.get(player).filter(d -> d.bed().equals(bed)).orElse(BedData.start(bed));

        List<BlockPos> cells = BedCells.of(level.getBlockState(bed), bed);
        double bonusRange = HospitalConfig.bonusRange();
        double ivRange = HospitalConfig.ivRange();
        List<BlockPos> monitors = new ArrayList<>();
        List<BlockPos> stands = new ArrayList<>();
        around(level, cells, Math.max(bonusRange, ivRange), pos -> {
            StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
            if ((kind == StationKind.HEART_MONITOR || kind == StationKind.HEAD_UNIT)
                    && BonusRules.within(cells, pos, bonusRange) && PoweredRooms.isPowered(level, pos)) {
                monitors.add(pos.immutable());
            } else if (kind == StationKind.IV_STAND && BonusRules.within(cells, pos, ivRange)) {
                stands.add(pos.immutable());
            }
        });

        boolean monitor = !monitors.isEmpty();
        for (BlockPos pos : monitors) {
            PoweredRooms.supplier(level, pos).ifPresent(c -> c.declareLoad(pos, HospitalConfig.monitorLoad()));
            if (level.getGameTime() % MonitorBeep.PERIOD == 0 && beeped.add(pos)) {
                MonitorBeep.play(level, pos);
            }
        }
        boolean drip = drip(player, level, bed, stands, drips);

        double progress = data.progress()
                + WardRules.rate(monitor, drip, 1.0, HospitalConfig.monitorFactor(), HospitalConfig.ivFactor(),
                        HospitalConfig.bedMaxFactor());
        double period = HospitalConfig.bedHealSeconds() * 20.0;
        if (progress >= period) {
            progress -= period;
            healAll(player, HospitalConfig.bedHealPoints());
        }
        int extra = hasten(player, data.extra());
        new BedData(bed, progress, data.ticks() + 1, extra).put(player);
        indicate(player, monitor, drip);
    }

    /** Une perche par patient, la plus proche, et jamais deux patients sur la même. */
    private static boolean drip(ServerPlayer player, ServerLevel level, BlockPos bed, List<BlockPos> stands,
            Set<BlockPos> claimed) {
        stands.sort(Comparator.comparingDouble(pos -> pos.distSqr(bed)));
        for (BlockPos stand : stands) {
            if (!claimed.contains(stand) && PerfusionService.running(level, stand)) {
                claimed.add(stand);
                if (PerfusionService.drain(level, stand)) {
                    player.sendSystemMessage(Component.translatable(PerfusionService.KEY + "finished"));
                }
                return true;
            }
        }
        return false;
    }

    private static void around(ServerLevel level, List<BlockPos> cells, double range,
            java.util.function.Consumer<BlockPos> consumer) {
        int span = (int) Math.ceil(range);
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos cell : cells) {
            minX = Math.min(minX, cell.getX());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        int y = cells.get(0).getY();
        for (BlockPos pos : BlockPos.betweenClosed(minX - span, y - span, minZ - span, maxX + span, y + span,
                maxZ + span)) {
            if (level.isLoaded(pos) && !level.getBlockState(pos).isAir()) {
                consumer.accept(pos);
            }
        }
    }

    private static void healAll(ServerPlayer player, double points) {
        List<PartState> parts = FirstAidBody.parts(player);
        float[] current = new float[parts.size()];
        int[] max = new int[parts.size()];
        for (int i = 0; i < current.length; i++) {
            current[i] = parts.get(i).current();
            max[i] = parts.get(i).max();
        }
        float[] healed = WardRules.heal(current, max, points);
        for (int i = 0; i < current.length; i++) {
            if (healed[i] > current[i]) {
                FirstAidBody.healTo(player, parts.get(i).part(), healed[i]);
            }
        }
    }

    /**
     * La convalescence passe deux fois plus vite au lit : le jeu en décompte déjà un tic par tic, on en retire un autre,
     * par paquets d'une seconde (un envoi au client par seconde). L'effet est remplacé sans passer par son retrait.
     */
    private static int hasten(ServerPlayer player, int extra) {
        MobEffect effect = MedicalRegistry.CONVALESCENT.get();
        MobEffectInstance has = player.getEffect(effect);
        if (has == null) {
            return 0;
        }
        int waiting = extra + 1;
        if (waiting < 20) {
            return waiting;
        }
        int left = ConvalescenceRules.shortenedBy(has.getDuration(), waiting);
        if (left <= 0) {
            MedicalEffects.remove(player, effect);
        } else {
            player.forceAddEffect(new MobEffectInstance(effect, left, has.getAmplifier(), has.isAmbient(),
                    has.isVisible(), has.showIcon()), null);
        }
        return 0;
    }

    /** Les icônes du bonus, et un mot dans la barre d'action quand le bonus change (stable une seconde). */
    private static void indicate(ServerPlayer player, boolean monitor, boolean drip) {
        show(player, HospitalRegistry.MONITORED.get(), monitor);
        show(player, HospitalRegistry.PERFUSED.get(), drip);
        int bonus = (monitor ? 1 : 0) | (drip ? 2 : 0);
        Shown shown = SHOWN.computeIfAbsent(player.getUUID(), id -> new Shown());
        if (bonus != shown.pending) {
            shown.pending = bonus;
            shown.since = 0;
        } else if (bonus != shown.told && ++shown.since >= STABLE_TICKS) {
            shown.told = bonus;
            String key = switch (bonus) {
                case 1 -> "monitor";
                case 2 -> "iv";
                case 3 -> "both";
                default -> "none";
            };
            player.displayClientMessage(Component.translatable(KEY + "boost." + key), true);
        }
    }

    private static void show(ServerPlayer player, MobEffect effect, boolean wanted) {
        if (wanted) {
            if (!player.hasEffect(effect)) {
                player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, 0, false, false,
                        true));
            }
        } else if (player.hasEffect(effect)) {
            HospitalEffects.remove(player, effect);
        }
    }

    // --- Entrée, sortie --------------------------------------------------------------------------------------------

    /** Le séjour s'achève (relevé, lit cassé, appui perdu) : sa ligne au dossier, s'il a duré assez. */
    private static void leave(ServerPlayer player) {
        show(player, HospitalRegistry.MONITORED.get(), false);
        show(player, HospitalRegistry.PERFUSED.get(), false);
        SHOWN.remove(player.getUUID());
        Optional<BedData> data = BedData.get(player);
        if (data.isEmpty()) {
            return;
        }
        BedData.clear(player);
        int ticks = data.get().ticks();
        if (ticks >= HospitalConfig.bedRecordSeconds() * 20) {
            MedicalRecords.write(player, RecordText.stay(RecordText.Stamp.now(player.server), Math.max(1, ticks / 1200)));
        }
    }

    /** La mort efface le séjour : {@code PlayerPersisted} est recopié sur le joueur qui réapparaît. */
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            BedData.clear(player);
            SHOWN.remove(player.getUUID());
        }
    }

    /** Revenu allongé sur un lit qu'un autre a pris entre-temps : il se relève à côté (après {@link LyingService}). */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            LyingState.get(player).filter(state -> state.cause() == LyingService.Cause.BED).ifPresent(state -> {
                if (LyingService.isOccupied(player.serverLevel(), state.anchor(), player)) {
                    LyingService.stop(player, LyingService.Reason.LEFT);
                }
            });
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SHOWN.remove(event.getEntity().getUUID());
    }

    private static final class BedHandler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            // Main vide et debout seulement : un objet tenu ne couche personne, accroupi on se relève.
            if (LyingService.isLying(player) || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) {
                return;
            }
            if (LyingService.isOccupied(level, pos, player)) {
                player.displayClientMessage(Component.translatable(KEY + "occupied"), true);
                return;
            }
            leave(player);
            if (LyingService.lie(player, pos, LyingService.yawFor(level.getBlockState(pos), player),
                    LyingService.Cause.BED)) {
                BedData.start(pos).put(player);
                player.sendSystemMessage(Component.translatable(KEY + "rest"));
            }
        }
    }
}
