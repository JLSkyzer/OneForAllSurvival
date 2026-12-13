package dev.oneforallsurvival.hospital.xray;

import dev.oneforallsurvival.medical.DoctorAlerts;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.identity.NameVisibility;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleGate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;

/**
 * La radiographie (lot M5, tâche 4, feature 42). Le médecin clique la machine ; un patient debout devant un support à
 * moins de {@link HospitalConfig#xrayStandRange()} blocs reçoit une pose de {@link HospitalConfig#xrayPoseTicks()} ticks
 * pendant laquelle il ne doit pas bouger. La machine déclare sa charge au coffret pendant la pose seulement. Une pose
 * interrompue (patient qui s'éloigne, coupure de courant, médecin parti, bloc cassé) ne donne aucun cliché. À la fin, le
 * médecin reçoit le cliché ({@link ClicheItem}), une ligne entre au dossier du patient et ses fractures cachées lui sont
 * révélées ({@link FractureService#revealAll}).
 */
public final class XrayService {

    /** Ce que donne un clic sur la machine. */
    public enum Result { STARTED, NO_STAND, NO_PATIENT, NO_POWER, NO_ROLE, BUSY }

    /** Pourquoi une pose s'arrête avant la fin. */
    public enum Interruption { PATIENT, POWER, DOCTOR, DEVICE }

    static final String KEY = "message.oneforallsurvival.xray.";

    private static final SoundEvent START_SOUND = SoundEvents.BEACON_ACTIVATE;
    private static final SoundEvent SHOT_SOUND = SoundEvents.LIGHTNING_BOLT_IMPACT;
    private static final SoundEvent CANCEL_SOUND = SoundEvents.BEACON_DEACTIVATE;
    private static final int SPARK_PERIOD = 10;

    /** Une pose en cours : qui, où, jusqu'à quand. La machine l'identifie (une seule pose par machine). */
    private record Pose(UUID doctor, UUID patient, String dimension, BlockPos machine, BlockPos stand, long endTick) {}

    private static final Map<String, Pose> POSES = new HashMap<>();

    private XrayService() {}

    /** Branche le geste de la machine de radiographie. Idempotent. */
    public static void bindMachine() {
        StationEvents.register(StationKind.XRAY_MACHINE, new MachineHandler());
    }

    private static final class MachineHandler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            Result result = start(player, pos);
            switch (result) {
                case STARTED -> { }
                case NO_STAND -> player.sendSystemMessage(Component.translatable(KEY + "no_stand",
                        HospitalConfig.xrayStandRange()));
                case NO_PATIENT -> player.sendSystemMessage(Component.translatable(KEY + "no_patient"));
                case BUSY -> player.sendSystemMessage(Component.translatable(KEY + "busy"));
                case NO_POWER -> HospitalAccess.tell(player, HospitalAccess.Access.NO_POWER);
                case NO_ROLE -> HospitalAccess.tell(player, HospitalAccess.Access.NO_ROLE);
            }
        }
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    /** Une pose est-elle en cours sur cette machine ? */
    public static boolean isPosing(ServerLevel level, BlockPos machine) {
        return POSES.containsKey(key(level, machine));
    }

    /** Ce joueur est-il en pose, comme patient ? */
    public static boolean isPatient(UUID player) {
        return POSES.values().stream().anyMatch(p -> p.patient().equals(player));
    }

    /** Oublie toute pose (fin d'un lot d'essais, arrêt du serveur). */
    public static void reset() {
        POSES.clear();
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "@" + pos.asLong();
    }

    // --- Lancer ----------------------------------------------------------------------------------------------------

    /**
     * Lance une radiographie depuis cette machine. Dans l'ordre : le rôle, le courant, une pose déjà en cours, un support
     * à portée de la machine, un patient debout devant. Rien ne change si le résultat n'est pas {@code STARTED}.
     */
    public static Result start(ServerPlayer doctor, BlockPos machine) {
        ServerLevel level = doctor.serverLevel();
        if (!RoleGate.canDoDoctorWork(doctor)) {
            return Result.NO_ROLE;
        }
        if (StationCatalog.kindOf(level.getBlockState(machine)).orElse(null) != StationKind.XRAY_MACHINE) {
            return Result.NO_STAND;
        }
        if (!PoweredRooms.isPowered(level, machine)) {
            return Result.NO_POWER;
        }
        if (isPosing(level, machine)) {
            return Result.BUSY;
        }
        List<BlockPos> stands = standsNear(level, machine);
        if (stands.isEmpty()) {
            return Result.NO_STAND;
        }
        for (BlockPos stand : stands) {
            Optional<ServerPlayer> patient = patientAt(level, stand, doctor);
            if (patient.isPresent()) {
                begin(level, doctor, patient.get(), machine, stand);
                return Result.STARTED;
            }
        }
        return Result.NO_PATIENT;
    }

    /** Les supports de radiographie à portée de la machine, du plus proche au plus loin (chunks chargés seulement). */
    static List<BlockPos> standsNear(ServerLevel level, BlockPos machine) {
        int range = HospitalConfig.xrayStandRange();
        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    cursor.set(machine.getX() + x, machine.getY() + y, machine.getZ() + z);
                    if (!XrayRules.standInReach(machine, cursor, range) || !level.isLoaded(cursor)) {
                        continue;
                    }
                    if (StationCatalog.kindOf(level.getBlockState(cursor)).orElse(null) == StationKind.XRAY_STAND) {
                        found.add(cursor.immutable());
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(machine)));
        return found;
    }

    /** Le patient debout devant ce support : le plus proche, jamais le médecin, un mort, un joueur à terre ni un spectateur. */
    static Optional<ServerPlayer> patientAt(ServerLevel level, BlockPos stand, ServerPlayer doctor) {
        Direction facing = facingOf(level.getBlockState(stand));
        Vec3 front = Vec3.atBottomCenterOf(stand).add(facing.getStepX(), 0, facing.getStepZ());
        ServerPlayer best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ServerPlayer candidate : level.players()) {
            if (candidate == doctor || !mayBePatient(candidate)
                    || !XrayRules.patientFront(stand, facing, candidate.position(), HospitalConfig.xrayFrontRange())) {
                continue;
            }
            double distance = candidate.position().distanceToSqr(front);
            if (distance < bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean mayBePatient(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !DownedService.isDowned(player) && !isPatient(player.getUUID());
    }

    /** Le côté où le support regarde : sa propriété {@code facing} s'il en a une, le nord sinon (blocs d'essai). */
    public static Direction facingOf(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty direction && property.getName().equals("facing")
                    && state.getValue(direction).getAxis().isHorizontal()) {
                return state.getValue(direction);
            }
        }
        return Direction.NORTH;
    }

    private static void begin(ServerLevel level, ServerPlayer doctor, ServerPlayer patient, BlockPos machine,
            BlockPos stand) {
        long end = level.getGameTime() + HospitalConfig.xrayPoseTicks();
        POSES.put(key(level, machine), new Pose(doctor.getUUID(), patient.getUUID(), level.dimension().location().toString(),
                machine.immutable(), stand.immutable(), end));
        declareLoad(level, machine);
        level.playSound(null, machine, START_SOUND, SoundSource.BLOCKS, 0.6f, 1.6f);
        patient.sendSystemMessage(Component.translatable(KEY + "hold_still"));
        doctor.sendSystemMessage(Component.translatable(KEY + "posing"));
    }

    private static void declareLoad(ServerLevel level, BlockPos machine) {
        PoweredRooms.supplier(level, machine).ifPresent(cabinet -> cabinet.declareLoad(machine, HospitalConfig.xrayLoad()));
    }

    // --- La pose ---------------------------------------------------------------------------------------------------

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || POSES.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (Pose pose : new ArrayList<>(POSES.values())) {
            tick(server, pose);
        }
    }

    private static void tick(MinecraftServer server, Pose pose) {
        ServerLevel level = levelOf(server, pose.dimension());
        ServerPlayer doctor = server.getPlayerList().getPlayer(pose.doctor());
        ServerPlayer patient = server.getPlayerList().getPlayer(pose.patient());
        if (level == null) {
            POSES.remove(poseKey(pose));
            return;
        }
        Interruption why = interruption(level, pose, doctor, patient);
        if (why != null) {
            POSES.remove(poseKey(pose));
            level.playSound(null, pose.machine(), CANCEL_SOUND, SoundSource.BLOCKS, 0.6f, 1.4f);
            interrupted(doctor, patient, why);
            return;
        }
        long now = level.getGameTime();
        if (now >= pose.endTick()) {
            POSES.remove(poseKey(pose));
            complete(level, pose, doctor, patient);
            return;
        }
        declareLoad(level, pose.machine());
        if ((pose.endTick() - now) % SPARK_PERIOD == 0) {
            Vec3 at = patient.position().add(0, 1.0, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.3, 0.5, 0.3, 0.05);
        }
    }

    private static String poseKey(Pose pose) {
        return pose.dimension() + "@" + pose.machine().asLong();
    }

    private static ServerLevel levelOf(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    /** La raison d'arrêter la pose, ou nul si elle continue. */
    private static Interruption interruption(ServerLevel level, Pose pose, ServerPlayer doctor, ServerPlayer patient) {
        if (doctor == null || !doctor.isAlive() || doctor.serverLevel() != level || DownedService.isDowned(doctor)
                || doctor.distanceToSqr(Vec3.atCenterOf(pose.machine()))
                        > Math.pow(HospitalConfig.stationReach(), 2)) {
            return Interruption.DOCTOR;
        }
        HospitalAccess.Access access = HospitalAccess.check(doctor, level, pose.machine(), StationKind.XRAY_MACHINE);
        if (access == HospitalAccess.Access.NO_POWER) {
            return Interruption.POWER;
        }
        if (access == HospitalAccess.Access.NO_ROLE) {
            return Interruption.DOCTOR;
        }
        if (access != HospitalAccess.Access.OK
                || StationCatalog.kindOf(level.getBlockState(pose.stand())).orElse(null) != StationKind.XRAY_STAND) {
            return Interruption.DEVICE;
        }
        if (patient == null || !patient.isAlive() || patient.serverLevel() != level || DownedService.isDowned(patient)
                || !XrayRules.patientFront(pose.stand(), facingOf(level.getBlockState(pose.stand())), patient.position(),
                        HospitalConfig.xrayFrontRange())) {
            return Interruption.PATIENT;
        }
        return null;
    }

    private static void interrupted(ServerPlayer doctor, ServerPlayer patient, Interruption why) {
        Component message = Component.translatable(KEY + "interrupted." + why.name().toLowerCase(java.util.Locale.ROOT));
        if (doctor != null) {
            doctor.sendSystemMessage(message);
        }
        if (patient != null && why != Interruption.PATIENT) {
            patient.sendSystemMessage(message);
        }
    }

    private static void complete(ServerLevel level, Pose pose, ServerPlayer doctor, ServerPlayer patient) {
        List<XrayRules.Mark> marks = XrayRules.marks(BodyWounds.get(patient));
        // Le nom que le Tab montre (le surnom RP), jamais le compte derrière lui ; vide sous une cagoule.
        String name = NameVisibility.hidesName(patient) ? "" : DoctorAlerts.nameSeenBy(doctor, patient);
        RecordText.Stamp stamp = RecordText.Stamp.now(level.getServer());
        ClicheData data = new ClicheData(name, stamp.dayTime(), stamp.epochMillis(), marks);
        ItemStack cliche = new ItemStack(HospitalRegistry.CLICHE.get());
        data.writeTo(cliche);

        RecordText.Author author = RecordText.Author.of(doctor);
        MedicalRecords.write(patient, RecordText.xray(stamp, author.id(), author.name(), marks.size()));
        // Le cliché montre aussi ce que le blessé ne savait pas : il l'apprend maintenant, et le dossier le constate.
        FractureService.revealAll(patient);

        if (!doctor.getInventory().add(cliche)) {
            doctor.drop(cliche, false);
        }
        Vec3 at = patient.position().add(0, 1.0, 0);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, pose.machine(), SHOT_SOUND, SoundSource.BLOCKS, 0.4f, 2.0f);
        doctor.sendSystemMessage(Component.translatable(KEY + "done"));
        patient.sendSystemMessage(Component.translatable(KEY + "done_patient"));
    }
}
