package dev.oneforallsurvival.hospital.power;

import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Le coffret électrique médical : une machine de l'ingénieur (réserve de FE, quatre états, usure, pannes) qui alimente,
 * dans son rayon, les blocs du tag {@code oneforallsurvival:powered_medical}. Il tient l'index de « sa salle » : les
 * blocs du tag qu'il possède (le plus proche des coffrets qui les couvrent, {@link CabinetRules#pickOwner}), relu à la
 * pose, quand un bloc du tag est posé ou cassé à portée, et toutes les {@link HospitalConfig#cabinetScanTicks()} ticks.
 *
 * <p>Il consomme une veille tant que sa salle n'est pas vide, plus la charge déclarée par les blocs en marche
 * ({@link #declareLoad}). Les charges d'un tick sont lues au tick suivant : un tick de retard accepté. Coupé (sans
 * courant) ou en panne, il n'alimente plus rien : toute la salle s'éteint d'un coup ({@link #isSupplying}).
 */
public final class CabinetBlockEntity extends ElectricMachineBlockEntity {

    private static final String TAG_ROOM = "room";

    /** Une charge déclarée par un bloc en marche, et le tick où il l'a déclarée. */
    private record Load(int fe, long tick) {}

    private List<BlockPos> room = List.of();
    private final Map<BlockPos, Load> loads = new HashMap<>();
    private long nextScan;
    private boolean scanRequested = true;

    public CabinetBlockEntity(BlockPos pos, BlockState state) {
        super(HospitalRegistry.CABINET_BE.get(), pos, state, HospitalConfig.cabinetCapacity(),
                HospitalConfig.cabinetMaxReceive());
    }

    // --- l'interrogation ---------------------------------------------------------------------------------------------

    /** Les blocs de la salle : ceux du tag que ce coffret possède, au dernier relevé. */
    public List<BlockPos> room() {
        return room;
    }

    /** Vrai quand le coffret est en marche : seul cet état alimente la salle. */
    public boolean isSupplying() {
        return state() == MachineState.RUNNING;
    }

    /** Le rayon d'alimentation, en blocs. */
    public double radius() {
        return HospitalConfig.cabinetRadius();
    }

    /**
     * Un bloc de la salle déclare ce qu'il consomme à ce tick. La charge compte pour ce tick et le suivant ; un bloc
     * qui cesse de travailler cesse de déclarer, et sa charge s'éteint d'elle-même.
     */
    public void declareLoad(BlockPos station, int fePerTick) {
        if (level == null) {
            return;
        }
        loads.put(station.immutable(), new Load(Math.max(0, fePerTick), level.getGameTime()));
    }

    /** Demande un relevé de la salle au prochain tick (un bloc du tag posé ou cassé à portée, un coffret en plus ou en moins). */
    public void requestScan() {
        scanRequested = true;
    }

    // --- la machine -----------------------------------------------------------------------------------------------

    @Override
    protected boolean wantsToWork() {
        return !room.isEmpty();
    }

    @Override
    protected int energyPerTick() {
        long now = level == null ? 0 : level.getGameTime();
        List<Integer> active = new ArrayList<>(loads.size());
        for (Load load : loads.values()) {
            if (now - load.tick() <= 1) {
                active.add(load.fe());
            }
        }
        return CabinetRules.load(HospitalConfig.cabinetStandby(), active);
    }

    @Override
    protected void workTick() {
        // Rien à produire : le coffret alimente, il ne fabrique rien.
    }

    @Override
    protected void afterTick(Level level, MachineState tickState) {
        if (level instanceof ServerLevel serverLevel) {
            // Inscrit dès le premier tick, quelle que soit la voie par laquelle le bloc-entité est arrivé dans le monde.
            PoweredRooms.add(serverLevel, this);
        }
        long now = level.getGameTime();
        loads.values().removeIf(load -> now - load.tick() > 1);
        if (scanRequested || now >= nextScan) {
            scanRequested = false;
            nextScan = now + HospitalConfig.cabinetScanTicks();
            if (level instanceof ServerLevel serverLevel) {
                rescan(serverLevel);
            }
        }
    }

    /** Relève la salle : les blocs du tag à portée dont ce coffret est le propriétaire. */
    public void rescan(ServerLevel level) {
        List<BlockPos> found = scan(level);
        if (!found.equals(room)) {
            room = List.copyOf(found);
            setChanged();
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    private List<BlockPos> scan(ServerLevel level) {
        double radius = radius();
        int span = (int) Math.ceil(radius);
        BlockPos center = worldPosition;
        List<CabinetRules.Candidate> cabinets = PoweredRooms.candidates(level);
        List<BlockPos> found = new ArrayList<>();
        int minY = Math.max(level.getMinBuildHeight(), center.getY() - span);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, center.getY() + span);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int cx = (center.getX() - span) >> 4; cx <= (center.getX() + span) >> 4; cx++) {
            for (int cz = (center.getZ() - span) >> 4; cz <= (center.getZ() + span) >> 4; cz++) {
                // Jamais de chargement de chunk pour un relevé : ce qui n'est pas chargé n'est pas dans la salle.
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                int x0 = Math.max(center.getX() - span, cx << 4);
                int x1 = Math.min(center.getX() + span, (cx << 4) + 15);
                int z0 = Math.max(center.getZ() - span, cz << 4);
                int z1 = Math.min(center.getZ() + span, (cz << 4) + 15);
                for (int sectionIndex = chunk.getSectionIndex(minY); sectionIndex <= chunk.getSectionIndex(maxY);
                        sectionIndex++) {
                    LevelChunkSection section = chunk.getSection(sectionIndex);
                    if (section.hasOnlyAir()) {
                        continue;
                    }
                    int sectionMinY = chunk.getMinBuildHeight() + (sectionIndex << 4);
                    int y0 = Math.max(minY, sectionMinY);
                    int y1 = Math.min(maxY, sectionMinY + 15);
                    for (int x = x0; x <= x1; x++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int y = y0; y <= y1; y++) {
                                cursor.set(x, y, z);
                                if (!CabinetRules.inRange(center, cursor, radius)
                                        || !chunk.getBlockState(cursor).is(PoweredRooms.POWERED_MEDICAL)) {
                                    continue;
                                }
                                if (CabinetRules.pickOwner(cabinets, cursor)
                                        .map(c -> c.pos().equals(center)).orElse(false)) {
                                    found.add(cursor.immutable());
                                }
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    // --- cycle de vie : l'index des coffrets d'un monde ------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel serverLevel) {
            PoweredRooms.add(serverLevel, this);
        }
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel serverLevel) {
            PoweredRooms.remove(serverLevel, this);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel serverLevel) {
            PoweredRooms.remove(serverLevel, this);
        }
        super.onChunkUnloaded();
    }

    // --- sauvegarde et synchronisation -----------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        long[] packed = new long[room.size()];
        for (int i = 0; i < packed.length; i++) {
            packed[i] = room.get(i).asLong();
        }
        tag.putLongArray(TAG_ROOM, packed);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        long[] packed = tag.getLongArray(TAG_ROOM);
        List<BlockPos> read = new ArrayList<>(packed.length);
        for (long l : packed) {
            read.add(BlockPos.of(l));
        }
        room = List.copyOf(read);
        // Une salle relue du disque est vérifiée au premier tick : les blocs ont pu changer pendant l'absence.
        scanRequested = true;
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Les voyants se dessinent sur les blocs de la salle, jusqu'au bout du rayon : la boîte de rendu les couvre. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(radius() + 1.0);
    }
}
