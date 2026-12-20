package dev.oneforallsurvival.mine;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

/**
 * Le générateur de l'Overworld, qui ne remplit que la zone jouable : un chunk hors zone reste vide (ni relief, ni
 * surface, ni cavernes, ni décors, ni créatures), pour qu'aucun joueur ne fasse générer le monde au-delà du mur.
 */
public final class MineChunkGenerator extends NoiseBasedChunkGenerator {

    private final MineZone zone;

    public MineChunkGenerator(BiomeSource biomes, Holder<NoiseGeneratorSettings> settings, MineZone zone) {
        super(biomes, settings);
        this.zone = zone;
    }

    public MineZone zone() {
        return zone;
    }

    private boolean outside(ChunkAccess chunk) {
        return !zone.intersectsChunk(chunk.getPos().x, chunk.getPos().z);
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random,
            StructureManager structures, ChunkAccess chunk) {
        return outside(chunk) ? CompletableFuture.completedFuture(chunk)
                : super.fillFromNoise(executor, blender, random, structures, chunk);
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        if (!outside(chunk)) {
            super.buildSurface(region, structures, random, chunk);
        }
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes,
            StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {
        if (!outside(chunk)) {
            super.applyCarvers(region, seed, random, biomes, structures, chunk, step);
        }
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        if (!outside(chunk)) {
            super.applyBiomeDecoration(level, chunk, structures);
        }
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        if (zone.intersectsChunk(region.getCenter().x, region.getCenter().z)) {
            super.spawnOriginalMobs(region);
        }
    }
}
