package dev.oneforallsurvival.smoking.hookah;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Une chicha posée (features 124 à 128 et 139). La prise de son premier tuyau fait face à qui la pose. Trois sous-classes,
 * une par modèle : leurs tuyaux au repos sont des propriétés du bloc, que le jeu définit dès la construction.
 */
public abstract class HookahBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** Chargée et allumée : la braise est visible. */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Quelqu'un aspire : la braise est plus vive. */
    public static final BooleanProperty DRAWING = BooleanProperty.create("drawing");
    private static final List<BooleanProperty> TAKEN = List.of(BooleanProperty.create("taken_0"),
            BooleanProperty.create("taken_1"), BooleanProperty.create("taken_2"), BooleanProperty.create("taken_3"));

    /** Vase et socle, tige, plateau, tige haute, foyer : au plus près du modèle. */
    private static final VoxelShape SMALL_SHAPE = Shapes.or(
            Block.box(4.0, 0.0, 4.0, 12.0, 6.4, 12.0),
            Block.box(7.0, 6.4, 7.0, 9.0, 10.4, 9.0),
            Block.box(5.3, 10.4, 5.3, 10.7, 10.8, 10.7),
            Block.box(7.0, 10.8, 7.0, 9.0, 12.8, 9.0),
            Block.box(6.5, 12.8, 6.5, 9.5, 15.0, 9.5));
    private static final VoxelShape GRAND_SHAPE = Shapes.or(
            Block.box(2.2, 0.0, 2.2, 13.8, 9.6, 13.8),
            Block.box(5.9, 9.6, 5.9, 10.1, 11.4, 10.1),
            Block.box(7.0, 11.4, 7.0, 9.0, 18.2, 9.0),
            Block.box(4.2, 18.2, 4.2, 11.8, 18.5, 11.8),
            Block.box(7.0, 18.5, 7.0, 9.0, 21.3, 9.0),
            Block.box(5.9, 21.3, 5.9, 10.1, 24.0, 10.1));

    protected HookahBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false)
                .setValue(DRAWING, false);
        for (int i = 0; i < kind().hoses(); i++) {
            state = state.setValue(taken(i), false);
        }
        registerDefaultState(state);
    }

    public abstract HookahKind kind();

    public static BooleanProperty taken(int outlet) {
        return TAKEN.get(outlet);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, DRAWING);
        for (int i = 0; i < kind().hoses(); i++) {
            builder.add(taken(i));
        }
    }

    @Override
    @Nullable
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // La grande dépasse d'un demi-bloc : il faut de la place au-dessus.
        if (kind().height() > 1.0D) {
            BlockPos above = context.getClickedPos().above();
            if (context.getLevel().isOutsideBuildHeight(above)
                    || !context.getLevel().getBlockState(above).canBeReplaced(context)) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind() == HookahKind.GRAND ? GRAND_SHAPE : SMALL_SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return !state.getValue(LIT) ? 0 : state.getValue(DRAWING) ? 9 : 5;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HookahBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> given) {
        return level.isClientSide ? null
                : createTickerHelper(given, HookahRegistry.BLOCK_ENTITY.get(), HookahBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof HookahBlockEntity hookah) {
            hookah.refresh();
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) {
            return InteractionResult.PASS;
        }
        return HookahUse.use(level, pos, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof HookahBlockEntity hookah) {
            HookahHoses.releaseAll(hookah);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        ItemStack stack = new ItemStack(this);
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof HookahBlockEntity hookah) {
            hookah.saveToDrop(stack);
        }
        return List.of(stack);
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        ItemStack stack = new ItemStack(this);
        // Le bloc pioché au clic molette garde sa couleur, jamais son contenu.
        if (level.getBlockEntity(pos) instanceof HookahBlockEntity hookah) {
            HookahItem.setColor(stack, hookah.color());
        }
        return stack;
    }

    /** La petite, un tuyau. */
    public static final class Single extends HookahBlock {
        public Single(Properties properties) {
            super(properties);
        }

        @Override
        public HookahKind kind() {
            return HookahKind.SINGLE;
        }
    }

    /** Deux tuyaux opposés. */
    public static final class Double extends HookahBlock {
        public Double(Properties properties) {
            super(properties);
        }

        @Override
        public HookahKind kind() {
            return HookahKind.DOUBLE;
        }
    }

    /** La grande, quatre tuyaux. */
    public static final class Grand extends HookahBlock {
        public Grand(Properties properties) {
            super(properties);
        }

        @Override
        public HookahKind kind() {
            return HookahKind.GRAND;
        }
    }
}
