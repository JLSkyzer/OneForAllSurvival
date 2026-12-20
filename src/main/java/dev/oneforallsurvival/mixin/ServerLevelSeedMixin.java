package dev.oneforallsurvival.mixin;

import dev.oneforallsurvival.mine.MineSeeds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code ServerLevel.getSeed()} rend la graine du monde pour toutes les dimensions ; chaque mine a la sienne
 * (le terrain, les biomes et les structures la lisent par là, à la création du niveau).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelSeedMixin {

    @Inject(method = "getSeed", at = @At("HEAD"), cancellable = true)
    private void oneforall$mineSeed(CallbackInfoReturnable<Long> cir) {
        Long seed = MineSeeds.get(((Level) (Object) this).dimension());
        if (seed != null) {
            cir.setReturnValue(seed);
        }
    }
}
