package dev.oneforallsurvival.mine;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** La graine de chaque mine chargée, lue par {@code ServerLevelSeedMixin}. */
public final class MineSeeds {

    private static final Map<ResourceKey<Level>, Long> SEEDS = new ConcurrentHashMap<>();

    private MineSeeds() {}

    public static void put(ResourceKey<Level> key, long seed) {
        SEEDS.put(key, seed);
    }

    public static Long get(ResourceKey<Level> key) {
        return key == null ? null : SEEDS.get(key);
    }

    public static void remove(ResourceKey<Level> key) {
        SEEDS.remove(key);
    }
}
