package dev.oneforallsurvival.economy.town;

import dev.oneforallsurvival.economy.EconomyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * L'entité du tableau de la mairie, portée par sa seule partie maîtresse (le bas du milieu) : le rendu de tout le
 * panneau de 3 x 2 part d'elle. Aucune donnée : les comptes et la dernière annonce viennent du serveur
 * ({@code TownFinancesCache}).
 */
public final class TownBoardBlockEntity extends BlockEntity {

    public TownBoardBlockEntity(BlockPos pos, BlockState state) {
        super(EconomyRegistry.TOWN_BOARD_BE.get(), pos, state);
    }

    /**
     * Chargé (y compris un ancien tableau d'un bloc, relu comme une maîtresse seule) : le bloc vérifie au tick suivant
     * que ses six parties sont là ({@link TownBoardBlock#tick}).
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server && getBlockState().getBlock() instanceof TownBoardBlock block) {
            server.scheduleTick(worldPosition, block, 1);
        }
    }

    /** Le texte couvre les 3 x 2 blocs du panneau, quelle que soit l'orientation. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.offset(-1, 0, -1), worldPosition.offset(2, 2, 2));
    }
}
