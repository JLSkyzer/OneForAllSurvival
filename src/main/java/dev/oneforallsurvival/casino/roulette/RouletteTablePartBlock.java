package dev.oneforallsurvival.casino.roulette;

import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Un bloc de collision de la table de roulette : invisible (le modèle du bloc principal déborde sur lui), plein à la
 * hauteur de la table, relié à son bloc principal par sa position dans l'emprise. Un clic droit ouvre le tapis comme sur le
 * bloc principal ; le casser (équipe seulement) casse toute la table.
 */
public final class RouletteTablePartBlock extends HorizontalDirectionalBlock {

    public static final IntegerProperty SIDE = IntegerProperty.create("side", 0, 2);
    public static final IntegerProperty DEPTH = IntegerProperty.create("depth", 0, 1);
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, RouletteTableBlock.TOP, 16.0D);

    public RouletteTablePartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIDE, 0).setValue(DEPTH, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SIDE, DEPTH);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Le bloc principal de cette table. */
    public static BlockPos mainOf(BlockPos pos, BlockState state) {
        return RouletteFootprint.mainOf(pos, state.getValue(FACING), state.getValue(SIDE), state.getValue(DEPTH));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        BlockPos main = mainOf(pos, state);
        if (level.getBlockState(main).is(CasinoRegistry.ROULETTE_TABLE.get())) {
            return level.getBlockState(main).use(level, player, hand, hit.withPosition(main));
        }
        return InteractionResult.PASS;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(CasinoRegistry.ROULETTE_TABLE_ITEM.get());
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return CasinoRules.moveProgress(player, state, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            RouletteTableBlock.tellWhyNot(serverPlayer);
        }
    }

    /** Casser un bloc de collision casse toute la table : le bloc principal rend son objet (hors créatif). */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BlockPos main = mainOf(pos, state);
        if (level instanceof ServerLevel server && server.getBlockState(main).is(CasinoRegistry.ROULETTE_TABLE.get())) {
            server.destroyBlock(main, !player.isCreative(), player);
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Une collision retirée autrement (explosion, commande) casse aussi la table. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            BlockPos main = mainOf(pos, state);
            if (server.getBlockState(main).is(CasinoRegistry.ROULETTE_TABLE.get())) {
                server.destroyBlock(main, true);
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    /** Message de refus de casse, factorisé avec le bloc principal. */
    static void tell(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(RouletteTableBlock.MESSAGE + key), true);
    }
}
