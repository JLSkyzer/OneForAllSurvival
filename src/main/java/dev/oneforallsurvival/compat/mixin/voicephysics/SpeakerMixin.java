package dev.oneforallsurvival.compat.mixin.voicephysics;

import dev.oneforallsurvival.identity.client.MaskedNamesClient;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Le HUD de Voice Physics écrit qui parle (« ◀ Anna 6m »), d'après {@code SpeakerRegistry.Speaker.getDisplayName()}.
 * Ce nom est relevé une seule fois par {@code MinecraftWorldAccess.entitySpeakerPosition} ({@code Entity.getName()},
 * gardé tant qu'il n'est pas nul), lu par javap sur 2.12.6 : on ne le corrige donc pas à l'écriture mais à chaque
 * lecture, d'après l'objet que porte maintenant le joueur qui parle. Mettre ou retirer la cagoule change le HUD aussitôt.
 */
@Pseudo
@Mixin(targets = "com.kasper.vcdistance.SpeakerRegistry$Speaker", remap = false)
public abstract class SpeakerMixin {

    @Shadow(remap = false)
    public abstract UUID getEntityId();

    @Inject(method = "getDisplayName", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void oneforallsurvival$maskedName(CallbackInfoReturnable<String> cir) {
        String masked = MaskedNamesClient.maskedNameOf(getEntityId());
        if (masked != null) {
            cir.setReturnValue(masked);
        }
    }
}
