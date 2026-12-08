package dev.oneforallsurvival.mixin.client;

import dev.oneforallsurvival.medical.client.WoundedClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lot M1, tâche 6 : un blessé ne sprinte pas. {@code LocalPlayer.aiStep} décide du sprint (touche maintenue, double
 * appui) puis appelle {@code super.aiStep()}, qui déplace le joueur : le sprint est coupé entre les deux, avant tout
 * mouvement (un écouteur de tic, avant ou après, laisse le sprint agir pendant le tic). La règle est dans
 * {@link WoundedClient}.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {

    @Inject(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;aiStep()V"))
    private void oneforallsurvival$noSprintWhenWounded(CallbackInfo ci) {
        WoundedClient.beforeMove((LocalPlayer) (Object) this);
    }
}
