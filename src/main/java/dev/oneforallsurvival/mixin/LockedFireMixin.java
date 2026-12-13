package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le feu ne consume pas un bloc fermé à clé. {@code tryCatchFire} est la méthode ajoutée par Forge (pas de nom SRG) :
 * {@code remap = false}.
 */
@Mixin(FireBlock.class)
public abstract class LockedFireMixin {

    @Inject(method = "tryCatchFire", at = @At("HEAD"), cancellable = true, remap = false)
    private void oneforall$spareLocked(Level level, BlockPos pos, int chance, RandomSource random, int age,
            Direction face, CallbackInfo ci) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)) {
            ci.cancel();
        }
    }
}
