package dev.oneforallsurvival.medical.client;

import dev.oneforallsurvival.medical.MedicalRegistry;
import net.minecraft.client.player.LocalPlayer;

/**
 * Côté client, le joueur à terre (38 B), le menotté et l'étourdi (lot P1) : pas de sprint. Le blessé et le
 * convalescent sprintent, plus lentement ({@code medical.WoundedSprint}). Appelé par {@code mixin.client.LocalPlayerMixin} à chaque tic, après
 * la décision de sprint du jeu et avant le déplacement. L'effet est connu du client par les paquets d'effets du jeu.
 */
public final class WoundedClient {

    private WoundedClient() {}

    public static void beforeMove(LocalPlayer player) {
        if (player.isSprinting() && (player.hasEffect(MedicalRegistry.DOWNED.get())
                || dev.oneforallsurvival.police.client.RestraintClient.blocksSprint(player))) {
            player.setSprinting(false);
        }
    }
}
