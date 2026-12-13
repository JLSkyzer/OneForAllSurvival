package dev.oneforallsurvival.farm.granary;

import dev.oneforallsurvival.farm.FarmRegistry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.network.NetworkHooks;

/**
 * Le grenier communal : ouvert à tous pour déposer, réservé aux ayants droit pour retirer. Il ne se casse qu'une fois
 * vide ; une commande de l'équipe l'efface avec son contenu, comme un coffre, et aucun piston ni engin ne l'emporte.
 */
public final class GranaryBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final String MESSAGE = "message.oneforallsurvival.granary.";

    /** La caisse sur cales et son toit de paille (voir {@code tools/gen_textures_a1.py}). */
    private static final VoxelShape SHAPE = Shapes.or(Block.box(1, 0, 1, 15, 12, 15), Block.box(0, 12, 0, 16, 14, 16),
            Block.box(2, 14, 2, 14, 16, 14));

    public GranaryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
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
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GranaryBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, pos);
        }
        return InteractionResult.CONSUME;
    }

    /** Ouvre le grenier à la première page. Ouvrir est permis à tous : déposer l'est. */
    public static boolean open(ServerPlayer player, BlockPos pos) {
        if (!(player.serverLevel().getBlockEntity(pos) instanceof GranaryBlockEntity granary) || player.isSpectator()) {
            return false;
        }
        Component title = Component.translatable(FarmRegistry.GRANARY.get().getDescriptionId());
        NetworkHooks.openScreen(player, new net.minecraft.world.SimpleMenuProvider(
                (id, inventory, p) -> new GranaryMenu(id, inventory, granary), title), buf -> {
                    buf.writeBlockPos(pos);
                    buf.writeVarInt(granary.items().getSlots());
                });
        if (player.containerMenu instanceof GranaryMenu) {
            GranaryService.send(player, granary, 0);
        }
        return true;
    }

    /** Aucune progression tant que le grenier a quelque chose ; côté client le contenu est inconnu. */
    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (level instanceof net.minecraft.server.level.ServerLevel
                && level.getBlockEntity(pos) instanceof GranaryBlockEntity granary && !granary.isEmpty()) {
            return 0.0F;
        }
        return player.getDigSpeed(state, pos) / 2.5F / 30.0F;
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof GranaryBlockEntity granary
                && !granary.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable(MESSAGE + "not_empty"), true);
        }
    }

    /** Aucun bris d'un grenier plein, quel que soit le chemin (créatif compris). Branché sur le bus de Forge. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getState().getBlock() instanceof GranaryBlock && event.getLevel().getBlockEntity(event.getPos())
                instanceof GranaryBlockEntity granary && !granary.isEmpty()) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                player.displayClientMessage(Component.translatable(MESSAGE + "not_empty"), true);
            }
        }
    }

    /** Retiré par le code sans avoir été vidé : le contenu tombe au sol, rien n'est perdu. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof GranaryBlockEntity granary) {
            for (int i = 0; i < granary.items().getSlots(); i++) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), granary.items().getStackInSlot(i));
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }
}
