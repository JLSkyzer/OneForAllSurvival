package dev.oneforallsurvival.hospital.surgery;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.lying.HospitalEffects;
import dev.oneforallsurvival.hospital.lying.LyingService;
import dev.oneforallsurvival.hospital.lying.LyingState;
import dev.oneforallsurvival.hospital.power.PoweredRooms;
import dev.oneforallsurvival.hospital.station.HospitalAccess;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationEvents;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.hospital.sterile.Sterility;
import dev.oneforallsurvival.medical.BleedingService;
import dev.oneforallsurvival.medical.BodyWounds;
import dev.oneforallsurvival.medical.DoctorAlerts;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.medical.FirstAidBody;
import dev.oneforallsurvival.medical.FractureService;
import dev.oneforallsurvival.medical.InfectionService;
import dev.oneforallsurvival.medical.MedicalConfig;
import dev.oneforallsurvival.medical.WoundKind;
import dev.oneforallsurvival.medical.WoundsService;
import dev.oneforallsurvival.medical.record.MedicalRecords;
import dev.oneforallsurvival.medical.record.RecordText;
import dev.oneforallsurvival.role.RoleGate;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * L'opération (lot M5, tâche 9, feature 41). Le patient s'allonge sur la table (ou, à terre, un médecin accroupi l'y
 * place d'office) ; le médecin clique la machine d'anesthésie alimentée à côté de la table ; le patient accepte
 * (sauf s'il était à terre) et s'endort ; le médecin présente les instruments dans l'ordre du type d'opération.
 *
 * <p>Le patient ne meurt jamais : un mauvais instrument coûte de la vie jusqu'au plancher des blessés, pas plus. Une
 * coupure de courant suspend (les instruments ne comptent plus) sans abandonner ; l'opération s'abandonne quand le
 * médecin manque {@code operationAbandonSeconds}, quand la table disparaît, quand le patient part, ou après
 * {@code anaesthesiaMaxSecondsNoPower} sans courant. Le patient se réveille toujours : la marque {@value #SURGERY_KEY}
 * de ses données le fait réveiller à la connexion (ou au contrôle périodique) si le serveur a perdu l'opération.
 */
public final class OperationService {

    /** Ce que donne une proposition d'opération. */
    public enum Result {
        OFFERED, STARTED, NO_ROLE, SELF, NO_PATIENT, NO_TABLE, NO_MACHINE, NO_POWER, TOO_FAR, NOT_NEEDED, BUSY
    }

    /** Pourquoi une opération s'arrête avant la fin. */
    public enum Abandon { DOCTOR, POWER, TABLE, PATIENT, IDLE }

    /** Marque persistante du joueur endormi par une opération. */
    public static final String SURGERY_KEY = "oneforallsurvival_surgery";

    static final String KEY = "message.oneforallsurvival.operation.";
    private static final int GUARD_PERIOD = 20;
    /**
     * Un clic droit sur le patient ou sur un bloc arrive au serveur en deux gestes (interaction, puis « utiliser »), et
     * le bouton tenu les répète tous les 4 ticks : le même objet présenté dans cet intervalle ne compte qu'une fois.
     */
    private static final int REPEAT_TICKS = 6;
    /** Rythme du bip de la machine d'anesthésie pendant qu'une opération tourne. */
    private static final int BEEP_TICKS = 60;

    private static final class Operation {
        final UUID doctor;
        final UUID patient;
        final String dimension;
        final BlockPos table;
        final BlockPos machine;
        final OperationType type;
        final EnumPlayerPart part;
        int done;
        int mistakes;
        int absent;
        int unpowered;
        int poweredTicks;
        boolean dirty;
        /** Ticks sous courant sans qu'aucun instrument ne soit présenté. */
        int idle;
        ResourceLocation lastItem;
        int lastTick;

        Operation(UUID doctor, UUID patient, String dimension, BlockPos table, BlockPos machine, OperationType type,
                EnumPlayerPart part) {
            this.doctor = doctor;
            this.patient = patient;
            this.dimension = dimension;
            this.table = table;
            this.machine = machine;
            this.type = type;
            this.part = part;
        }

        boolean suspended() {
            return unpowered > 0;
        }
    }

    /** Une proposition en attente de la réponse du patient. */
    private record Offer(UUID doctor, UUID patient, String dimension, BlockPos table, OperationType type,
            long expires) {}

    /** Les opérations en cours, par table. */
    private static final Map<String, Operation> OPERATIONS = new HashMap<>();
    /** Les propositions, par patient. */
    private static final Map<UUID, Offer> OFFERS = new HashMap<>();
    /** Les blessés à terre placés d'office sur une table : pas de consentement à demander. */
    private static final Map<UUID, BlockPos> FORCED = new HashMap<>();

    /** Pour les essais : remplace les délais du serveur (en tics), ou nul pour les réglages. */
    private static Integer forcedAbandonTicks;
    private static Integer forcedUnpoweredTicks;
    private static Integer forcedIdleTicks;

    private OperationService() {}

    /** Pour les essais : remplace le délai sans geste (en tics), ou nul pour le réglage. */
    public static void useIdleTimeout(Integer ticks) {
        forcedIdleTicks = ticks;
    }

    private static int maxIdleTicks() {
        return forcedIdleTicks != null ? forcedIdleTicks : HospitalConfig.operationIdleSeconds() * 20;
    }

    public static void useTimeouts(Integer abandonTicks, Integer unpoweredTicks) {
        forcedAbandonTicks = abandonTicks;
        forcedUnpoweredTicks = unpoweredTicks;
    }

    private static int abandonTicks() {
        return forcedAbandonTicks != null ? forcedAbandonTicks : HospitalConfig.operationAbandonSeconds() * 20;
    }

    private static int maxUnpoweredTicks() {
        return forcedUnpoweredTicks != null ? forcedUnpoweredTicks
                : HospitalConfig.anaesthesiaMaxSecondsNoPower() * 20;
    }

    /** Branche le geste de la machine d'anesthésie. Idempotent. */
    public static void bindMachine() {
        StationEvents.register(StationKind.ANAESTHETIC, new MachineHandler());
    }

    private static final class MachineHandler implements StationEvents.Handler {
        @Override
        public void use(ServerPlayer player, ServerLevel level, BlockPos pos, StationKind kind) {
            begin(player, pos);
        }
    }

    // --- Lecture ---------------------------------------------------------------------------------------------------

    private static String key(String dimension, BlockPos table) {
        return dimension + "@" + table.asLong();
    }

    private static String dimensionOf(ServerLevel level) {
        return level.dimension().location().toString();
    }

    private static Optional<Operation> byDoctor(UUID doctor) {
        return OPERATIONS.values().stream().filter(o -> o.doctor.equals(doctor)).findFirst();
    }

    private static Optional<Operation> byPatient(UUID patient) {
        return OPERATIONS.values().stream().filter(o -> o.patient.equals(patient)).findFirst();
    }

    /** Ce médecin opère-t-il ? */
    public static boolean isOperating(UUID doctor) {
        return byDoctor(doctor).isPresent();
    }

    /** Ce patient est-il en cours d'opération ? */
    public static boolean isPatient(UUID patient) {
        return byPatient(patient).isPresent();
    }

    /** Une proposition attend-elle la réponse de ce patient ? */
    public static boolean isOffered(UUID patient) {
        return OFFERS.containsKey(patient);
    }

    /** Le nombre d'étapes faites pour ce patient, ou -1 s'il n'est pas opéré. */
    public static int stepsDone(UUID patient) {
        return byPatient(patient).map(o -> o.done).orElse(-1);
    }

    /** Oublie tout (fin d'un lot d'essais, arrêt du serveur). Les patients endormis sont réveillés par leur marque. */
    public static void reset() {
        OPERATIONS.clear();
        OFFERS.clear();
        FORCED.clear();
        useTimeouts(null, null);
        useIdleTimeout(null);
    }

    // --- Proposer --------------------------------------------------------------------------------------------------

    /** Les stations de ce genre à portée d'anesthésie de {@code from}, de la plus proche à la plus loin. */
    private static List<BlockPos> stationsNear(ServerLevel level, BlockPos from, StationKind wanted) {
        int range = HospitalConfig.anesthesiaRange();
        List<BlockPos> found = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -range; x <= range; x++) {
            for (int y = -range; y <= range; y++) {
                for (int z = -range; z <= range; z++) {
                    cursor.set(from.getX() + x, from.getY() + y, from.getZ() + z);
                    if (cursor.distSqr(from) > (double) range * range || !level.isLoaded(cursor)) {
                        continue;
                    }
                    if (StationCatalog.kindOf(level.getBlockState(cursor)).orElse(null) == wanted) {
                        found.add(cursor.immutable());
                    }
                }
            }
        }
        found.sort(Comparator.comparingDouble(p -> p.distSqr(from)));
        return found;
    }

    /** Le joueur allongé sur cette table, s'il y en a un. */
    private static Optional<ServerPlayer> lyingOn(ServerLevel level, BlockPos table) {
        for (ServerPlayer player : level.players()) {
            if (isOnTable(player, dimensionOf(level), table)) {
                return Optional.of(player);
            }
        }
        return Optional.empty();
    }

    private static boolean isOnTable(ServerPlayer player, String dimension, BlockPos table) {
        return LyingState.get(player).map(s -> s.cause() == LyingService.Cause.TABLE && s.anchor().equals(table)
                && s.dimension().equals(dimension)).orElse(false);
    }

    /** Le clic du médecin sur la machine : la fiche de son opération, ou une proposition à qui est sur la table. */
    static void begin(ServerPlayer doctor, BlockPos machine) {
        Optional<Operation> mine = byDoctor(doctor.getUUID());
        if (mine.isPresent()) {
            mine.get().idle = 0;
            send(doctor, state(doctor, mine.get(), true));
            return;
        }
        ServerLevel level = doctor.serverLevel();
        ServerPlayer patient = null;
        for (BlockPos table : stationsNear(level, machine, StationKind.OPERATING_TABLE)) {
            patient = lyingOn(level, table).filter(p -> p != doctor).orElse(null);
            if (patient != null) {
                break;
            }
        }
        if (patient == null) {
            tell(doctor, Result.NO_PATIENT);
            return;
        }
        List<OperationRules.Need> needs = OperationRules.needed(BodyWounds.get(patient), OperationTypes.all());
        if (needs.isEmpty()) {
            tell(doctor, Result.NOT_NEEDED);
            return;
        }
        tell(doctor, offer(doctor, patient, needs.get(0).type()));
    }

    private static void tell(ServerPlayer doctor, Result result) {
        switch (result) {
            case OFFERED, STARTED -> { }
            case NO_ROLE -> HospitalAccess.tell(doctor, HospitalAccess.Access.NO_ROLE);
            case NO_POWER -> HospitalAccess.tell(doctor, HospitalAccess.Access.NO_POWER);
            default -> doctor.sendSystemMessage(
                    Component.translatable(KEY + result.name().toLowerCase(Locale.ROOT)));
        }
    }

    /**
     * Propose cette opération à ce patient allongé sur une table. Le serveur revérifie tout : rôle, patient sur une table,
     * médecin à portée, table libre, blessure à traiter, machine d'anesthésie alimentée à portée. Un blessé placé
     * d'office est endormi sans qu'on lui demande rien ({@code STARTED}) ; sinon le patient reçoit la proposition
     * ({@code OFFERED}).
     */
    public static Result offer(ServerPlayer doctor, ServerPlayer patient, OperationType type) {
        if (doctor == patient) {
            return Result.SELF;
        }
        Checked checked = check(doctor, patient, type);
        if (checked.refusal != null) {
            return checked.refusal;
        }
        BlockPos table = checked.table;
        ServerLevel level = doctor.serverLevel();
        long now = level.getServer().overworld().getGameTime();
        boolean otherDoctor = OFFERS.values().stream().anyMatch(o -> o.table.equals(table)
                && o.dimension.equals(dimensionOf(level)) && !o.doctor.equals(doctor.getUUID()) && o.expires > now);
        if (otherDoctor) {
            return Result.BUSY;
        }
        if (table.equals(FORCED.get(patient.getUUID()))) {
            start(doctor, patient, checked);
            return Result.STARTED;
        }
        int seconds = Math.max(1, abandonTicks() / 20);
        OFFERS.put(patient.getUUID(), new Offer(doctor.getUUID(), patient.getUUID(), dimensionOf(level), table, type,
                now + abandonTicks()));
        send(patient, new OperationPackets.Offer(DoctorAlerts.nameSeenBy(patient, doctor), type.nameKey(), seconds));
        patient.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.8f, 1.0f);
        doctor.sendSystemMessage(Component.translatable(KEY + "offered", DoctorAlerts.nameSeenBy(doctor, patient),
                Component.translatable(type.nameKey())));
        return Result.OFFERED;
    }

    /** Une opération possible (table, machine, partie), ou la raison de son refus. */
    private record Checked(Result refusal, BlockPos table, BlockPos machine, OperationRules.Need need) {
        static Checked no(Result refusal) {
            return new Checked(refusal, null, null, null);
        }
    }

    private static Checked check(ServerPlayer doctor, ServerPlayer patient, OperationType type) {
        ServerLevel level = doctor.serverLevel();
        if (!RoleGate.canDoDoctorWork(doctor) || DownedService.isDowned(doctor) || !doctor.isAlive()) {
            return Checked.no(Result.NO_ROLE);
        }
        Optional<LyingState> lying = LyingState.get(patient);
        if (patient.serverLevel() != level || !patient.isAlive() || lying.isEmpty()
                || lying.get().cause() != LyingService.Cause.TABLE) {
            return Checked.no(Result.NO_PATIENT);
        }
        BlockPos table = lying.get().anchor();
        if (!level.isLoaded(table)
                || StationCatalog.kindOf(level.getBlockState(table)).orElse(null) != StationKind.OPERATING_TABLE) {
            return Checked.no(Result.NO_TABLE);
        }
        if (!inReach(doctor, table)) {
            return Checked.no(Result.TOO_FAR);
        }
        if (OPERATIONS.containsKey(key(dimensionOf(level), table)) || byDoctor(doctor.getUUID()).isPresent()
                || LyingService.isAnaesthetised(patient)) {
            return Checked.no(Result.BUSY);
        }
        List<OperationRules.Need> needs = OperationRules.needed(BodyWounds.get(patient), List.of(type));
        if (needs.isEmpty()) {
            return Checked.no(Result.NOT_NEEDED);
        }
        List<BlockPos> machines = stationsNear(level, table, StationKind.ANAESTHETIC);
        if (machines.isEmpty()) {
            return Checked.no(Result.NO_MACHINE);
        }
        Optional<BlockPos> powered = machines.stream().filter(m -> PoweredRooms.isPowered(level, m)).findFirst();
        if (powered.isEmpty()) {
            return Checked.no(Result.NO_POWER);
        }
        return new Checked(null, table, powered.get(), needs.get(0));
    }

    private static boolean inReach(ServerPlayer doctor, BlockPos table) {
        double reach = HospitalConfig.operationReach();
        return doctor.position().distanceToSqr(Vec3.atCenterOf(table)) <= reach * reach;
    }

    /** La réponse du patient. Faux quand aucune proposition ne l'attendait (paquet inattendu) : rien ne change. */
    public static boolean consent(ServerPlayer patient, boolean accepted) {
        Offer offer = OFFERS.remove(patient.getUUID());
        if (offer == null || offer.expires <= patient.server.overworld().getGameTime()) {
            return false;
        }
        ServerPlayer doctor = patient.server.getPlayerList().getPlayer(offer.doctor);
        if (doctor == null) {
            return false;
        }
        if (!accepted) {
            doctor.sendSystemMessage(Component.translatable(KEY + "refused", DoctorAlerts.nameSeenBy(doctor, patient)));
            return true;
        }
        Checked checked = check(doctor, patient, offer.type);
        if (checked.refusal != null || !checked.table.equals(offer.table)) {
            doctor.sendSystemMessage(Component.translatable(KEY + "no_longer"));
            patient.sendSystemMessage(Component.translatable(KEY + "no_longer"));
            return false;
        }
        start(doctor, patient, checked);
        return true;
    }

    private static void start(ServerPlayer doctor, ServerPlayer patient, Checked checked) {
        ServerLevel level = doctor.serverLevel();
        OperationType type = checked.need.type();
        Operation op = new Operation(doctor.getUUID(), patient.getUUID(), dimensionOf(level), checked.table,
                checked.machine, type, checked.need.part());
        OPERATIONS.put(key(op.dimension, op.table), op);
        OFFERS.values().removeIf(o -> o.table.equals(op.table) && o.dimension.equals(op.dimension));
        FORCED.remove(patient.getUUID());
        mark(patient, true);
        patient.addEffect(new MobEffectInstance(HospitalRegistry.ANAESTHETISED.get(),
                MobEffectInstance.INFINITE_DURATION, 0, false, false, true));
        patient.closeContainer();
        declareLoad(level, op);
        level.playSound(null, op.machine, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.8f, 0.6f);
        patient.sendSystemMessage(Component.translatable(KEY + "asleep"));
        doctor.sendSystemMessage(Component.translatable(KEY + "started", Component.translatable(type.nameKey())));
        send(doctor, state(doctor, op, true));
    }

    // --- Placer d'office -------------------------------------------------------------------------------------------

    /**
     * Un médecin accroupi, main vide, sur la table : le blessé à terre le plus proche (à {@code operationReach}) est
     * relevé par ce médecin et couché sur elle, et s'endormira sans qu'on lui demande rien.
     */
    public static boolean placeDowned(ServerPlayer doctor, ServerLevel level, BlockPos table) {
        if (!RoleGate.canDoDoctorWork(doctor) || DownedService.isDowned(doctor)) {
            return false;
        }
        double reach = HospitalConfig.operationReach();
        Vec3 center = Vec3.atCenterOf(table);
        ServerPlayer patient = level.players().stream()
                .filter(p -> p != doctor && p.isAlive() && DownedService.isDowned(p)
                        && p.position().distanceToSqr(center) <= reach * reach)
                .min(Comparator.comparingDouble(p -> p.position().distanceToSqr(center))).orElse(null);
        if (patient == null) {
            doctor.sendSystemMessage(Component.translatable(KEY + "no_downed"));
            return false;
        }
        if (LyingService.isOccupied(level, table, patient)) {
            doctor.sendSystemMessage(Component.translatable("message.oneforallsurvival.lying.occupied"));
            return false;
        }
        DownedService.revive(patient, DownedService.Revival.DOCTOR, doctor);
        if (!LyingService.lie(patient, table, LyingService.yawFor(level.getBlockState(table), patient),
                LyingService.Cause.TABLE)) {
            return false;
        }
        FORCED.put(patient.getUUID(), table.immutable());
        doctor.sendSystemMessage(Component.translatable(KEY + "placed", DoctorAlerts.nameSeenBy(doctor, patient)));
        return true;
    }

    // --- Les instruments -------------------------------------------------------------------------------------------

    /**
     * Le médecin présente cet objet à l'opération qu'il mène. Faux si le geste ne la concerne pas (il n'opère pas, ou
     * l'objet n'est ni un instrument ni l'objet d'une étape) : le clic garde alors son sens ordinaire.
     */
    public static boolean useInstrument(ServerPlayer doctor, ItemStack stack) {
        Operation op = byDoctor(doctor.getUUID()).orElse(null);
        if (op == null || stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!Sterility.isInstrument(stack) && !OperationTypes.usesItem(id) && !op.type.steps().contains(id)) {
            return false;
        }
        int now = doctor.server.getTickCount();
        boolean repeat = id.equals(op.lastItem) && now - op.lastTick <= REPEAT_TICKS;
        op.lastItem = id;
        op.lastTick = now;
        if (repeat) {
            return true;
        }
        ServerPlayer patient = doctor.server.getPlayerList().getPlayer(op.patient);
        ServerLevel level = doctor.serverLevel();
        if (patient == null || !dimensionOf(level).equals(op.dimension)) {
            return false;
        }
        if (!inReach(doctor, op.table) || !RoleGate.canDoDoctorWork(doctor) || DownedService.isDowned(doctor)) {
            doctor.displayClientMessage(Component.translatable(KEY + "too_far"), true);
            return true;
        }
        if (op.suspended() || !powered(level, op)) {
            doctor.displayClientMessage(Component.translatable(KEY + "suspended_step"), true);
            return true;
        }
        op.idle = 0;
        int index = op.done;
        OperationRules.StepResult result = OperationRules.step(op.type, index, id);
        // L'instrument compte comme il était avant de servir, puis il est sale, réussi ou non (C12).
        op.dirty |= Sterility.isDirty(stack);
        soil(doctor, stack);
        switch (result) {
            case RIGHT, DONE -> {
                op.done++;
                level.playSound(null, op.table, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5f, 1.6f);
            }
            case WRONG -> {
                op.mistakes++;
                hurt(patient, op.type);
                level.playSound(null, op.table, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.PLAYERS, 0.8f, 0.7f);
                doctor.displayClientMessage(Component.translatable(KEY + "wrong"), true);
            }
            case NOT_AN_INSTRUMENT -> { }
        }
        send(doctor, new OperationPackets.Step(index, result, id));
        if (result == OperationRules.StepResult.DONE) {
            complete(doctor, patient, op);
        } else {
            send(doctor, state(doctor, op, false));
        }
        return true;
    }

    /** Salit l'exemplaire employé : d'une pile de plusieurs, un seul passe sale. */
    private static void soil(ServerPlayer doctor, ItemStack stack) {
        if (!Sterility.isInstrument(stack) || Sterility.isDirty(stack)) {
            return;
        }
        if (stack.getCount() == 1) {
            Sterility.markDirty(stack);
            return;
        }
        ItemStack one = stack.split(1);
        Sterility.markDirty(one);
        if (!doctor.getInventory().add(one)) {
            doctor.drop(one, false);
        }
    }

    /**
     * Le prix d'un mauvais instrument : à la partie la plus touchée qui peut encore perdre, par la source du saignement de
     * cette partie, donc jamais sous le plancher des blessés.
     */
    private static void hurt(ServerPlayer patient, OperationType type) {
        float limbFloor = MedicalConfig.criticalLimbFloor();
        Optional<EnumPlayerPart> part = OperationRules.worstPart(FirstAidBody.parts(patient), limbFloor);
        if (part.isEmpty()) {
            return;
        }
        float wrong = type.wrongCost() != null ? type.wrongCost() : (float) HospitalConfig.operationWrongCost();
        float cost = OperationRules.cost(FirstAidBody.part(patient, part.get()).orElseThrow().current(),
                OperationRules.floorOf(part.get(), limbFloor), wrong);
        if (cost > 0f) {
            BleedingService.drain(patient, part.get(), BleedingService.damageType(part.get()), cost);
        }
    }

    private static void complete(ServerPlayer doctor, ServerPlayer patient, Operation op) {
        OPERATIONS.remove(key(op.dimension, op.table));
        switch (op.type.treats()) {
            case INTERNAL_BLEEDING -> WoundsService.cure(patient,
                    w -> w.part() == op.part && w.kind() == WoundKind.BLEED_INTERNAL);
            case OPEN_FRACTURE -> FractureService.close(patient, op.part);
            case SEVERE_INFECTION -> InfectionService.cure(patient, op.part);
        }
        RecordText.Author author = RecordText.Author.of(doctor);
        MedicalRecords.write(patient, RecordText.operation(RecordText.Stamp.now(patient.server), author.id(),
                author.name(), op.type.treats().key(), op.part.name().toLowerCase(Locale.ROOT)));
        // Une opération est une plaie ouverte : mains sales ou instruments sales, elle peut s'infecter (43).
        InfectionService.onTreatedOpenWound(doctor, patient, op.part, op.dirty);
        wake(patient);
        doctor.serverLevel().playSound(null, op.table, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8f, 1.2f);
        doctor.sendSystemMessage(Component.translatable(KEY + "done", Component.translatable(op.type.nameKey())));
        send(doctor, OperationPackets.State.closed());
    }

    // --- Se réveiller ----------------------------------------------------------------------------------------------

    /** Le patient se réveille : plus d'anesthésie, debout à côté de la table, en convalescence. */
    private static void wake(ServerPlayer patient) {
        mark(patient, false);
        HospitalEffects.remove(patient, HospitalRegistry.ANAESTHETISED.get());
        LyingService.stop(patient, LyingService.Reason.ENDED);
        if (patient.isAlive()) {
            DownedService.giveConvalescence(patient);
            patient.sendSystemMessage(Component.translatable(KEY + "woke"));
        }
    }

    private static void abandon(MinecraftServer server, Operation op, Abandon why) {
        OPERATIONS.remove(key(op.dimension, op.table));
        ServerPlayer patient = server.getPlayerList().getPlayer(op.patient);
        ServerPlayer doctor = server.getPlayerList().getPlayer(op.doctor);
        Component message = Component.translatable(KEY + "abandoned." + why.name().toLowerCase(Locale.ROOT));
        if (patient != null) {
            wake(patient);
            patient.sendSystemMessage(message);
        }
        if (doctor != null) {
            doctor.sendSystemMessage(message);
            send(doctor, OperationPackets.State.closed());
        }
    }

    private static void mark(ServerPlayer patient, boolean asleep) {
        CompoundTag persisted = patient.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (asleep) {
            persisted.putBoolean(SURGERY_KEY, true);
        } else {
            persisted.remove(SURGERY_KEY);
        }
        patient.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static boolean marked(ServerPlayer patient) {
        return patient.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(SURGERY_KEY);
    }

    /** Un patient endormi par une opération que le serveur ne mène plus (arrêt, déconnexion) se réveille. */
    private static void guard(ServerPlayer patient) {
        if (marked(patient) && patient.isAlive() && byPatient(patient.getUUID()).isEmpty()) {
            wake(patient);
        }
    }

    // --- Le temps --------------------------------------------------------------------------------------------------

    private static boolean powered(ServerLevel level, Operation op) {
        return level.isLoaded(op.machine)
                && StationCatalog.kindOf(level.getBlockState(op.machine)).orElse(null) == StationKind.ANAESTHETIC
                && PoweredRooms.isPowered(level, op.machine);
    }

    private static void declareLoad(ServerLevel level, Operation op) {
        PoweredRooms.supplier(level, op.machine)
                .ifPresent(cabinet -> cabinet.declareLoad(op.machine, HospitalConfig.anaesthesiaLoad()));
    }

    private static ServerLevel levelOf(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) {
            if (dimensionOf(level).equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    private static void tick(MinecraftServer server, Operation op) {
        ServerLevel level = levelOf(server, op.dimension);
        ServerPlayer patient = server.getPlayerList().getPlayer(op.patient);
        if (level == null || patient == null || !patient.isAlive()) {
            abandon(server, op, Abandon.PATIENT);
            return;
        }
        // Table cassée, patient emporté ou mis à terre : LyingService l'a relevé (ou va le faire).
        if (!isOnTable(patient, op.dimension, op.table) || !level.isLoaded(op.table)
                || StationCatalog.kindOf(level.getBlockState(op.table)).orElse(null) != StationKind.OPERATING_TABLE) {
            abandon(server, op, Abandon.TABLE);
            return;
        }
        ServerPlayer doctor = server.getPlayerList().getPlayer(op.doctor);
        boolean gone = doctor == null || !doctor.isAlive() || doctor.serverLevel() != level
                || DownedService.isDowned(doctor) || !inReach(doctor, op.table);
        boolean roleLost = doctor != null && !RoleGate.canDoDoctorWork(doctor);
        op.absent = AnesthesiaRules.absentTicks(op.absent, gone, roleLost);
        boolean wasSuspended = op.suspended();
        boolean powered = powered(level, op);
        op.poweredTicks = AnesthesiaRules.poweredTicks(op.poweredTicks, powered);
        op.unpowered = AnesthesiaRules.unpoweredTicks(op.unpowered, powered, op.poweredTicks);
        int limit = abandonTicks();
        if (AnesthesiaRules.mustWake(op.unpowered, maxUnpoweredTicks(), op.absent, limit)) {
            abandon(server, op, op.absent >= limit ? Abandon.DOCTOR : Abandon.POWER);
            return;
        }
        if (powered) {
            declareLoad(level, op);
            if (server.getTickCount() % BEEP_TICKS == 0) {
                level.playSound(null, op.machine, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.3f, 1.4f);
            }
            // Un médecin qui reste là sans rien faire ne garde pas son patient endormi pour toujours.
            if (!gone && !op.suspended() && ++op.idle >= maxIdleTicks()) {
                abandon(server, op, Abandon.IDLE);
                return;
            }
        }
        if (wasSuspended != op.suspended() && doctor != null) {
            doctor.sendSystemMessage(Component.translatable(KEY + (op.suspended() ? "suspended" : "resumed")));
            send(doctor, state(doctor, op, false));
        }
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (Operation op : new ArrayList<>(OPERATIONS.values())) {
            tick(server, op);
        }
        expireOffers(server);
        if (server.getTickCount() % GUARD_PERIOD == 0) {
            for (ServerPlayer player : new ArrayList<>(server.getPlayerList().getPlayers())) {
                guard(player);
            }
            FORCED.entrySet().removeIf(entry -> {
                ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
                return player == null || LyingState.get(player).map(s -> !s.anchor().equals(entry.getValue()))
                        .orElse(true);
            });
        }
    }

    private static void expireOffers(MinecraftServer server) {
        if (OFFERS.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        for (Offer offer : new ArrayList<>(OFFERS.values())) {
            ServerPlayer patient = server.getPlayerList().getPlayer(offer.patient);
            boolean gone = patient == null || !isOnTable(patient, offer.dimension, offer.table);
            if (!gone && offer.expires > now) {
                continue;
            }
            OFFERS.remove(offer.patient);
            if (patient != null) {
                send(patient, new OperationPackets.Offer("", "", 0));
            }
            ServerPlayer doctor = server.getPlayerList().getPlayer(offer.doctor);
            if (doctor != null) {
                doctor.sendSystemMessage(Component.translatable(KEY + (gone ? "no_longer" : "expired")));
            }
        }
    }

    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            guard(player);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        reset();
    }

    // --- Les clics -------------------------------------------------------------------------------------------------

    private static boolean handle(PlayerInteractEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer doctor) || doctor instanceof FakePlayer
                || event.getHand() != InteractionHand.MAIN_HAND || !useInstrument(doctor, event.getItemStack())) {
            return false;
        }
        event.setCanceled(true);
        return true;
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (handle(event)) {
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (handle(event)) {
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    /** L'instrument présenté au patient lui-même. */
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Operation op = byDoctor(event.getEntity().getUUID()).orElse(null);
        if (op == null || !event.getTarget().getUUID().equals(op.patient)) {
            return;
        }
        if (handle(event)) {
            event.setCancellationResult(InteractionResult.CONSUME);
        }
    }

    // --- Envois ----------------------------------------------------------------------------------------------------

    private static OperationPackets.State state(ServerPlayer doctor, Operation op, boolean show) {
        ServerPlayer patient = doctor.server.getPlayerList().getPlayer(op.patient);
        return new OperationPackets.State(true, show, op.type.nameKey(),
                patient == null ? "" : DoctorAlerts.nameSeenBy(doctor, patient), op.type.steps(), op.done,
                op.suspended(), op.mistakes);
    }

    private static void send(ServerPlayer player, Object packet) {
        BenchNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }
}
