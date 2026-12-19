package dev.oneforallsurvival.lore;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Un document de lore posé : petit bloc plat (feuille, dossier, carnet, cassette ou clé USB selon {@link #SHAPE}), orienté
 * selon {@link #FACING}. Clic droit : le document s'ouvre. Accroupi + clic droit par le staff en créatif : la forme suivante.
 * Il se protège comme le mécanisme ancien (voir {@link LoreBlocks}).
 */
public final class LoreDocumentBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<LoreShape> SHAPE = EnumProperty.create("shape", LoreShape.class);

    public LoreDocumentBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH)
                .setValue(SHAPE, LoreShape.SHEET));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SHAPE);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return LoreBlocks.FLAT_2PX;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return LoreBlocks.FLAT_2PX;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LoreDocumentBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown() && LoreRules.canStaffEdit(player)) {
            level.setBlock(pos, state.setValue(SHAPE, state.getValue(SHAPE).next()), Block.UPDATE_ALL);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer serveur && level.getBlockEntity(pos) instanceof LoreDocumentBlockEntity be) {
            String id = be.documentId();
            if (LoreCatalog.get().find(id).isPresent()) {
                LoreNetwork.openDocument(serveur, id);
            } else {
                serveur.displayClientMessage(Component.translatable("message.oneforallsurvival.lore.unknown_document"), true);
            }
        }
        return InteractionResult.CONSUME;
    }
}
