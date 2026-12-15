package dev.oneforallsurvival.farm.greenhouse;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Le menu du contrôleur : aucune case, seulement des nombres suivis par le serveur que l'écran lit côté client. */
public final class GreenhouseControllerMenu extends AbstractContainerMenu {

    private static final double MAX_DISTANCE_SQR = 64;

    private final BlockPos pos;
    private final ContainerData data;
    @Nullable
    private final GreenhouseControllerBlockEntity entity;

    /** Côté serveur. */
    public GreenhouseControllerMenu(int containerId, GreenhouseControllerBlockEntity be, BlockPos pos) {
        this(containerId, be.data(), pos, be);
    }

    /** Côté client : des nombres que le serveur tient à jour. */
    public static GreenhouseControllerMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buf) {
        return new GreenhouseControllerMenu(containerId, new SimpleContainerData(GreenhouseControllerBlockEntity.DATA_COUNT),
                buf.readBlockPos(), null);
    }

    private GreenhouseControllerMenu(int containerId, ContainerData data, BlockPos pos,
            @Nullable GreenhouseControllerBlockEntity entity) {
        super(GreenhouseRegistry.CONTROLLER_MENU.get(), containerId);
        this.entity = entity;
        this.pos = pos.immutable();
        this.data = data;
        addDataSlots(data);
    }

    public BlockPos pos() {
        return pos;
    }

    public int value(int index) {
        return data.get(index);
    }

    /** Où est l'ouverture (ou le toit non vitré), en coordonnées du monde. */
    public BlockPos openingAt() {
        return pos.offset(value(GreenhouseControllerBlockEntity.DATA_DX), value(GreenhouseControllerBlockEntity.DATA_DY),
                value(GreenhouseControllerBlockEntity.DATA_DZ));
    }

    public GreenhouseScan.Status status() {
        return GreenhouseScan.Status.byOrdinal(value(GreenhouseControllerBlockEntity.DATA_STATUS));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (entity != null && entity.isRemoved()) {
            return false;
        }
        return player.level().getBlockState(pos).is(GreenhouseRegistry.CONTROLLER.get())
                && player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }
}
