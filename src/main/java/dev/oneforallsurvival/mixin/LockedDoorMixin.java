package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.police.lock.ForcedSignal;
import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Une porte fermée à clé : ni les villageois ni les mobs ne l'ouvrent, et elle tient quand son appui disparaît. */
@Mixin(DoorBlock.class)
public abstract class LockedDoorMixin {

    /** La porte forcée ne réagit pas à sa propre alarme : sinon la fin du signal la refermait. */
    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void oneforall$ignoreOwnAlarm(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
            boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel server && ForcedSignal.active(server, pos)) {
            ci.cancel();
        }
    }

    @Inject(method = "setOpen", at = @At("HEAD"), cancellable = true)
    private void oneforall$keepShut(Entity entity, Level level, BlockState state, BlockPos pos, boolean open,
            CallbackInfo ci) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)
                && !(entity instanceof ServerPlayer player && Locks.mayOpen(player, server, pos))) {
            ci.cancel();
        }
    }

    @Inject(method = "canSurvive", at = @At("HEAD"), cancellable = true)
    private void oneforall$standWithoutSupport(BlockState state, LevelReader level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && level instanceof ServerLevel server
                && Locks.isShut(server, pos)) {
            cir.setReturnValue(true);
        }
    }
}
