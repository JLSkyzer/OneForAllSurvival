package dev.oneforallsurvival.compat.mixin.create;

import dev.oneforallsurvival.police.lock.ForcedSignal;
import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Les portes coulissantes de Create et la porte lourde de l'addon redéfinissent les méthodes de {@code DoorBlock} sans
 * les rappeler : les mixins vanilla ne les voient pas. Chaque méthode est visée sous ses deux noms (développement et
 * jeu livré) ; celles qu'une porte ne redéfinit pas sont ignorées.
 */
@Pseudo
@Mixin(targets = {"com.simibubi.create.content.decoration.slidingDoor.SlidingDoorBlock",
        "de.nightstudio.light_bulb_addon_create_crafts_and__addions.block.HeavyDoorBlock"}, remap = false)
public abstract class CreateLockDoorMixin {

    @Inject(method = {"neighborChanged", "m_6861_"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void oneforall$ignoreRedstone(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
            boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel server && (Locks.isShut(server, pos) || ForcedSignal.active(server, pos))) {
            ci.cancel();
        }
    }

    @Inject(method = {"setOpen", "m_153165_"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void oneforall$keepShut(Entity entity, Level level, BlockState state, BlockPos pos, boolean open,
            CallbackInfo ci) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)
                && !(entity instanceof ServerPlayer player && Locks.mayOpen(player, server, pos))) {
            ci.cancel();
        }
    }

    @Inject(method = {"canSurvive", "m_7898_"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void oneforall$standWithoutSupport(BlockState state, LevelReader level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)) {
            cir.setReturnValue(true);
        }
    }

    /** Le battant voisin d'une porte double est manœuvré sans clic du joueur sur lui : le refus est ici. */
    @Inject(method = {"use", "m_6227_"}, at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void oneforall$pairedLeaf(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (level instanceof ServerLevel server && player instanceof ServerPlayer serverPlayer
                && !Locks.mayOpen(serverPlayer, server, pos)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}
