package dev.oneforallsurvival.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ni voile rouge près de la bordure du monde, ni assombrissement des bords de l'écran (demandé le 15/12) : la vignette
 * de Minecraft, qui porte les deux, n'est plus dessinée. La bordure elle-même reste visible et infranchissable.
 */
@Mixin(Gui.class)
public abstract class WorldBorderVignetteMixin {

    // require = 0 : un effet d'écran ne doit jamais empêcher le jeu de démarrer.
    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true, require = 0)
    private void oneforallsurvival$sansVignette(GuiGraphics graphics, Entity entity, CallbackInfo ci) {
        ci.cancel();
    }
}
