package dev.oneforallsurvival.hospital.power;

import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyService;
import dev.oneforallsurvival.hospital.station.CentrifugeService;
import dev.oneforallsurvival.hospital.station.StationCatalog;
import dev.oneforallsurvival.hospital.station.StationData;
import dev.oneforallsurvival.hospital.station.StationKind;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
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
    private static final String TAG_STATIONS = "stations";
    private static final String TAG_STATION_POS = "pos";
    private static final String TAG_STATION_DATA = "data";

    /** Une charge déclarée par un bloc en marche, et le tick où il l'a déclarée. */
    private record Load(int fe, long tick) {}

    private List<BlockPos> room = List.of();
    private final Map<BlockPos, Load> loads = new HashMap<>();
    /** L'état des stations que ce coffret possède : Hospitals n'a aucun bloc-entité, il vit donc ici, sauvegardé avec lui. */
    private final Map<BlockPos, StationData> stations = new HashMap<>();
    private long nextScan;
    private boolean scanRequested = true;
    /** La salle était-elle alimentée au dernier tick ? Inconnu au chargement : aucun claquement à ce moment-là. */
    private Boolean wasSupplying;
    private long nextClick;

    public CabinetBlockEntity(BlockPos pos, BlockState state) {
        super(HospitalRegistry.CABINET_BE.get(), pos, state, HospitalConfig.cabinetCapacity(),
                HospitalConfig.cabinetMaxReceive());
    }

    // --- l'interrogation ---------------------------------------------------------------------------------------------

    /** Les blocs de la salle : ceux du tag que ce coffret possède, au dernier relevé. */
    public List<BlockPos> room() {
        return room;
    }

    /**
     * Vrai quand le coffret sert sa salle : en marche, ou toujours quand l'hôpital n'exige pas d'énergie
     * ({@link HospitalConfig#requiresPower}).
     */
    public boolean isSupplying() {
        return !HospitalConfig.requiresPower() || state() == MachineState.RUNNING;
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

    /**
     * L'état de la station à cette position (créé à la demande), pour un bloc de la liste que les données reconnaissent
     * comme une station à contenu. L'appelant a vérifié que ce coffret la possède ({@link PoweredRooms#stationData}).
     */
    public Optional<StationData> stationData(BlockPos pos) {
        StationData known = stations.get(pos);
        if (known != null) {
            return Optional.of(known);
        }
        if (level == null) {
            return Optional.empty();
        }
        StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
        if (kind == null || kind.slots() <= 0) {
            return Optional.empty();
        }
        StationData created = new StationData(kind.slots());
        stations.put(pos.immutable(), created);
        return Optional.of(created);
    }

    /** L'état tenu pour cette position, sans en créer. */
    public Optional<StationData> knownStation(BlockPos pos) {
        return Optional.ofNullable(stations.get(pos));
    }

    /** L'état d'une station a changé : à sauvegarder. */
    public void stationChanged() {
        setChanged();
    }

    /** Vrai quand ce coffret tient un état (même vide) pour cette position. */
    public boolean holdsStation(BlockPos pos) {
        return stations.containsKey(pos);
    }

    /** Rend au monde le contenu d'une station, à la position de son bloc, et oublie son état. */
    private void releaseStation(ServerLevel level, BlockPos pos) {
        StationData data = stations.remove(pos);
        if (data != null) {
            for (ItemStack stack : data.contents()) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            }
            // Ce qui est tombé n'est plus dans l'état : un menu resté ouvert ne le reprend pas une seconde fois.
            for (int i = 0; i < data.slots(); i++) {
                data.set(i, ItemStack.EMPTY);
            }
            data.setRunning(false);
            data.setProgress(0, 0);
            setChanged();
        }
    }

    /** Vrai tant que ce coffret tient CET état pour cette position (un menu ouvert dessus reste valable). */
    public boolean holds(BlockPos pos, StationData data) {
        return stations.get(pos) == data;
    }

    /** Reprend l'état d'une station passée à ce coffret ; refusé si le genre ne va pas ou s'il a déjà un contenu. */
    private boolean adopt(ServerLevel level, BlockPos pos, StationData data) {
        StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
        StationData mine = stations.get(pos);
        if (kind == null || kind.slots() != data.slots() || (mine != null && !mine.isEmpty())) {
            return false;
        }
        stations.put(pos, data);
        setChanged();
        return true;
    }

    /** Le coffret disparaît : le contenu de toutes ses stations tombe à la position de leur bloc (rien n'est perdu). */
    public void releaseAllStations() {
        if (level instanceof ServerLevel serverLevel) {
            for (BlockPos pos : List.copyOf(stations.keySet())) {
                releaseStation(serverLevel, pos);
            }
        }
    }

    /**
     * Les stations qui ne sont plus à ce coffret : passées à un autre, elles gardent leur contenu chez lui ; bloc cassé
     * ou emporté, leur contenu tombe. Un chunk non chargé n'est jamais jugé (le relevé ne le voit pas, le bloc y est
     * peut-être encore).
     */
    private void pruneStations(ServerLevel level, List<BlockPos> owned) {
        for (BlockPos pos : List.copyOf(stations.keySet())) {
            if (!owned.contains(pos) && level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null) {
                StationData data = stations.get(pos);
                CabinetBlockEntity heir = PoweredRooms.owner(level, pos).filter(other -> other != this).orElse(null);
                if (heir != null && heir.adopt(level, pos, data)) {
                    stations.remove(pos);
                    setChanged();
                } else {
                    releaseStation(level, pos);
                }
            }
        }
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
        if (level instanceof ServerLevel serverLevel) {
            click(serverLevel, now);
            tickStations(serverLevel);
        }
        if (scanRequested || now >= nextScan) {
            scanRequested = false;
            nextScan = now + HospitalConfig.cabinetScanTicks();
            if (level instanceof ServerLevel serverLevel) {
                rescan(serverLevel);
            }
        }
    }

    /** La salle qui s'éteint ou se rallume claque au coffret (au plus une fois par seconde). */
    private void click(ServerLevel level, long now) {
        boolean supplying = isSupplying();
        if (wasSupplying != null && wasSupplying != supplying && now >= nextClick) {
            nextClick = now + 20;
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.8f,
                    supplying ? 1.1f : 0.6f);
        }
        wasSupplying = supplying;
    }

    /**
     * Fait avancer les traitements des stations de ce coffret (centrifugeuse, purificateur, pharmacie) : sous courant ;
     * une coupure suspend sans rien perdre. Un tick de retard sur la charge déclarée, comme toutes les charges.
     */
    private void tickStations(ServerLevel level) {
        boolean changed = false;
        for (Map.Entry<BlockPos, StationData> entry : stations.entrySet()) {
            BlockPos pos = entry.getKey();
            if (!entry.getValue().running() || !level.isLoaded(pos)) {
                continue;
            }
            StationKind kind = StationCatalog.kindOf(level.getBlockState(pos)).orElse(null);
            if (kind != null && kind.pharmacy()) {
                changed |= PharmacyService.tickStation(level, this, pos, entry.getValue(), kind);
            } else {
                changed |= CentrifugeService.tickStation(level, this, pos, entry.getValue());
            }
        }
        if (changed) {
            setChanged();
        }
    }

    /** Relève la salle : les blocs du tag à portée dont ce coffret est le propriétaire. */
    public void rescan(ServerLevel level) {
        List<BlockPos> found = scan(level);
        pruneStations(level, found);
        if (!found.equals(room)) {
            List<BlockPos> before = room;
            room = List.copyOf(found);
            setChanged();
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
            wakeConnectors(level, before);
        }
    }

    /**
     * Un connecteur de Crafts &amp; Additions posé contre un appareil de la salle lui donne son courant ({@code
     * ConnectorWallSocketMixin}) : il ne relit pourtant son voisin qu'à un changement de voisinage. Les appareils
     * entrés dans la salle ou sortis de la salle préviennent donc leurs voisins.
     */
    private void wakeConnectors(ServerLevel level, List<BlockPos> before) {
        List<BlockPos> touched = new ArrayList<>(room);
        for (BlockPos pos : before) {
            if (!touched.contains(pos)) {
                touched.add(pos);
            }
        }
        for (BlockPos wall : touched) {
            if (!level.isLoaded(wall)) {
                continue;
            }
            for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                BlockPos pos = wall.relative(side);
                if (level.isLoaded(pos) && "createaddition".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK
                        .getKey(level.getBlockState(pos).getBlock()).getNamespace())) {
                    level.neighborChanged(pos, level.getBlockState(wall).getBlock(), wall);
                }
            }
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
        ListTag list = new ListTag();
        stations.forEach((pos, data) -> {
            if (!data.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putLong(TAG_STATION_POS, pos.asLong());
                entry.put(TAG_STATION_DATA, data.toTag());
                list.add(entry);
            }
        });
        tag.put(TAG_STATIONS, list);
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
        stations.clear();
        ListTag list = tag.getList(TAG_STATIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            stations.put(BlockPos.of(entry.getLong(TAG_STATION_POS)),
                    StationData.fromTag(entry.getCompound(TAG_STATION_DATA)));
        }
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
