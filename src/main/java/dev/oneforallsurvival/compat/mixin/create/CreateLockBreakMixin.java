package dev.oneforallsurvival.compat.mixin.create;

import dev.oneforallsurvival.police.lock.Locks;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Foreuses, scies et contraptions de Create ne cassent pas un bloc fermé à clé. */
@Pseudo
@Mixin(targets = "com.simibubi.create.foundation.utility.BlockHelper", remap = false)
public abstract class CreateLockBreakMixin {

    @Inject(method = "destroyBlockAs", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private static void oneforall$lockedHolds(Level level, BlockPos pos, Player player, ItemStack tool, float chance,
            Consumer<ItemStack> drops, CallbackInfo ci) {
        if (level instanceof ServerLevel server && Locks.isShut(server, pos)
                && (player == null || !Locks.mayBreak(player, server, pos))) {
            ci.cancel();
        }
    }
}
