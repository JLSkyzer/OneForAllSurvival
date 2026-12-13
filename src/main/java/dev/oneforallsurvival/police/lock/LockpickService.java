package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.SafeBlock;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.town.TownBlockRules;
import dev.oneforallsurvival.economy.town.TreasuryBlock;
import dev.oneforallsurvival.police.PoliceAction;
import dev.oneforallsurvival.police.PoliceConfig;
import dev.oneforallsurvival.police.PoliceJournal;
import dev.oneforallsurvival.police.PoliceRegistry;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkHooks;

/** Le crochetage en cours de chaque joueur, sur le fil du serveur. */
public final class LockpickService {

    static final String MESSAGE = "message.oneforallsurvival.lockpick.";
    private static final double REACH = 5.0;
    private static final int COOLDOWN = 40;

    private record Attempt(BlockPos pos, LockpickRules.Target target, int ticks) {}

    private static final Map<UUID, Attempt> ATTEMPTS = new HashMap<>();
    private static DoubleSupplier roll = () -> Math.random() * 100;

    private LockpickService() {}

    /** Essais : des tirages choisis ; {@code null} rend le hasard. */
    public static void useRolls(DoubleSupplier source) {
        roll = source == null ? () -> Math.random() * 100 : source;
    }

    /** Ce que ce joueur forcerait sur cette case : {@code NONE} s'il n'y a rien, ou s'il y a déjà accès. */
    public static LockpickRules.Target target(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        if (Locks.lockable(state)) {
            return Locks.isShut(level, pos) && !Locks.mayOpen(player, level, pos)
                    ? LockpickRules.Target.LOCK : LockpickRules.Target.NONE;
        }
        if (state.is(EconomyRegistry.SAFE.get()) && level.getBlockEntity(pos) instanceof SafeBlockEntity safe) {
            return safe.owner() != null && !SafeBlock.mayAccess(player, safe.owner(), pos)
                    ? LockpickRules.Target.SAFE : LockpickRules.Target.NONE;
        }
        if (state.is(EconomyRegistry.MARKET_STALL.get())
                && level.getBlockEntity(pos) instanceof MarketStallBlockEntity stall) {
            return stall.owner() != null && !MarketStallBlock.mayManage(player, stall.owner())
                    ? LockpickRules.Target.STALL : LockpickRules.Target.NONE;
        }
        if (state.is(EconomyRegistry.TREASURY.get()) && TreasuryBlock.isNoted(level, pos)) {
            return TownBlockRules.mayOpenTreasury(player) ? LockpickRules.Target.NONE : LockpickRules.Target.TREASURY;
        }
        return LockpickRules.Target.NONE;
    }

    /** Côté client, qui ignore les droits : de quoi tendre le bras. Le serveur tranche. */
    public static boolean clientMayPick(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(EconomyRegistry.SAFE.get()) || state.is(EconomyRegistry.MARKET_STALL.get())
                || state.is(EconomyRegistry.TREASURY.get())) {
            return true;
        }
        return DistExecutor.unsafeCallWhenOn(Dist.CLIENT,
                () -> () -> dev.oneforallsurvival.police.lock.client.ClientLocks.shut(pos)) == Boolean.TRUE;
    }

    static int seconds(LockpickRules.Target target) {
        return switch (target) {
            case SAFE -> PoliceConfig.lockpickSafeSeconds();
            case STALL -> PoliceConfig.lockpickStallSeconds();
            default -> PoliceConfig.lockpickSeconds();
        };
    }

    public static boolean start(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        if (!LockProtection.able(player) || player.getCooldowns().isOnCooldown(PoliceRegistry.LOCKPICK.get())) {
            return false;
        }
        LockpickRules.Target target = target(player, pos);
        if (target == LockpickRules.Target.NONE) {
            return false;
        }
        ATTEMPTS.put(player.getUUID(), new Attempt(pos.immutable(), target, seconds(target) * 20));
        player.startUsingItem(hand);
        return true;
    }

    public static void stop(ServerPlayer player) {
        ATTEMPTS.remove(player.getUUID());
    }

    static void tick(ServerPlayer player, ItemStack pick, int elapsed) {
        Attempt attempt = ATTEMPTS.get(player.getUUID());
        if (attempt == null) {
            player.stopUsingItem();
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = attempt.pos();
        if (!LockProtection.able(player) || !level.isLoaded(pos) || target(player, pos) != attempt.target()
                || !looksAt(player, pos)) {
            cancel(player);
            return;
        }
        if (elapsed % 10 == 0) {
            // Volume 1 : entendu à 16 blocs.
            level.playSound(null, pos, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1.0F,
                    1.4F + level.random.nextFloat() * 0.3F);
            player.displayClientMessage(Component.translatable(MESSAGE + "progress",
                    Math.min(100, elapsed * 100 / attempt.ticks())), true);
        }
        if (elapsed >= attempt.ticks()) {
            finish(player, pick, attempt);
        }
    }

    private static boolean looksAt(ServerPlayer player, BlockPos pos) {
        HitResult hit = player.pick(REACH, 1F, false);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                && Locks.parts(player.serverLevel(), pos).contains(block.getBlockPos());
    }

    private static void cancel(ServerPlayer player) {
        ATTEMPTS.remove(player.getUUID());
        player.stopUsingItem();
        player.displayClientMessage(Component.translatable(MESSAGE + "cancelled"), true);
    }

    private static void finish(ServerPlayer player, ItemStack pick, Attempt attempt) {
        ATTEMPTS.remove(player.getUUID());
        player.stopUsingItem();
        player.getCooldowns().addCooldown(PoliceRegistry.LOCKPICK.get(), COOLDOWN);
        LockpickRules.Outcome outcome = LockpickRules.resolve(roll.getAsDouble(), roll.getAsDouble(),
                PoliceConfig.lockpickSuccessPercent(), PoliceConfig.lockpickBreakPercent());
        ServerLevel level = player.serverLevel();
        if (outcome != LockpickRules.Outcome.SUCCESS) {
            if (outcome == LockpickRules.Outcome.BROKEN && !player.getAbilities().instabuild) {
                pick.shrink(1);
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8F, 1.0F);
            }
            player.displayClientMessage(Component.translatable(
                    MESSAGE + (outcome == LockpickRules.Outcome.BROKEN ? "broken" : "failed")), true);
            return;
        }
        level.playSound(null, attempt.pos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6F, 1.8F);
        player.displayClientMessage(Component.translatable(MESSAGE + "success"), true);
        if (attempt.target() == LockpickRules.Target.LOCK) {
            forceLock(player, level, attempt.pos());
        } else {
            BurglaryService.burgle(player, attempt.pos(), attempt.target());
        }
        ForcedSignal.pulse(level, Locks.parts(level, attempt.pos()));
    }

    /** La serrure cède : elle reste, forcée, et le bloc s'ouvre. */
    private static void forceLock(ServerPlayer player, ServerLevel level, BlockPos pos) {
        LockStore.Lock lock = Locks.lockAt(level, pos).orElse(null);
        if (lock == null) {
            return;
        }
        Locks.put(level, pos, lock.force());
        PoliceJournal.record(player.createCommandSourceStack(), lock.owner(), lock.ownerName(),
                PoliceAction.LOCKPICK, "serrure crochetée");
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock door) {
            door.setOpen(player, level, state, pos, true);
        } else if (state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock) {
            level.setBlock(pos, state.setValue(BlockStateProperties.OPEN, true), 2);
        } else {
            MenuProvider menu = state.getMenuProvider(level, pos);
            if (menu != null) {
                NetworkHooks.openScreen(player, menu);
            }
        }
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ATTEMPTS.remove(event.getEntity().getUUID());
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        ATTEMPTS.clear();
        ForcedSignal.clear();
    }
}
