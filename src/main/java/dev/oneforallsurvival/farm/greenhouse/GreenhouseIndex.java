package dev.oneforallsurvival.farm.greenhouse;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Les contrôleurs chargés, par monde : sert à savoir si une case est dans une serre en marche (culture réservée). */
public final class GreenhouseIndex {

    private static final Map<ResourceKey<Level>, Set<GreenhouseControllerBlockEntity>> LOADED = new ConcurrentHashMap<>();

    private GreenhouseIndex() {}

    static void add(Level level, GreenhouseControllerBlockEntity be) {
        LOADED.computeIfAbsent(level.dimension(), k -> Collections.newSetFromMap(new ConcurrentHashMap<>())).add(be);
    }

    static void remove(Level level, GreenhouseControllerBlockEntity be) {
        Set<GreenhouseControllerBlockEntity> set = LOADED.get(level.dimension());
        if (set != null) {
            set.remove(be);
        }
    }

    public static void clear() {
        LOADED.clear();
    }

    /** Cette case est-elle dans une serre complète, alimentée, en marche ? */
    public static boolean inRunningGreenhouse(Level level, BlockPos pos) {
        Set<GreenhouseControllerBlockEntity> set = LOADED.get(level.dimension());
        if (set == null) {
            return false;
        }
        for (GreenhouseControllerBlockEntity be : set) {
            if (be.isRunningOver(pos)) {
                return true;
            }
        }
        return false;
    }
}
