package dev.oneforallsurvival.dev.mixin;

import java.util.Arrays;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Essai de fluidité (30/11), développement seulement : ajoute aux arguments de ligne de commande que MCEF 2.1.6 passe à
 * CEF au démarrage ({@code CefUtil.init} : {@code CefApp.startup} puis {@code CefApp.getInstance}, lus par javap) ceux de
 * la propriété {@code oneforallsurvival.essai.cefArgs} (séparés par des espaces). Sans la propriété, rien ne change.
 * {@code @Pseudo}, non requis : sans MCEF, rien n'est appliqué.
 */
@Pseudo
@Mixin(targets = "com.cinemamod.mcef.CefUtil", remap = false)
public abstract class CefArgsEssaiMixin {

    @ModifyArg(method = "init", require = 0, remap = false, index = 0,
            at = @At(value = "INVOKE", target = "Lorg/cef/CefApp;startup([Ljava/lang/String;)Z", remap = false))
    private static String[] oneforallsurvival$startup(String[] args) {
        return avecEssai(args);
    }

    @ModifyArg(method = "init", require = 0, remap = false, index = 0,
            at = @At(value = "INVOKE",
                    target = "Lorg/cef/CefApp;getInstance([Ljava/lang/String;Lorg/cef/CefSettings;)Lorg/cef/CefApp;",
                    remap = false))
    private static String[] oneforallsurvival$instance(String[] args) {
        return avecEssai(args);
    }

    private static String[] avecEssai(String[] args) {
        String essai = System.getProperty("oneforallsurvival.essai.cefArgs", "").trim();
        if (essai.isEmpty()) {
            return args;
        }
        String[] plus = essai.split("\\s+");
        String[] out = Arrays.copyOf(args, args.length + plus.length);
        System.arraycopy(plus, 0, out, args.length, plus.length);
        System.out.println("[essai-cef] arguments de CEF : " + Arrays.toString(out));
        return out;
    }
}
