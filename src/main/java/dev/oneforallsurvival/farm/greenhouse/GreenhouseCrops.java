package dev.oneforallsurvival.farm.greenhouse;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Ce qui compte comme culture de la serre, et les étiquettes de données de la serre. */
public final class GreenhouseCrops {

    /** Vitres, vitrages et portes de verre : le toit, et des parois. Données : on y ajoute les vitres de l'épave. */
    public static final TagKey<Block> GLASS = tag("greenhouse_glass");
    /** Cultures réservées à une serre complète et alimentée ; vide au départ. */
    public static final TagKey<Block> ONLY = tag("greenhouse_only");
    private static final TagKey<Block> HARVESTABLE = tag("sickle_harvestable");

    private GreenhouseCrops() {}

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, new ResourceLocation("oneforallsurvival", path));
    }

    /** Une culture : {@link CropBlock}, tige, étiquette des cultures de Minecraft, de la faucille ou de la serre. */
    public static boolean isCrop(BlockState state) {
        Block block = state.getBlock();
        return block instanceof CropBlock || block instanceof StemBlock || state.is(BlockTags.CROPS)
                || state.is(HARVESTABLE) || state.is(ONLY);
    }
}
