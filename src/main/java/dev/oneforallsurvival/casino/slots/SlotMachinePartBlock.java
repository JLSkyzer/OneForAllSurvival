package dev.oneforallsurvival.casino.slots;

import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le bloc du haut de la machine à sous : invisible (le modèle du bloc principal monte jusqu'à lui), plein, posé juste au-dessus
 * de son bloc principal. Un clic droit ouvre l'écran comme sur le bloc principal ; le casser (équipe seulement) casse toute la
 * machine.
 */
public final class SlotMachinePartBlock extends HorizontalDirectionalBlock {

    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 16.0D, 16.0D);

    public SlotMachinePartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Le bloc principal de cette machine. */
    public static BlockPos mainOf(BlockPos pos) {
        return pos.below();
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        BlockPos main = mainOf(pos);
        if (level.getBlockState(main).is(CasinoRegistry.SLOT_MACHINE.get())) {
            return level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
        }
        return InteractionResult.PASS;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(CasinoRegistry.SLOT_MACHINE_ITEM.get());
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return CasinoRules.moveProgress(player, state, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            SlotMachineBlock.tellWhyNot(serverPlayer);
        }
    }

    /** Casser le bloc du haut casse toute la machine : le bloc principal rend son objet (hors créatif). */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos main = mainOf(pos);
        if (level instanceof ServerLevel server && server.getBlockState(main).is(CasinoRegistry.SLOT_MACHINE.get())) {
            server.destroyBlock(main, !player.isCreative(), player);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Un bloc du haut retiré autrement (explosion, commande) casse aussi la machine. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            BlockPos main = mainOf(pos);
            if (server.getBlockState(main).is(CasinoRegistry.SLOT_MACHINE.get())) {
                server.destroyBlock(main, true);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
