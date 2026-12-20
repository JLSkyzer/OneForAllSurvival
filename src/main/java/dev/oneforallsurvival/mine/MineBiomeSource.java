package dev.oneforallsurvival.mine;

import com.mojang.serialization.Codec;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * Les biomes de l'Overworld (multi-bruit, cavernes comprises) où océans, rivières et plages sont remplacés par des
 * biomes de terre. Ce sont de vrais biomes de l'Overworld : tout ce que les autres mods leur ajoutent (minerais en tête,
 * par les biome modifiers de Forge) se génère ici aussi. Jamais sérialisé : la dimension est bâtie en code ({@link MineStem}).
 */
public final class MineBiomeSource extends BiomeSource {

    private static final Codec<MineBiomeSource> UNUSED = Codec.unit(() -> {
        throw new UnsupportedOperationException("MineBiomeSource n'est pas sérialisable");
    });

    /** Combien de fois un biome d'eau a été remplacé (preuve pour les essais que l'échantillon en contenait). */
    private static final AtomicLong REPLACED = new AtomicLong();

    private final BiomeSource delegate;
    private final HolderGetter<Biome> biomes;

    public MineBiomeSource(BiomeSource delegate, HolderGetter<Biome> biomes) {
        this.delegate = delegate;
        this.biomes = biomes;
    }

    private static boolean water(Holder<Biome> biome) {
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH);
    }

    private Holder<Biome> land(Holder<Biome> biome) {
        String path = biome.unwrapKey().map(k -> k.location().getPath()).orElse("plains");
        String name = MineBiomes.replacement(path, water(biome));
        if (name == null) {
            return biome;
        }
        REPLACED.incrementAndGet();
        return biomes.getOrThrow(ResourceKey.create(Registries.BIOME, new ResourceLocation("minecraft", name)));
    }

    public static long replacedCount() {
        return REPLACED.get();
    }

    @Override
    protected Codec<? extends BiomeSource> codec() {
        return UNUSED;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return delegate.possibleBiomes().stream().map(this::land).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return land(delegate.getNoiseBiome(x, y, z, sampler));
    }
}
