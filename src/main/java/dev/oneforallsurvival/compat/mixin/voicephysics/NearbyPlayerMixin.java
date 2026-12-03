package dev.oneforallsurvival.compat.mixin.voicephysics;

import dev.oneforallsurvival.identity.client.MaskedNamesClient;
import java.util.UUID;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Voice Physics (addon de Simple Voice Chat du pack) nomme les joueurs proches dans son HUD (« Vous entendent : … »,
 * radar, « À portée de voix : … »). Il fabrique ces lignes avec {@code NearbyPlayers.Player} (un record : identifiant,
 * nom tiré de {@code Entity.getName()}, distance, direction), lu par javap sur 2.12.6. Le nom d'un joueur masqué
 * ({@code NameVisibility}) devient « Inconnu masqué » quand on le lit.
 *
 * <p>Classe du mod lui-même (pas de Minecraft) : aucun nom à remapper. {@code @Pseudo} et non requis : une autre version
 * laisse le nom d'origine, sans plantage (et le journal le dit, voir {@code OptionalModMixinPlugin}).
 */
@Pseudo
@Mixin(targets = "com.kasper.vcdistance.NearbyPlayers$Player", remap = false)
public abstract class NearbyPlayerMixin {

    @Shadow(remap = false)
    @Final
    private UUID id;

    @Inject(method = "name", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void oneforallsurvival$maskedName(CallbackInfoReturnable<String> cir) {
        String masked = MaskedNamesClient.maskedNameOf(id);
        if (masked != null) {
            cir.setReturnValue(masked);
        }
    }
}
