package dev.oneforallsurvival.hospital.power;

import dev.oneforallsurvival.hospital.HospitalRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlock;
import dev.oneforallsurvival.machine.MachineState;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Le coffret électrique médical : un boîtier de l'ingénieur, orienté, avec un voyant par état. Un clic droit dit où il
 * en est (blocs alimentés, réserve) sans rien ouvrir ; les voyants des blocs de la salle se dessinent côté client
 * ({@code CabinetRenderer}).
 */
public final class CabinetBlock extends ElectricMachineBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public CabinetBlock(Properties properties) {
        super(properties, () -> HospitalRegistry.CABINET_BE.get());
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FACING);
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
        return new CabinetBlockEntity(pos, state);
    }

    /** Le coffret est cassé ou emporté : le contenu de ses stations tombe à la position de leur bloc. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CabinetBlockEntity cabinet) {
            cabinet.releaseAllStations();
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof CabinetBlockEntity be) {
            MachineState machine = state.getValue(STATE);
            Component message = switch (machine) {
                case FAULT -> Component.translatable("message.oneforallsurvival.hospital.cabinet.fault");
                case NO_POWER -> Component.translatable("message.oneforallsurvival.hospital.cabinet.no_power",
                        be.room().size());
                case STOPPED -> Component.translatable("message.oneforallsurvival.hospital.cabinet.empty",
                        (int) be.radius());
                case RUNNING -> Component.translatable("message.oneforallsurvival.hospital.cabinet.running",
                        be.room().size(), be.energy().getEnergyStored(), be.energy().getMaxEnergyStored());
            };
            player.displayClientMessage(message, true);
        }
        return InteractionResult.CONSUME;
    }
}
