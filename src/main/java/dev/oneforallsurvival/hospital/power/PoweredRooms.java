package dev.oneforallsurvival.hospital.power;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.station.StationData;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;

/**
 * L'interrogation de l'hôpital alimenté : quel coffret sert ce bloc, et le bloc est-il alimenté. Tient la liste des
 * coffrets chargés de chaque monde (côté serveur seulement), pour que deux coffrets qui se recouvrent ne servent jamais
 * deux fois le même bloc : le plus proche le possède ({@link CabinetRules#pickOwner}).
 */
public final class PoweredRooms {

    /** Les blocs que les coffrets alimentent (liste réglable : blocs d'Hospitals, plus les blocs d'essai du développement). */
    public static final TagKey<Block> POWERED_MEDICAL =
            TagKey.create(Registries.BLOCK, new ResourceLocation(OneForAllSurvival.MODID, "powered_medical"));

    private static final Map<Level, Set<CabinetBlockEntity>> CABINETS = new WeakHashMap<>();

    private PoweredRooms() {}

    static void add(ServerLevel level, CabinetBlockEntity cabinet) {
        if (CABINETS.computeIfAbsent(level, l -> new LinkedHashSet<>()).add(cabinet)) {
            // Un coffret de plus peut reprendre des blocs à un autre : tous relisent leur salle.
            askRescan(level);
        }
    }

    static void remove(ServerLevel level, CabinetBlockEntity cabinet) {
        Set<CabinetBlockEntity> set = CABINETS.get(level);
        if (set != null && set.remove(cabinet)) {
            // Les blocs du coffret disparu reviennent à un autre au prochain relevé.
            askRescan(level);
        }
    }

    private static void askRescan(ServerLevel level) {
        for (CabinetBlockEntity other : cabinets(level)) {
            other.requestScan();
        }
    }

    /** Les coffrets chargés de ce monde. */
    static List<CabinetBlockEntity> cabinets(Level level) {
        Set<CabinetBlockEntity> set = CABINETS.get(level);
        return set == null ? List.of() : new ArrayList<>(set);
    }

    /** Les coffrets chargés, comme candidats à la possession d'un bloc. */
    static List<CabinetRules.Candidate> candidates(Level level) {
        List<CabinetRules.Candidate> out = new ArrayList<>();
        for (CabinetBlockEntity cabinet : cabinets(level)) {
            out.add(new CabinetRules.Candidate(cabinet.getBlockPos(), cabinet.radius()));
        }
        return out;
    }

    /**
     * Le coffret qui alimente ce bloc : celui qui le possède (le plus proche à le couvrir), s'il est en marche. Rien si le
     * bloc n'est pas du tag, si aucun coffret ne le couvre, ou si son coffret est coupé ou en panne.
     */
    public static Optional<CabinetBlockEntity> supplier(Level level, BlockPos pos) {
        return owner(level, pos).filter(CabinetBlockEntity::isSupplying);
    }

    /**
     * Le coffret qui possède ce bloc (le plus proche à le couvrir), en marche ou non : c'est lui qui garde l'état de la
     * station. Rien si le bloc n'est pas du tag ou si aucun coffret chargé ne le couvre.
     */
    public static Optional<CabinetBlockEntity> owner(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel) || !level.getBlockState(pos).is(POWERED_MEDICAL)) {
            return Optional.empty();
        }
        List<CabinetBlockEntity> all = cabinets(level);
        Optional<CabinetRules.Candidate> owner = CabinetRules.pickOwner(candidates(level), pos);
        if (owner.isEmpty()) {
            return Optional.empty();
        }
        for (CabinetBlockEntity cabinet : all) {
            if (cabinet.getBlockPos().equals(owner.get().pos())) {
                return Optional.of(cabinet);
            }
        }
        return Optional.empty();
    }

    /**
     * L'état de la station à cette position, tenu par son coffret propriétaire (créé à la demande). Rien si le bloc
     * n'est pas une station à contenu ou si aucun coffret ne le possède.
     */
    public static Optional<StationData> stationData(Level level, BlockPos pos) {
        return owner(level, pos).flatMap(cabinet -> cabinet.stationData(pos));
    }

    /**
     * Le bloc est-il alimenté, c'est-à-dire servi par un coffret en marche ? Quand l'hôpital n'exige pas d'énergie
     * ({@link HospitalConfig#requiresPower} faux, le défaut), tout appareil du tag répond, même sans coffret à portée :
     * le coffret ne sert plus alors qu'à garder le contenu des stations (pharmacie, centrifugeuse, perfusion).
     */
    public static boolean isPowered(Level level, BlockPos pos) {
        if (!HospitalConfig.requiresPower() && level instanceof ServerLevel && level.getBlockState(pos).is(POWERED_MEDICAL)) {
            return true;
        }
        return supplier(level, pos).isPresent();
    }

    // --- un bloc de la liste posé ou cassé à portée : les coffrets voisins relisent leur salle -----------------------

    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getPlacedBlock().is(POWERED_MEDICAL)) {
            nudge(level, event.getPos());
        }
    }

    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getState().is(POWERED_MEDICAL)) {
            nudge(level, event.getPos());
        }
    }

    /** Une explosion qui emporte des blocs de la liste : les coffrets voisins relisent leur salle (le contenu tombe). */
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            for (BlockPos pos : event.getAffectedBlocks()) {
                if (level.getBlockState(pos).is(POWERED_MEDICAL)) {
                    nudge(level, pos);
                }
            }
        }
    }

    private static void nudge(ServerLevel level, BlockPos pos) {
        for (CabinetBlockEntity cabinet : cabinets(level)) {
            if (CabinetRules.inRange(cabinet.getBlockPos(), pos, cabinet.radius())) {
                cabinet.requestScan();
            }
        }
    }
}
