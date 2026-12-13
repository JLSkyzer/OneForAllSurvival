package dev.oneforallsurvival.compat.mixin.create;

import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aucune contraption de Create n'emporte un bloc fermé à clé. */
@Pseudo
@Mixin(targets = "com.simibubi.create.api.contraption.BlockMovementChecks", remap = false)
public abstract class CreateLockMovementMixin {

    @Inject(method = "isMovementAllowed", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void oneforall$lockedStays(BlockState state, Level level, BlockPos pos,
            CallbackInfoReturnable<Boolean> cir) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)) {
            cir.setReturnValue(false);
        }
    }
}
