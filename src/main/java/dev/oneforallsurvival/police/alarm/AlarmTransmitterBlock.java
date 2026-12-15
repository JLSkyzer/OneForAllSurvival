package dev.oneforallsurvival.police.alarm;

import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.police.PoliceRegistry;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Le bloc du transmetteur d'alarme (lot P5, tâche 4). Un signal de redstone reçu sur n'importe quelle face le déclenche, une
 * seule fois par front montant ({@link #TRIGGERED}, comme un distributeur) : plaque de pression, détecteur, bloc forcé d'un
 * crochetage réussi, enregistreur de passage. Le nom se donne en le renommant à l'enclume avant la pose, ou en cliquant le
 * bloc posé avec une étiquette nommée. Un clic main vide dit son nom et s'il a du courant.
 */
public final class AlarmTransmitterBlock extends ElectricMachineBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** Le signal est présent : la sirène de la face est allumée. */
    public static final BooleanProperty TRIGGERED = BooleanProperty.create("triggered");

    public AlarmTransmitterBlock(Properties properties) {
        super(properties, () -> PoliceRegistry.ALARM_TRANSMITTER_BE.get());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TRIGGERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING, TRIGGERED);
    }

    @Nullable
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
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AlarmTransmitterBlockEntity(pos, state);
    }

    /** Le poseur devient le propriétaire ; un objet renommé donne son nom au transmetteur. */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AlarmTransmitterBlockEntity alarm) {
            if (placer instanceof ServerPlayer player) {
                alarm.setOwner(player.getUUID(), player.getGameProfile().getName());
            }
            if (stack.hasCustomHoverName()) {
                alarm.setLabel(stack.getHoverName().getString());
            }
        }
    }

    /** Front montant du signal : un seul déclenchement, tant que le signal reste. */
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean isMoving) {
        if (level.isClientSide) {
            return;
        }
        boolean signal = level.hasNeighborSignal(pos);
        boolean was = state.getValue(TRIGGERED);
        if (signal != was) {
            level.setBlock(pos, state.setValue(TRIGGERED, signal), Block.UPDATE_CLIENTS);
            if (AlarmRules.risingEdge(was, signal) && level.getBlockEntity(pos) instanceof AlarmTransmitterBlockEntity alarm) {
                alarm.trigger();
            }
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer) || !(level.getBlockEntity(pos) instanceof AlarmTransmitterBlockEntity alarm)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.NAME_TAG) && held.hasCustomHoverName()) {
            alarm.setLabel(held.getHoverName().getString());
            player.displayClientMessage(Component.translatable("message.oneforallsurvival.alarm.named",
                    alarm.displayName()), true);
            return InteractionResult.CONSUME;
        }
        if (hand != InteractionHand.MAIN_HAND || !held.isEmpty()) {
            return InteractionResult.PASS;
        }
        player.displayClientMessage(Component.translatable(alarm.isPowered()
                ? "message.oneforallsurvival.alarm.status.powered" : "message.oneforallsurvival.alarm.status.silent",
                alarm.displayName()), true);
        return InteractionResult.CONSUME;
    }
}
