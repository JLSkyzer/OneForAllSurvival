package dev.oneforallsurvival.substance;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une plante de l'île cultivée comme le blé (feature 129) : huit âges, sur une terre labourée, à la lumière. Comme
 * toute {@link CropBlock}, elle pousse sous la serre et se fauche à la faucille.
 */
public final class IslandCropBlock extends CropBlock {

    private final Supplier<? extends ItemLike> seeds;
    private final VoxelShape[] shapes = new VoxelShape[8];

    /** @param heights hauteur du contour à chaque âge, en seizièmes (huit valeurs) */
    public IslandCropBlock(Properties properties, Supplier<? extends ItemLike> seeds, int[] heights) {
        super(properties);
        this.seeds = seeds;
        for (int age = 0; age < shapes.length; age++) {
            shapes[age] = Block.box(1, 0, 1, 15, heights[age], 15);
        }
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return seeds.get();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[getAge(state)];
    }
}
