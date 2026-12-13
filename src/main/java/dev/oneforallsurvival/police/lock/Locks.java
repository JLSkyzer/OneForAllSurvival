package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.cell.CellDoorBlock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** La seule porte d'entrée vers les serrures : qui peut ouvrir, vider ou casser un bloc. */
public final class Locks {

    static final String MESSAGE = "message.oneforallsurvival.lock.";

    /** Le mandat (branché par le paquet {@code warrant}) : ce joueur peut-il ouvrir la serrure de cette case ? */
    private static BiPredicate<ServerPlayer, BlockPos> warrant = (player, pos) -> false;

    private Locks() {}

    public static void useWarrant(BiPredicate<ServerPlayer, BlockPos> check) {
        warrant = check;
    }

    public static boolean lockable(BlockState state) {
        return (state.getBlock() instanceof DoorBlock && !(state.getBlock() instanceof CellDoorBlock))
                || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock
                || state.getBlock() instanceof ChestBlock || state.getBlock() instanceof BarrelBlock;
    }

    /** Les cases qu'une seule serrure ferme : les deux moitiés d'une porte ou d'un double coffre, sinon la case. */
    public static List<BlockPos> parts(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock && state.hasProperty(DoorBlock.HALF)) {
            BlockPos other = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            if (level.getBlockState(other).is(state.getBlock())) {
                return List.of(pos.immutable(), other.immutable());
            }
        }
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.getBlockState(other).is(state.getBlock())) {
                return List.of(pos.immutable(), other.immutable());
            }
        }
        return List.of(pos.immutable());
    }

    /**
     * La serrure de ce bloc (ou de son autre moitié). Une serrure restée sur une case qui ne porte plus de bloc
     * verrouillable (bloc ôté par une commande) est oubliée ici.
     */
    public static Optional<LockStore.Lock> lockAt(ServerLevel level, BlockPos pos) {
        LockStore store = LockStore.get(level);
        if (store.isEmpty() || !level.isLoaded(pos)) {
            return Optional.empty();
        }
        if (!lockable(level.getBlockState(pos))) {
            store.remove(pos);
            return Optional.empty();
        }
        for (BlockPos part : parts(level, pos)) {
            Optional<LockStore.Lock> lock = store.at(part);
            if (lock.isPresent()) {
                return lock;
            }
        }
        return Optional.empty();
    }

    /** Vrai si une serrure ferme ce bloc (présente et non forcée). */
    public static boolean isShut(ServerLevel level, BlockPos pos) {
        return lockAt(level, pos).map(lock -> LockRules.shut(true, lock.forced())).orElse(false);
    }

    public static boolean hasKey(Player player, UUID id) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(PoliceRegistry.KEY.get()) && id.equals(LockCodes.read(stack))) {
                return true;
            }
        }
        return false;
    }

    public static boolean staff(Player player) {
        return (player.isCreative() && player.hasPermissions(2)) || player.isSpectator();
    }

    public static boolean mayOpen(ServerPlayer player, ServerLevel level, BlockPos pos) {
        LockStore.Lock lock = lockAt(level, pos).orElse(null);
        if (lock == null || lock.forced()) {
            return true;
        }
        return LockRules.mayOpen(true, hasKey(player, lock.id()), staff(player), warrant.test(player, pos));
    }

    public static boolean mayBreak(Player player, ServerLevel level, BlockPos pos) {
        LockStore.Lock lock = lockAt(level, pos).orElse(null);
        return lock == null || LockRules.mayBreak(!lock.forced(), hasKey(player, lock.id()), staff(player));
    }

    /** Pose (ou repose) la serrure sur toutes les cases du bloc, puis ferme les menus qu'un autre avait ouverts. */
    public static void put(ServerLevel level, BlockPos pos, LockStore.Lock lock) {
        LockStore store = LockStore.get(level);
        for (BlockPos part : parts(level, pos)) {
            store.put(part, lock);
            LockSync.changed(level, part);
        }
        for (ServerPlayer player : level.players()) {
            if (player.containerMenu instanceof ChestMenu && player.distanceToSqr(Vec3.atCenterOf(pos)) < 100
                    && !mayOpen(player, level, pos)) {
                player.closeContainer();
            }
        }
    }

    public static void clear(ServerLevel level, BlockPos pos) {
        LockStore store = LockStore.get(level);
        for (BlockPos part : parts(level, pos)) {
            if (store.remove(part)) {
                LockSync.changed(level, part);
            }
        }
    }
}
