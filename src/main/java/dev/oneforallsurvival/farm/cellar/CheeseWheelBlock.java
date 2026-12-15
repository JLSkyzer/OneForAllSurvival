package dev.oneforallsurvival.farm.cellar;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.items.ItemHandlerHelper;

/**
 * La meule de fromage posée : elle vieillit seule (jeune, affinée, vieille), et se découpe au couteau (tag
 * {@code forge:tools/knives}, ceux de Farmer's Delight) en {@value #PORTIONS} portions de l'étage du moment. Ouverte à
 * tous : la découper et manger les portions ne demandent aucun métier. Cassée entière, elle rend la meule avec son âge ;
 * entamée, ses portions restantes (jamais une meule entière : pas de duplication).
 */
public final class CheeseWheelBlock extends BaseEntityBlock {

    public static final int PORTIONS = 4;
    public static final IntegerProperty CUT = IntegerProperty.create("cut", 0, PORTIONS - 1);
    public static final EnumProperty<CheeseStage> STAGE = EnumProperty.create("stage", CheeseStage.class);

    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 8, 15);

    public CheeseWheelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CUT, 0).setValue(STAGE, CheeseStage.YOUNG));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CUT, STAGE);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, net.minecraft.core.Direction direction, BlockState neighbor,
            net.minecraft.world.level.LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return direction == net.minecraft.core.Direction.DOWN && !state.canSurvive(level, pos)
                ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CheeseWheelBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> given) {
        return level.isClientSide ? null
                : createTickerHelper(given, CellarRegistry.CHEESE_WHEEL_BE.get(), CheeseWheelBlockEntity::serverTick);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        // Le couteau peut être dans l'une ou l'autre main : le clic de la main libre ne doit pas masquer l'autre.
        InteractionHand knifeHand = player.getMainHandItem().is(CellarTags.KNIVES) ? InteractionHand.MAIN_HAND
                : player.getOffhandItem().is(CellarTags.KNIVES) ? InteractionHand.OFF_HAND : null;
        if (knifeHand == null) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable("message.oneforallsurvival.cheese.need_knife"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof CheeseWheelBlockEntity be)) {
            return InteractionResult.PASS;
        }
        be.settle();
        ItemStack slice = new ItemStack(CellarRegistry.slice(be.stage()).get());
        ItemHandlerHelper.giveItemToPlayer(player, slice);
        InteractionHand used = knifeHand;
        player.getItemInHand(used).hurtAndBreak(1, player, p -> p.broadcastBreakEvent(used));
        level.playSound(null, pos, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.BLOCKS, 0.8F, 1.2F);
        int cut = state.getValue(CUT) + 1;
        if (cut >= PORTIONS) {
            level.removeBlock(pos, false);
        } else {
            level.setBlock(pos, state.setValue(CUT, cut), 3);
        }
        return InteractionResult.CONSUME;
    }

    /** Entière : la meule et son âge. Entamée : les portions restantes, de l'étage du moment. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = new ArrayList<>();
        BlockEntity be = builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        CheeseStage stage = be instanceof CheeseWheelBlockEntity w ? w.stage() : state.getValue(STAGE);
        int cut = state.getValue(CUT);
        if (cut == 0) {
            ItemStack wheel = new ItemStack(CellarRegistry.CHEESE_WHEEL_ITEM.get());
            if (be instanceof CheeseWheelBlockEntity w) {
                CheeseWheelItem.setAge(wheel, w.age());
            }
            drops.add(wheel);
        } else {
            drops.add(new ItemStack(CellarRegistry.slice(stage).get(), PORTIONS - cut));
        }
        return drops;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(CellarRegistry.CHEESE_WHEEL_ITEM.get());
    }
}
