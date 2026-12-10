package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.MedicalRegistry;
import net.minecraft.client.player.LocalPlayer;

/**
 * Côté client, le blessé (38 A), le joueur à terre (38 B), le convalescent (45), le menotté et l'étourdi (lot P1) :
 * pas de sprint. Appelé par {@code mixin.client.LocalPlayerMixin} à chaque tic, après
 * la décision de sprint du jeu et avant le déplacement. L'effet est connu du client par les paquets d'effets du jeu.
 */
public final class WoundedClient {

    private WoundedClient() {}

    public static void beforeMove(LocalPlayer player) {
        if (player.isSprinting() && (player.hasEffect(MedicalRegistry.WOUNDED.get())
                || player.hasEffect(MedicalRegistry.DOWNED.get())
                || player.hasEffect(MedicalRegistry.CONVALESCENT.get())
                || dev.oneforallsurvival.police.client.RestraintClient.blocksSprint(player))) {
            player.setSprinting(false);
        }
    }
}
