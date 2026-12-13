package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.police.lock.ForcedSignal;
import dev.oneforallsurvival.police.lock.Locks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La redstone ne manœuvre pas une porte, une trappe ni un portillon fermés à clé. */
@Mixin({DoorBlock.class, TrapDoorBlock.class, FenceGateBlock.class})
public abstract class LockedOpeningMixin {

    @Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
    private void oneforall$ignoreRedstone(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
            boolean moving, CallbackInfo ci) {
        if (level instanceof ServerLevel server && (Locks.isShut(server, pos)
                // L'alarme d'une porte forcée n'est pas un courant pour elle-même.
                || ForcedSignal.active(server, pos) || ForcedSignal.active(server, from))) {
            ci.cancel();
        }
    }
}
