package dev.oneforallsurvival.medical;

import java.util.Optional;
import net.derpymeow.hospitals.network.HospitalsModVariables;
import net.minecraft.server.level.ServerPlayer;

/**
 * Le seul fichier du mod qui nomme les classes d'Hospitals : la variable du groupe sanguin d'un joueur. À n'appeler que
 * si {@code hospitals} est chargé (compilé contre lui, jamais requis).
 */
public final class HospitalsBlood {

    private HospitalsBlood() {}

    /**
     * Écrit le groupe du joueur et le renvoie à son client. Un joueur encore sans connexion (clone en cours de
     * construction) ne reçoit rien : la réapparition renverra la variable.
     */
    public static void setType(ServerPlayer player, String type) {
        player.getCapability(HospitalsModVariables.PLAYER_VARIABLES_CAPABILITY, null).ifPresent(variables -> {
            variables.blood_type = type;
            if (player.connection != null) {
                variables.syncPlayerVariables(player);
            }
        });
    }

    /** Le groupe écrit sur le joueur (essais). */
    public static Optional<String> type(ServerPlayer player) {
        return player.getCapability(HospitalsModVariables.PLAYER_VARIABLES_CAPABILITY, null)
                .map(variables -> variables.blood_type);
    }
}
