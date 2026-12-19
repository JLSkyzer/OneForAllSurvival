package dev.oneforallsurvival.lore;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.Block;

/**
 * Ce que les blocs de lore (document, post-it, ordinateur) ont en commun, sur le modèle du mécanisme ancien : dureté -1,
 * résistance maximale (ils ne se cassent qu'en créatif), pas de poussée au piston, aucun butin.
 */
public final class LoreBlocks {

    /** Plaque de 2 px de haut : la forme et la collision du document posé. */
    public static final VoxelShape FLAT_2PX = Block.box(2.0D, 0.0D, 2.0D, 14.0D, 2.0D, 14.0D);
    /** Plaque de 1 px de haut : le post-it. */
    public static final VoxelShape FLAT_1PX = Block.box(3.0D, 0.0D, 3.0D, 13.0D, 1.0D, 13.0D);

    private LoreBlocks() {}

    /** Les propriétés communes : indestructible en survie, immobile, sans butin, modèle qui ne remplit pas le cube. */
    public static BlockBehaviour.Properties staffProperties(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(-1.0F, 3600000.0F).sound(sound)
                .pushReaction(PushReaction.BLOCK).noLootTable().noOcclusion();
    }
}
