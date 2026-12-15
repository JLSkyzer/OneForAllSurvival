package dev.oneforallsurvival.farm.care;

import dev.oneforallsurvival.OneForAllSurvival;
import dev.oneforallsurvival.farm.FarmConfig;
import dev.oneforallsurvival.farm.FarmRegistry;
import dev.oneforallsurvival.farm.TroughBlock;
import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * L'état de soin d'un animal d'élevage (feature 28) : compteur de faim, eau et espace mis en cache, gestes (repas).
 * Tout est écrit dans les données persistantes de l'animal, donc il le garde en se déchargeant et se rechargeant.
 * Rien ici ne tue ni ne retire un animal.
 */
public final class AnimalCare {

    /** Les animaux d'élevage : poule, vache, mouton, cochon, chèvre et lapin au départ ; un jeu de données les complète. */
    public static final TagKey<EntityType<?>> LIVESTOCK =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(OneForAllSurvival.MODID, "livestock"));

    private static final String ROOT = "oneforallsurvival_care";
    private static final String SINCE = "since";
    private static final String WATER = "water";
    private static final String SPACE = "space";
    private static final String CHECKED = "checked";
    private static final String HOLD_WOOL = "hold_wool";
    /** Recalcul de l'eau et de l'espace : toutes les 10 secondes vécues. */
    public static final int CHECK_PERIOD = 200;

    private AnimalCare() {}

    public static boolean isLivestock(Entity entity) {
        return entity instanceof Animal && entity.getType().is(LIVESTOCK);
    }

    private static CompoundTag data(Entity animal) {
        CompoundTag persistent = animal.getPersistentData();
        if (!persistent.contains(ROOT)) {
            CompoundTag fresh = new CompoundTag();
            fresh.putLong(SINCE, AnimalCareRules.initial(FarmConfig.careSettings()));
            persistent.put(ROOT, fresh);
        }
        return persistent.getCompound(ROOT);
    }

    /** Ticks vécus depuis le dernier repas. */
    public static long sinceMeal(Entity animal) {
        return data(animal).getLong(SINCE);
    }

    public static void setSinceMeal(Entity animal, long ticks) {
        data(animal).putLong(SINCE, ticks);
    }

    public static boolean watered(Entity animal) {
        return data(animal).getBoolean(WATER);
    }

    public static boolean spaced(Entity animal) {
        return data(animal).getBoolean(SPACE);
    }

    public static boolean holdsWool(Entity animal) {
        return data(animal).getBoolean(HOLD_WOOL);
    }

    public static void setHoldsWool(Entity animal, boolean hold) {
        data(animal).putBoolean(HOLD_WOOL, hold);
    }

    /** L'état réel d'un animal d'élevage (faim, eau et espace du dernier calcul). */
    public static Hunger hunger(Entity animal) {
        return AnimalCareRules.effective(sinceMeal(animal), watered(animal), spaced(animal), FarmConfig.careSettings());
    }

    /** L'état dû à la faim seule (ce que la mangeoire regarde). */
    public static Hunger rawHunger(Entity animal) {
        return AnimalCareRules.raw(sinceMeal(animal), FarmConfig.careSettings());
    }

    /** Vrai si la faim seule dit « rassasié » (essais et mangeoire). */
    public static boolean rawHungerIsSated(Entity animal) {
        return rawHunger(animal) == Hunger.SATED;
    }

    /** Un repas : la faim repart de zéro, et l'eau comme l'espace se relisent aussitôt. */
    public static void feed(Animal animal) {
        setSinceMeal(animal, 0L);
        if (animal.level() instanceof ServerLevel level) {
            refresh(level, animal);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, animal.getX(), animal.getY() + animal.getBbHeight() * 0.7,
                    animal.getZ(), 4, 0.3, 0.2, 0.3, 0.02);
        }
    }

    /** Avance la faim de {@code ticks} vécus ; relit l'eau et l'espace s'ils n'ont jamais été lus ou si l'heure est venue. */
    public static void tick(ServerLevel level, Animal animal, int ticks) {
        CompoundTag tag = data(animal);
        tag.putLong(SINCE, AnimalCareRules.advance(tag.getLong(SINCE), ticks));
        if (!tag.getBoolean(CHECKED) || animal.tickCount % CHECK_PERIOD < ticks) {
            refresh(level, animal);
        }
    }

    /** Relit l'eau et l'espace autour de l'animal (jamais dans un morceau déchargé : rien n'est chargé pour lui). */
    public static void refresh(ServerLevel level, Animal animal) {
        CompoundTag tag = data(animal);
        int radius = FarmConfig.careRadius();
        tag.putBoolean(WATER, waterNear(level, animal.blockPosition(), radius));
        tag.putBoolean(SPACE, !AnimalCareRules.crowded(countNear(level, animal, radius), FarmConfig.careSettings()));
        tag.putBoolean(CHECKED, true);
    }

    static int countNear(ServerLevel level, Animal animal, int radius) {
        AABB box = animal.getBoundingBox().inflate(radius);
        return level.getEntitiesOfClass(Animal.class, box, a -> a.getType().is(LIVESTOCK) && a.isAlive()).size();
    }

    /** Une source, un chaudron rempli ou un abreuvoir non vide à portée (8 blocs, 3 en hauteur). */
    static boolean waterNear(Level level, BlockPos center, int radius) {
        int dy = 3;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                pos.set(x, center.getY(), z);
                if (!level.hasChunkAt(pos)) {
                    continue;
                }
                for (int y = center.getY() - dy; y <= center.getY() + dy; y++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(FarmRegistry.TROUGH.get())) {
                        if (state.getValue(TroughBlock.FILL) > 0) {
                            return true;
                        }
                    } else if (state.is(Blocks.WATER_CAULDRON)) {
                        if (state.getValue(LayeredCauldronBlock.LEVEL) > 0) {
                            return true;
                        }
                    } else if (!state.getFluidState().isEmpty() && state.getFluidState().is(FluidTags.WATER)
                            && state.getFluidState().isSource()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
