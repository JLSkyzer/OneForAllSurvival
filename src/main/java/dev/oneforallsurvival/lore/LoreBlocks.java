package dev.oneforallsurvival.lore;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * Ce que les blocs de lore (documents, post-it, ordinateur) ont en commun, sur le modèle du mécanisme ancien : dureté -1,
 * résistance maximale (ils ne se cassent qu'en créatif), pas de poussée au piston, aucun butin.
 */
public final class LoreBlocks {

    private LoreBlocks() {}

    /** Les propriétés communes : indestructible en survie, immobile, sans butin, modèle qui ne remplit pas le cube. */
    public static BlockBehaviour.Properties staffProperties(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(-1.0F, 3600000.0F).sound(sound)
                .pushReaction(PushReaction.BLOCK).noLootTable().noOcclusion();
    }
}
