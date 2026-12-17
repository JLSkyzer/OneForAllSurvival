package dev.oneforallsurvival.casino.roulette;

import dev.oneforallsurvival.casino.CasinoRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Le bloc d'entité d'une table de roulette : il ne garde rien (l'état de la table vit dans {@link RouletteTables}), il
 * sert au jeu du joueur à dessiner la roue et la bille (feature 115).
 */
public final class RouletteTableBlockEntity extends BlockEntity {

    public RouletteTableBlockEntity(BlockPos pos, BlockState state) {
        super(CasinoRegistry.ROULETTE_TABLE_BE.get(), pos, state);
    }

    /** La table déborde sur ses cinq voisins et le numéro s'affiche au-dessus : la boîte de dessin les couvre. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2.0D, 0.0D, 2.0D).expandTowards(0.0D, 2.0D, 0.0D);
    }
}
