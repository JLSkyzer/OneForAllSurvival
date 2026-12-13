package dev.oneforallsurvival.police.lock;

import dev.oneforallsurvival.economy.EconomyRegistry;
import dev.oneforallsurvival.economy.SafeBlock;
import dev.oneforallsurvival.economy.SafeBlockEntity;
import dev.oneforallsurvival.economy.stall.MarketStallBlock;
import dev.oneforallsurvival.economy.stall.MarketStallBlockEntity;
import dev.oneforallsurvival.economy.town.TownBlockRules;
import dev.oneforallsurvival.medical.DownedService;
import dev.oneforallsurvival.police.warrant.Warrants;
import dev.oneforallsurvival.police.PoliceRegistry;
import dev.oneforallsurvival.police.PoliceRestraints;
import dev.oneforallsurvival.police.RestraintRules;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.event.entity.living.LivingDestroyBlockEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.Event;

/** Poser, reprendre et respecter une serrure : clic droit et casse. */
public final class LockProtection {

    private LockProtection() {}

    /** Après la règle des contraintes : un menotté ou un étourdi a déjà été refusé. */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        BlockState state = event.getLevel().getBlockState(event.getPos());
        ItemStack held = event.getItemStack();
        // Les deux mains : un clic « main gauche » seul ouvrirait sinon sous mandat sans rien inscrire.
        if (player instanceof ServerPlayer officer && search(event, officer, state, held)) {
            return;
        }
        // En pause juste après un essai : le clic encore enfoncé ne manœuvre pas le bloc, qui se refermait aussitôt.
        if (held.is(PoliceRegistry.LOCKPICK.get()) && (player.getCooldowns().isOnCooldown(PoliceRegistry.LOCKPICK.get())
                || (player instanceof ServerPlayer picker
                        ? LockpickService.target(picker, event.getPos()) != LockpickRules.Target.NONE
                        : LockpickService.clientMayPick(event.getLevel(), event.getPos())))) {
            // Le bloc ne s'ouvre pas : le crochet travaille ({@code LockpickItem#useOn}).
            event.setUseBlock(Event.Result.DENY);
            return;
        }
        if (furniture(state)) {
            onFurniture(event, held);
            return;
        }
        if (!Locks.lockable(state)) {
            return;
        }
        boolean installs = held.is(PoliceRegistry.LOCK.get());
        if (!(player instanceof ServerPlayer serverPlayer)) {
            // Le client n'ouvre pas la porte d'avance quand on tient une serrure.
            if (installs) {
                consume(event);
            }
            return;
        }
        ServerLevel level = serverPlayer.serverLevel();
        BlockPos pos = event.getPos();
        LockStore.Lock lock = Locks.lockAt(level, pos).orElse(null);
        if (installs && (lock == null || lock.forced())) {
            consume(event);
            if (able(serverPlayer)) {
                install(serverPlayer, level, pos, held, lock);
            }
            return;
        }
        boolean removes = event.getHand() == InteractionHand.MAIN_HAND && player.isShiftKeyDown()
                && held.is(PoliceRegistry.KEY.get()) && lock != null && !lock.forced()
                && lock.id().equals(LockCodes.read(held));
        if (removes) {
            consume(event);
            if (able(serverPlayer)) {
                remove(serverPlayer, level, pos, lock);
            }
            return;
        }
        if (!Locks.mayOpen(serverPlayer, level, pos)) {
            if (held.getItem() instanceof BlockItem && player.isShiftKeyDown()) {
                // Poser un bloc contre une porte close reste permis : seul l'usage du bloc est refusé.
                event.setUseBlock(Event.Result.DENY);
            } else {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                if (event.getHand() == InteractionHand.MAIN_HAND) {
                    say(serverPlayer, installs ? "already" : "locked");
                }
            }
        }
    }

    /**
     * La perquisition : se servir du mandat sur une serrure ou un coffre-fort l'inscrit ; sur un étal (dont le clic ouvre
     * la boutique), il faut tenir le papier, qui ouvre le stock en retrait. Vrai si le clic est consommé.
     */
    private static boolean search(PlayerInteractEvent.RightClickBlock event, ServerPlayer officer, BlockState state,
            ItemStack held) {
        ServerLevel level = officer.serverLevel();
        BlockPos pos = event.getPos();
        if (Locks.lockable(state)) {
            Locks.lockAt(level, pos)
                    .filter(lock -> !lock.forced() && !Locks.hasKey(officer, lock.id()) && !Locks.staff(officer))
                    .ifPresent(lock -> Warrants.useOnLock(officer, pos, lock));
            return false;
        }
        if (level.getBlockEntity(pos) instanceof SafeBlockEntity safe) {
            if (!SafeBlock.mayAccess(officer, safe.owner())) {
                Warrants.covering(officer, safe.owner(), pos)
                        .ifPresent(warrant -> Warrants.executed(officer, warrant, safe.owner(), ""));
            }
            return false;
        }
        if (held.is(PoliceRegistry.WARRANT.get()) && level.getBlockEntity(pos) instanceof MarketStallBlockEntity stall
                && !MarketStallBlock.mayManage(officer, stall.owner())) {
            return Warrants.covering(officer, stall.owner(), pos).map(warrant -> {
                consume(event);
                Warrants.executed(officer, warrant, stall.owner(), stall.ownerName());
                BurglaryService.openStock(officer, stall,
                        () -> Warrants.covering(officer, stall.owner(), pos).isPresent());
                return true;
            }).orElse(false);
        }
        return false;
    }

    private static boolean furniture(BlockState state) {
        return state.is(EconomyRegistry.SAFE.get()) || state.is(EconomyRegistry.MARKET_STALL.get())
                || state.is(EconomyRegistry.TREASURY.get());
    }

    /** Coffre-fort, étal, trésor forcés : qui a le droit lit l'effraction, et la répare avec une serrure neuve. */
    private static void onFurniture(PlayerInteractEvent.RightClickBlock event, ItemStack held) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = event.getPos();
        if (!LockStore.get(level).isBreached(pos) || !manages(player, level, pos)) {
            return;
        }
        BurglaryService.tell(player, pos);
        if (held.is(PoliceRegistry.LOCK.get()) && able(player)) {
            consume(event);
            BurglaryService.repair(player, level, pos);
            if (!player.getAbilities().instabuild) {
                held.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7F, 1.4F);
            say(player, "repaired");
        }
    }

    private static boolean manages(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof SafeBlockEntity safe) {
            return SafeBlock.mayAccess(player, safe.owner());
        }
        if (level.getBlockEntity(pos) instanceof MarketStallBlockEntity stall) {
            return MarketStallBlock.mayManage(player, stall.owner());
        }
        return TownBlockRules.mayOpenTreasury(player);
    }

    private static void consume(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    public static boolean able(ServerPlayer player) {
        return PoliceRestraints.level(player) == RestraintRules.Level.FREE && !DownedService.isDowned(player)
                && !player.isSpectator();
    }

    private static void install(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack held,
            LockStore.Lock forced) {
        UUID id = LockCodes.read(held);
        boolean mint = id == null;
        if (mint) {
            id = UUID.randomUUID();
        }
        Locks.put(level, pos, new LockStore.Lock(id, player.getUUID(), player.getGameProfile().getName(), false));
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        if (mint) {
            ItemStack key = LockCodes.write(new ItemStack(PoliceRegistry.KEY.get()), id);
            if (!player.getInventory().add(key) || !key.isEmpty()) {
                Block.popResource(level, player.blockPosition(), key);
            }
        }
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7F, 1.4F);
        say(player, forced != null ? "replaced" : mint ? "installed_key" : "installed");
    }

    private static void remove(ServerPlayer player, ServerLevel level, BlockPos pos, LockStore.Lock lock) {
        Locks.clear(level, pos);
        ItemStack item = LockCodes.write(new ItemStack(PoliceRegistry.LOCK.get()), lock.id());
        if (!player.getInventory().add(item) || !item.isEmpty()) {
            Block.popResource(level, player.blockPosition(), item);
        }
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 1.4F);
        say(player, "removed");
    }

    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.getEntity() instanceof ServerPlayer player
                && event.getPosition().map(pos -> !Locks.mayBreak(player, player.serverLevel(), pos)).orElse(false)) {
            event.setCanceled(true);
        }
    }

    /** Refuse la casse d'un bloc fermé ; permise, elle rend la serrure et l'oublie. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos pos = event.getPos();
        if (furniture(event.getState())) {
            // Un meuble forcé qu'on démonte : la marque part avec lui (au trésor, le manque entre au registre).
            BurglaryService.repair(player, level, pos);
            return;
        }
        LockStore.Lock lock = Locks.lockAt(level, pos).orElse(null);
        if (lock == null) {
            return;
        }
        if (!Locks.mayBreak(player, level, pos)) {
            event.setCanceled(true);
            say(player, "locked");
            return;
        }
        // Un double coffre cassé d'un côté garde sa serrure sur la moitié qui reste.
        boolean chestStays = event.getState().getBlock() instanceof ChestBlock
                && event.getState().getValue(ChestBlock.TYPE) != ChestType.SINGLE;
        if (chestStays) {
            LockStore.get(level).remove(pos);
            LockSync.changed(level, pos);
            return;
        }
        Locks.clear(level, pos);
        if (!lock.forced() && !player.getAbilities().instabuild) {
            Block.popResource(level, pos, LockCodes.write(new ItemStack(PoliceRegistry.LOCK.get()), lock.id()));
        }
    }

    /** Un coffre posé à côté d'un coffre verrouillé reste simple : il n'entre pas sous sa serrure. */
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        BlockState placed = event.getPlacedBlock();
        if (event.getLevel() instanceof ServerLevel level && placed.getBlock() instanceof ChestBlock
                && placed.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos pos = event.getPos();
            BlockPos other = pos.relative(ChestBlock.getConnectedDirection(placed));
            if (LockStore.get(level).at(other).isPresent()) {
                level.setBlock(pos, placed.setValue(ChestBlock.TYPE, ChestType.SINGLE), Block.UPDATE_ALL);
            }
        }
    }

    /** Un piston ne pousse ni n'écrase un bloc fermé à clé (trappes et portillons sont poussables). */
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        PistonStructureResolver structure = event.getStructureHelper();
        if (structure == null) {
            return;
        }
        structure.resolve();
        if (structure.getToPush().stream().anyMatch(pos -> Locks.isShut(level, pos))
                || structure.getToDestroy().stream().anyMatch(pos -> Locks.isShut(level, pos))) {
            event.setCanceled(true);
        }
    }

    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) {
            event.getAffectedBlocks().removeIf(pos -> Locks.isShut(level, pos));
        }
    }

    /** Zombies qui enfoncent les portes, wither : un bloc fermé à clé tient. */
    public static void onLivingDestroy(LivingDestroyBlockEvent event) {
        if (event.getEntity().level() instanceof ServerLevel level && Locks.isShut(level, event.getPos())) {
            event.setCanceled(true);
        }
    }

    private static void say(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(Locks.MESSAGE + key), true);
    }
}
