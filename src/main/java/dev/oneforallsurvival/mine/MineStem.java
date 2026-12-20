package dev.oneforallsurvival.mine;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * Bâtit la dimension de la mine d'après les réglages de l'Overworld du moment : mêmes bruits de relief et de cavernes,
 * même surface, mais niveau de la mer sous le fond du monde (aucune eau de mer, aucun océan) et biomes d'eau remplacés
 * par {@link MineBiomeSource}. Seul le type de dimension vient du jeu de données du mod.
 */
public final class MineStem {

    /** Sous le fond du monde (min_y = -64) : plus de mer, plus de lac de lave global au fond. */
    public static final int SEA_LEVEL = -64;

    private MineStem() {}

    public static LevelStem build(MinecraftServer server, MineZone zone) {
        RegistryAccess access = server.registryAccess();
        Holder<DimensionType> type = access.registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(MineKeys.TYPE);
        NoiseGeneratorSettings overworld = access.registryOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        NoiseGeneratorSettings dry = new NoiseGeneratorSettings(overworld.noiseSettings(), overworld.defaultBlock(),
                overworld.defaultFluid(), overworld.noiseRouter(), overworld.surfaceRule(), overworld.spawnTarget(),
                SEA_LEVEL, overworld.disableMobGeneration(), overworld.aquifersEnabled(), overworld.oreVeinsEnabled(),
                overworld.useLegacyRandomSource());
        MultiNoiseBiomeSource preset = MultiNoiseBiomeSource.createFromPreset(
                access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                        .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        MineBiomeSource biomes = new MineBiomeSource(preset, access.lookupOrThrow(Registries.BIOME));
        return new LevelStem(type, new MineChunkGenerator(biomes, Holder.direct(dry), zone));
    }
}
