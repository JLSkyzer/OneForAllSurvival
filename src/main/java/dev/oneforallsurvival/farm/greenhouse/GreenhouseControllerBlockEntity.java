package dev.oneforallsurvival.farm.greenhouse;

import dev.oneforallsurvival.food.FoodRegistry;
import dev.oneforallsurvival.machine.ElectricMachineBlockEntity;
import dev.oneforallsurvival.machine.MachineState;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;

/**
 * Le contrôleur de serre : une machine électrique du socle commun qui surveille un volume clos de verre.
 *
 * <p>Le volume est relevé tous les {@link GreenhouseConfig#scanTicks()} ticks (et à l'ouverture de l'écran), jamais à chaque
 * tick : la liste des cultures et des terres est gardée de relevé en relevé. La machine travaille quand le volume est complet et
 * qu'il y a une culture ou une terre ; alors, à chaque tick, elle donne aux cultures des ticks aléatoires en plus (voir
 * {@link GreenhouseGrowth}, plafonnés) et, toutes les {@link GreenhouseConfig#moisturePeriod()} ticks, arrose avec l'eau potable
 * de son réservoir les terres sans eau voisine. Sans courant, en panne ou ouverte, elle ne fait rien : aucune culture n'est touchée.
 */
public final class GreenhouseControllerBlockEntity extends ElectricMachineBlockEntity {

    public static final int CAPACITY = 3000;
    public static final int MAX_RECEIVE = 60;
    public static final int TANK_CAPACITY = 4000;

    // Nombres lus par le menu (16 bits chacun : l'ouverture est donnée relativement au contrôleur).
    public static final int DATA_STATE = 0;
    public static final int DATA_ENERGY = 1;
    public static final int DATA_CAPACITY = 2;
    public static final int DATA_WATER = 3;
    public static final int DATA_STATUS = 4;
    public static final int DATA_DX = 5;
    public static final int DATA_DY = 6;
    public static final int DATA_DZ = 7;
    public static final int DATA_CELLS = 8;
    public static final int DATA_CROPS = 9;
    public static final int DATA_CONDITION = 10;
    public static final int DATA_MULTIPLIER = 11;
    public static final int DATA_COUNT = 12;

    private static final String TAG_WATER = "water";

    private final FluidTank tank = new FluidTank(TANK_CAPACITY,
            stack -> stack.getFluid().isSame(FoodRegistry.POTABLE_WATER.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };

    /** Ce que voient les tuyaux : de l'eau potable entre, rien ne sort. */
    private final IFluidHandler pipes = new IFluidHandler() {
        @Override
        public int getTanks() {
            return 1;
        }

        @NotNull
        @Override
        public FluidStack getFluidInTank(int index) {
            return tank.getFluid().copy();
        }

        @Override
        public int getTankCapacity(int index) {
            return TANK_CAPACITY;
        }

        @Override
        public boolean isFluidValid(int index, @NotNull FluidStack stack) {
            return tank.isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return tank.fill(resource, action);
        }

        @NotNull
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @NotNull
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    };

    private LazyOptional<IFluidHandler> fluidCap = LazyOptional.of(() -> pipes);

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            GreenhouseScan.Result r = result;
            BlockPos at = r == null ? null : r.at();
            return switch (index) {
                case DATA_STATE -> state().ordinal();
                case DATA_ENERGY -> energy().getEnergyStored();
                case DATA_CAPACITY -> energy().getMaxEnergyStored();
                case DATA_WATER -> tank.getFluidAmount();
                case DATA_STATUS -> r == null ? GreenhouseScan.Status.OPEN.ordinal() : r.status().ordinal();
                case DATA_DX -> at == null ? 0 : clamp(at.getX() - worldPosition.getX());
                case DATA_DY -> at == null ? 0 : clamp(at.getY() - worldPosition.getY());
                case DATA_DZ -> at == null ? 0 : clamp(at.getZ() - worldPosition.getZ());
                case DATA_CELLS -> r == null ? 0 : Math.min(r.cells().size(), Short.MAX_VALUE);
                case DATA_CROPS -> Math.min(crops.size(), Short.MAX_VALUE);
                case DATA_CONDITION -> (int) Math.round(condition());
                case DATA_MULTIPLIER -> (int) Math.round(GreenhouseConfig.multiplier() * 10);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    };

    private static int clamp(int offset) {
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, offset));
    }

    @Nullable
    private GreenhouseScan.Result result;
    private long nextScan;
    private final List<BlockPos> crops = new ArrayList<>();
    private final List<BlockPos> farmland = new ArrayList<>();
    private double credit;
    /** Culture suivante à faire pousser : à tour de rôle, pour que toutes aient la même part. */
    private int cursor;
    private int moistureClock;
    private RandomSource random = RandomSource.create();
    /** Compteurs d'essai, non sauvegardés : croissances données en plus, relevés faits. */
    private long extraGrowths;
    private int scans;

    public GreenhouseControllerBlockEntity(BlockPos pos, BlockState state) {
        super(GreenhouseRegistry.CONTROLLER_BE.get(), pos, state, CAPACITY, MAX_RECEIVE);
    }

    public ContainerData data() {
        return data;
    }

    public IFluidHandler pipes() {
        return pipes;
    }

    public FluidTank tank() {
        return tank;
    }

    @Nullable
    public GreenhouseScan.Result result() {
        return result;
    }

    public int cropCount() {
        return crops.size();
    }

    public int farmlandCount() {
        return farmland.size();
    }

    public long extraGrowths() {
        return extraGrowths;
    }

    public int scans() {
        return scans;
    }

    /** Pour les messages d'échec des essais : l'état utile en une ligne. */
    public String resume() {
        return "état " + state() + ", relevé " + (result == null ? "aucun" : result.status()) + ", cultures " + crops.size()
                + ", terres " + farmland.size() + ", crédit " + credit + ", énergie " + energy().getEnergyStored();
    }

    /** Essais seulement : le tirage au sort des ticks aléatoires donnés aux cultures (un tirage qui fait toujours pousser, par exemple). */
    public void setRandomForTest(RandomSource random) {
        this.random = random;
    }

    /** Cette case est-elle dans le volume, la serre étant complète et en marche ? */
    boolean isRunningOver(BlockPos pos) {
        GreenhouseScan.Result r = result;
        return r != null && r.complete() && state() == MachineState.RUNNING && r.cells().contains(pos);
    }

    // ---------------------------------------------------------------------------------------------
    // Relevé du volume
    // ---------------------------------------------------------------------------------------------

    /** Relit le volume tout de suite (écran ouvert, essais). Sans effet côté client. */
    public void scanNow() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        scans++;
        GreenhouseScan.World world = new GreenhouseScan.World() {
            @Override
            public boolean wall(BlockPos pos) {
                if (!server.isLoaded(pos)) {
                    return false;
                }
                BlockState s = server.getBlockState(pos);
                return s.getBlock() instanceof GreenhouseControllerBlock || s.is(GreenhouseCrops.GLASS)
                        || s.isSolidRender(server, pos) || closedDoor(s);
            }

            @Override
            public boolean glass(BlockPos pos) {
                return server.isLoaded(pos) && server.getBlockState(pos).is(GreenhouseCrops.GLASS);
            }

            @Override
            public boolean exposed(BlockPos pos) {
                return server.isLoaded(pos) && server.canSeeSky(pos);
            }
        };
        result = GreenhouseScan.scan(worldPosition, world, GreenhouseConfig.maxWidth(), GreenhouseConfig.maxHeight());
        crops.clear();
        farmland.clear();
        if (result.complete()) {
            for (BlockPos cell : result.cells()) {
                BlockState s = server.getBlockState(cell);
                if (GreenhouseCrops.isCrop(s)) {
                    crops.add(cell);
                }
                if (s.getBlock() instanceof FarmBlock) {
                    farmland.add(cell);
                }
                BlockPos below = cell.below();
                if (!result.cells().contains(below) && server.getBlockState(below).getBlock() instanceof FarmBlock) {
                    farmland.add(below);
                }
            }
        }
        nextScan = server.getGameTime() + GreenhouseConfig.scanTicks();
    }

    private static boolean closedDoor(BlockState s) {
        return (s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS) || s.is(BlockTags.FENCE_GATES))
                && s.hasProperty(BlockStateProperties.OPEN) && !s.getValue(BlockStateProperties.OPEN);
    }

    // ---------------------------------------------------------------------------------------------
    // Travail
    // ---------------------------------------------------------------------------------------------

    @Override
    protected boolean wantsToWork() {
        GreenhouseScan.Result r = result;
        return r != null && r.complete() && (!crops.isEmpty() || !farmland.isEmpty());
    }

    @Override
    protected int energyPerTick() {
        return GreenhouseConfig.energy();
    }

    @Override
    protected void workTick() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        grow(server);
        moistureClock++;
        if (moistureClock >= GreenhouseConfig.moisturePeriod()) {
            moistureClock = 0;
            water(server);
        }
    }

    private void grow(ServerLevel server) {
        int cap = GreenhouseConfig.maxGrowthsPerTick();
        credit += GreenhouseGrowth.perTick(crops.size(), GreenhouseConfig.multiplier(),
                server.getGameRules().getInt(GameRules.RULE_RANDOMTICKING));
        int due = GreenhouseGrowth.due(credit, cap);
        int done = 0;
        for (int attempt = 0; attempt < due * 2 && done < due && !crops.isEmpty(); attempt++) {
            cursor = (cursor + 1) % crops.size();
            BlockPos pos = crops.get(cursor);
            BlockState s = server.getBlockState(pos);
            if (GreenhouseCrops.isCrop(s) && s.isRandomlyTicking()) {
                s.randomTick(server, pos, random);
                done++;
            }
        }
        extraGrowths += done;
        credit = GreenhouseGrowth.carry(credit, done, cap);
    }

    private void water(ServerLevel server) {
        for (BlockPos pos : farmland) {
            if (tank.isEmpty()) {
                return;
            }
            BlockState s = server.getBlockState(pos);
            if (!(s.getBlock() instanceof FarmBlock)) {
                continue;
            }
            int moisture = s.getValue(FarmBlock.MOISTURE);
            if (moisture >= GreenhouseWater.MAX_MOISTURE || nearWater(server, pos)) {
                continue;
            }
            int points = GreenhouseWater.points(moisture, tank.getFluidAmount());
            if (points > 0) {
                tank.drain(points, IFluidHandler.FluidAction.EXECUTE);
                server.setBlock(pos, s.setValue(FarmBlock.MOISTURE, moisture + points), 2);
            }
        }
    }

    /** Comme la vanille : de l'eau à quatre blocs à plat, un bloc au-dessus. */
    private static boolean nearWater(ServerLevel level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 1, 4))) {
            if (level.getFluidState(p).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void afterTick(Level world, MachineState tickState) {
        if (world instanceof ServerLevel server && (result == null || server.getGameTime() >= nextScan)) {
            scanNow();
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Cycle de vie, faces, sauvegarde
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) {
            GreenhouseIndex.add(level, this);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) {
            GreenhouseIndex.remove(level, this);
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null) {
            GreenhouseIndex.remove(level, this);
        }
    }

    @NotNull
    @Override
    public <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluidCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        fluidCap = LazyOptional.of(() -> pipes);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put(TAG_WATER, tank.writeToNBT(new CompoundTag()));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        tank.readFromNBT(tag.getCompound(TAG_WATER));
    }
}
