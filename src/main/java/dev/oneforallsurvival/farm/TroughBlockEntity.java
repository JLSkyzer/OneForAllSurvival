package dev.oneforallsurvival.farm;

import dev.oneforallsurvival.farm.care.AnimalCare;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Le réservoir de l'abreuvoir : de l'eau seule, 8 000 mB, que les animaux à portée boivent par petites gorgées. */
public final class TroughBlockEntity extends BlockEntity {

    public static final int CAPACITY = 8_000;
    /** Les animaux boivent toutes les 5 minutes. */
    public static final int DRINK_PERIOD = 6_000;
    private static final String TANK = "tank";

    private final FluidTank tank = new FluidTank(CAPACITY, stack -> stack.getFluid() == Fluids.WATER) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            syncFill();
        }
    };
    private LazyOptional<IFluidHandler> handler = LazyOptional.of(() -> tank);
    private int cycle;

    public TroughBlockEntity(BlockPos pos, BlockState state) {
        super(FarmRegistry.TROUGH_BE.get(), pos, state);
    }

    public FluidTank tank() {
        return tank;
    }

    /** Le niveau montré par le bloc : 0 (vide) à 4 (plein), jamais 0 tant qu'il reste de l'eau. */
    private void syncFill() {
        if (level == null || level.isClientSide) {
            return;
        }
        int amount = tank.getFluidAmount();
        int fill = amount <= 0 ? 0 : Math.max(1, (int) Math.ceil(amount * 4.0D / CAPACITY));
        BlockState state = getBlockState();
        if (state.is(FarmRegistry.TROUGH.get()) && state.getValue(TroughBlock.FILL) != fill) {
            level.setBlock(worldPosition, state.setValue(TroughBlock.FILL, fill), 3);
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, TroughBlockEntity be) {
        if (++be.cycle < DRINK_PERIOD) {
            return;
        }
        be.cycle = 0;
        be.drink(level, pos);
    }

    /** Chaque animal d'élevage à portée boit sa gorgée ; l'abreuvoir ne descend jamais sous zéro. */
    public int drink(Level level, BlockPos pos) {
        int per = FarmConfig.troughDrinkMb();
        if (per <= 0 || tank.isEmpty()) {
            return 0;
        }
        AABB box = new AABB(pos).inflate(FarmConfig.careRadius());
        int animals = level.getEntitiesOfClass(Animal.class, box, a -> AnimalCare.isLivestock(a) && a.isAlive()).size();
        if (animals == 0) {
            return 0;
        }
        FluidStack drained = tank.drain(animals * per, IFluidHandler.FluidAction.EXECUTE);
        return drained.getAmount();
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return handler.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        handler.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        handler = LazyOptional.of(() -> tank);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TANK, tank.writeToNBT(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        tank.readFromNBT(tag.getCompound(TANK));
    }
}
