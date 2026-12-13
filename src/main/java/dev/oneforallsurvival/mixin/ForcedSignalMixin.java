package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.police.lock.ForcedSignal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Le temps d'une impulsion, une case forcée émet de la redstone, quel que soit son bloc. */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class ForcedSignalMixin {

    @Inject(method = "getSignal", at = @At("HEAD"), cancellable = true)
    private void oneforall$alarm(BlockGetter level, BlockPos pos, Direction side,
            CallbackInfoReturnable<Integer> cir) {
        if (!ForcedSignal.idle() && level instanceof ServerLevel server && ForcedSignal.active(server, pos)) {
            cir.setReturnValue(15);
        }
    }
}
