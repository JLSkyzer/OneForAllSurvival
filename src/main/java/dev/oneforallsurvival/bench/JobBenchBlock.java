package dev.oneforallsurvival.bench;

import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.role.RoleGate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.network.NetworkHooks;

/** L'établi d'un métier : une machine électrique dont le clic droit ouvre le menu de commande à ce métier. */
public final class JobBenchBlock extends ElectricMachineBlock {

    /** Le devant de l'établi (le côté de l'étau et de la lampe vers le joueur qui le pose). */
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final Map<BenchKind, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(BenchKind.class);

    static {
        for (BenchKind kind : BenchKind.values()) {
            Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                VoxelShape shape = Shapes.empty();
                for (double[] b : JobBenchBoxes.of(kind, d)) {
                    shape = Shapes.or(shape, Block.box(b[0], b[1], b[2], b[3], b[4], b[5]));
                }
                shapes.put(d, shape);
            }
            SHAPES.put(kind, shapes);
        }
    }

    private final BenchKind kind;

    public JobBenchBlock(Properties properties, BenchKind kind) {
        super(properties, () -> BenchRegistry.blockEntityType(kind));
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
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
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(kind).get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JobBenchBlockEntity(kind, pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip,
            TooltipFlag flag) {
        // La paillasse et le bureau du policier disent à qui ils servent ; l'établi d'ingénieur garde son infobulle d'avant.
        if (kind != BenchKind.ENGINEER) {
            tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Le métier de cet établi. */
    public BenchKind kind() {
        return kind;
    }

    /** Ouvre le menu de cet établi au joueur, avec les catalogues et sa file ; le rôle est déjà vérifié. */
    void open(ServerPlayer player, BlockPos pos) {
        BenchNetwork.sendCatalogIfNeeded(player);
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new BenchMenu(id, inventory, pos, kind),
                        Component.translatable(getDescriptionId())),
                buf -> buf.writeBlockPos(pos));
        BenchNetwork.sendQueue(player, kind);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        // Réservé au métier (sauf l'agriculteur, ouvert à tous) : le refus est annoncé par RoleGate.
        if (player instanceof ServerPlayer serverPlayer
                && (kind.canUse(serverPlayer) || RoleGate.require(serverPlayer, kind.roleId(), kind.roleOnlyKey()))) {
            open(serverPlayer, pos);
        }
        return InteractionResult.CONSUME;
    }
}
