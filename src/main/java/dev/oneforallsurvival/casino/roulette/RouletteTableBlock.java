package dev.oneforallsurvival.casino.roulette;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.casino.CasinoAccounts;
import dev.oneforallsurvival.casino.CasinoLinks;
import dev.oneforallsurvival.casino.CasinoRegistry;
import dev.oneforallsurvival.casino.CasinoRules;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.network.NetworkHooks;
import org.slf4j.Logger;

/**
 * La table de roulette (cahier du casino, feature 114) : le bloc principal d'une grande table de 3 x 2 blocs, entouré de
 * cinq blocs de collision invisibles ({@link RouletteTablePartBlock}). Elle ne se fabrique pas : l'équipe la donne. Elle est
 * reliée à un coffre de casino à la pose ({@link CasinoLinks}) : un gérant la relie au coffre de son statut, un membre de
 * l'équipe sans statut au coffre qu'il a retenu ; sans l'un ni l'autre la pose est refusée avec un message qui dit quoi faire.
 * Seule l'équipe la casse. Son état (mises, bornes, compte à rebours) vit dans {@link RouletteTables}.
 */
public final class RouletteTableBlock extends HorizontalDirectionalBlock implements EntityBlock {

    private static final Logger LOGGER = LogUtils.getLogger();
    public static final String MESSAGE = "message.oneforallsurvival.casino.roulette.";
    /** Hauteur de la table, en seizièmes de bloc. */
    public static final double TOP = 14.0D;
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, TOP, 16.0D);

    public RouletteTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RouletteTableBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ---------------------------------------------------------------------------------------------
    // Pose
    // ---------------------------------------------------------------------------------------------

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Player player = context.getPlayer();
        if (player == null || player instanceof FakePlayer) {
            return null;
        }
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!hasRoom(context.getLevel(), context.getClickedPos(), facing, context)) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable(MESSAGE + "place_no_room"), true);
                serverPlayer.containerMenu.sendAllDataToRemote();
            }
            return null;
        }
        if (context.getLevel() instanceof ServerLevel && player instanceof ServerPlayer serverPlayer) {
            CasinoLinks.Link link = CasinoLinks.resolve(serverPlayer);
            if (!link.linked()) {
                serverPlayer.displayClientMessage(Component.translatable(link.refusalKey()), true);
                serverPlayer.containerMenu.sendAllDataToRemote();
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    /** Les six emplacements de la table sont libres et dans le monde. */
    static boolean hasRoom(Level level, BlockPos main, Direction facing, BlockPlaceContext context) {
        for (BlockPos pos : RouletteFootprint.all(main, facing)) {
            if (!level.isInWorldBounds(pos)) {
                return false;
            }
            BlockState state = level.getBlockState(pos);
            if (pos.equals(main)) {
                continue;
            }
            if (!state.canBeReplaced()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel server) || !(placer instanceof ServerPlayer player)
                || player instanceof FakePlayer) {
            return;
        }
        CasinoLinks.Link link = CasinoLinks.resolve(player);
        if (!link.linked()) {
            server.removeBlock(pos, false);
            return;
        }
        build(server, pos, state.getValue(FACING), link.casino().get());
        LOGGER.info("Casino : {} a pose une table de roulette de {} en {}", player.getGameProfile().getName(),
                link.casino().get(), pos.toShortString());
    }

    /**
     * Pose les cinq blocs de collision autour du bloc principal déjà en place et note la table, reliée à ce casino : ce
     * que fait la pose d'un joueur, partagé avec les outils d'essai.
     */
    public static void build(ServerLevel server, BlockPos main, Direction facing, String casino) {
        for (int depth = 0; depth < 2; depth++) {
            for (int side = 0; side < 3; side++) {
                if (side == RouletteFootprint.MAIN_SIDE && depth == RouletteFootprint.MAIN_DEPTH) {
                    continue;
                }
                server.setBlock(RouletteFootprint.at(main, facing, side, depth),
                        CasinoRegistry.ROULETTE_TABLE_PART.get().defaultBlockState()
                                .setValue(HorizontalDirectionalBlock.FACING, facing)
                                .setValue(RouletteTablePartBlock.SIDE, side)
                                .setValue(RouletteTablePartBlock.DEPTH, depth), 3);
            }
        }
        RouletteTables.get(server.getServer()).register(GlobalPos.of(server.dimension(), main), casino);
    }

    // ---------------------------------------------------------------------------------------------
    // Retrait
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            RouletteTables.get(server.getServer()).remove(server.getServer(), GlobalPos.of(server.dimension(), pos));
            Direction facing = state.getValue(FACING);
            for (BlockPos part : RouletteFootprint.all(pos, facing)) {
                if (!part.equals(pos) && server.getBlockState(part).is(CasinoRegistry.ROULETTE_TABLE_PART.get())
                        && RouletteTablePartBlock.mainOf(part, server.getBlockState(part)).equals(pos)) {
                    server.setBlock(part, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        super.onRemove(state, level, pos, newState, moving);
    }

    // ---------------------------------------------------------------------------------------------
    // Ouverture
    // ---------------------------------------------------------------------------------------------

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer && !(player instanceof FakePlayer)) {
            open(serverPlayer, pos);
        }
        return InteractionResult.CONSUME;
    }

    /** Ouvre le tapis de la table en {@code pos} : tout joueur le peut, la table doit être notée. */
    public static boolean open(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(pos).is(CasinoRegistry.ROULETTE_TABLE.get())) {
            return false;
        }
        GlobalPos global = GlobalPos.of(level.dimension(), pos);
        RouletteTables tables = RouletteTables.get(level.getServer());
        RouletteTables.Entry entry = tables.at(global).orElse(null);
        if (entry == null || CasinoAccounts.get(level.getServer()).displayName(entry.casino()).isEmpty()) {
            player.displayClientMessage(Component.translatable(MESSAGE + "orphan"), true);
            return false;
        }
        String name = CasinoAccounts.get(level.getServer()).displayName(entry.casino()).get();
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new RouletteMenu(id, inventory, pos, true),
                        Component.literal(name)),
                buf -> buf.writeBlockPos(pos));
        tables.send(player, global, 0);
        return true;
    }

    // ---------------------------------------------------------------------------------------------
    // Casse
    // ---------------------------------------------------------------------------------------------

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return CasinoRules.moveProgress(player, state, pos);
    }

    @Override
    public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            tellWhyNot(serverPlayer);
        }
    }

    static void tellWhyNot(ServerPlayer player) {
        String why = CasinoRules.moveRefusal(player);
        if (why != null) {
            player.displayClientMessage(Component.translatable(
                    "message.oneforallsurvival.casino.roulette." + ("crouch".equals(why) ? "crouch" : "break_denied")), true);
        }
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        return List.of(new ItemStack(CasinoRegistry.ROULETTE_TABLE_ITEM.get()));
    }

    /** Filet de sécurité : un bris qui n'est pas permis est annulé, créatif compris. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        Block block = event.getState().getBlock();
        if (!(block instanceof RouletteTableBlock || block instanceof RouletteTablePartBlock)
                || !(event.getLevel() instanceof ServerLevel)) {
            return;
        }
        if (CasinoRules.moveRefusal(event.getPlayer()) != null) {
            event.setCanceled(true);
            if (event.getPlayer() instanceof ServerPlayer player) {
                tellWhyNot(player);
            }
        }
    }
}
