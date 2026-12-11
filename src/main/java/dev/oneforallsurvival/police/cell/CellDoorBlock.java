package dev.oneforallsurvival.police.cell;

import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.RestraintRules;
import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;

/**
 * La porte de cellule (feature 61). Déverrouillée, tout le monde l'ouvre et la ferme ; verrouillée, seuls la police et
 * l'équipe l'ouvrent ou la cassent, et ni la redstone, ni un piston, ni une explosion, ni son support retiré ne la font
 * céder. Un policier la verrouille et la déverrouille accroupi, la main vide.
 */
public final class CellDoorBlock extends DoorBlock {

    public static final BooleanProperty LOCKED = BooleanProperty.create("locked");

    private static final String MESSAGE = "message.oneforallsurvival.cell.";

    public CellDoorBlock(Properties properties) {
        super(properties, BlockSetType.IRON);
        registerDefaultState(defaultBlockState().setValue(LOCKED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LOCKED);
    }

    /** La police ou l'équipe, debout et libre de ses mains : seuls à passer outre le verrou. */
    public static boolean keyHolder(Player player) {
        return player instanceof ServerPlayer officer && !(officer instanceof FakePlayer)
                && RoleGate.canDoPoliceWork(officer) && !DownedService.isDowned(officer)
                && PoliceRestraints.may(officer, RestraintRules.Gesture.USE_ITEM);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        boolean locked = state.getValue(LOCKED);
        boolean holder = keyHolder(player);
        if (holder && player.isShiftKeyDown() && player.getItemInHand(hand).isEmpty()) {
            if (!locked && state.getValue(OPEN)) {
                swing(player, level, pos, state, false);
                state = level.getBlockState(pos);
            }
            setLocked(level, pos, !locked);
            level.playSound(null, pos, type().trapdoorClose(), SoundSource.BLOCKS, 1.0f, 0.6f);
            player.displayClientMessage(Component.translatable(MESSAGE + (locked ? "unlocked_now" : "locked_now")),
                    true);
            return InteractionResult.CONSUME;
        }
        if (locked && !holder) {
            player.displayClientMessage(Component.translatable(MESSAGE + "locked"), true);
            return InteractionResult.CONSUME;
        }
        // Fermée à clé avec quelqu'un à incarcérer ou détenu derrière : l'écran de la cellule.
        if (locked && !state.getValue(OPEN) && !player.isShiftKeyDown() && player instanceof ServerPlayer officer
                && CellService.openScreen(officer, lower(state, pos))) {
            return InteractionResult.CONSUME;
        }
        swing(player, level, pos, state, !state.getValue(OPEN));
        return InteractionResult.CONSUME;
    }

    /** Ouvre la porte de moitié basse {@code door} sans toucher au verrou (le bouton de l'écran). */
    void open(Player player, Level level, BlockPos door) {
        BlockState state = level.getBlockState(door);
        if (state.is(this) && !state.getValue(OPEN)) {
            swing(player, level, door, state, true);
        }
    }

    private void swing(Player player, Level level, BlockPos pos, BlockState state, boolean open) {
        level.setBlock(pos, state.setValue(OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
        level.playSound(null, pos, open ? type().doorOpen() : type().doorClose(), SoundSource.BLOCKS, 1.0f,
                level.getRandom().nextFloat() * 0.1f + 0.9f);
        level.gameEvent(player, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
    }

    /** La position de la moitié basse de la porte dont {@code pos} est une moitié. */
    static BlockPos lower(BlockState state, BlockPos pos) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
    }

    /** Écrit le verrou sur les deux moitiés. */
    public void setLocked(Level level, BlockPos pos, boolean locked) {
        BlockPos base = lower(level.getBlockState(pos), pos);
        for (BlockPos half : new BlockPos[] {base, base.above()}) {
            BlockState state = level.getBlockState(half);
            if (state.is(this)) {
                level.setBlock(half, state.setValue(LOCKED, locked), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** La redstone ne l'ouvre pas : le signal n'est jamais lu, ni après la pose ni à la pose. */
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean isMoving) {}

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(OPEN, false).setValue(POWERED, false);
    }

    /** Verrouillée, elle tient même sans son support. */
    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return state.getValue(LOCKED) && state.getValue(HALF) == DoubleBlockHalf.LOWER
                || super.canSurvive(state, level, pos);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return state.getValue(LOCKED) ? 3_600_000f : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return !state.getValue(LOCKED) && super.canEntityDestroy(state, level, pos, entity);
    }

    /** Verrouillée, seul un porteur de clé la casse. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        if (state.getBlock() instanceof CellDoorBlock && state.getValue(LOCKED) && !keyHolder(event.getPlayer())) {
            event.setCanceled(true);
            event.getPlayer().displayClientMessage(Component.translatable(MESSAGE + "locked"), true);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip,
            TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.oneforallsurvival.cell_door").withStyle(ChatFormatting.GRAY));
    }
}
