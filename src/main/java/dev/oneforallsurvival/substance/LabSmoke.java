package dev.oneforallsurvival.substance;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * La fumée verdâtre du labo au travail (feature 135), posée chez chaque joueur qui a le chunk : elle monte haut et se
 * dessine de loin ({@code addAlwaysVisibleParticle}), c'est le risque du chimiste.
 */
final class LabSmoke {

    private LabSmoke() {}

    static void clientTick(Level level, BlockPos pos, BlockState state, ProcessorBlockEntity be) {
        if (!state.getValue(ProcessorBlock.LIT) || level.getGameTime() % 4 != 0) {
            return;
        }
        double x = pos.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.3;
        double z = pos.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.3;
        level.addAlwaysVisibleParticle(SubstanceRegistry.GREEN_SMOKE.get(), true, x, pos.getY() + 1.0, z, 0.0, 0.07,
                0.0);
    }
}
