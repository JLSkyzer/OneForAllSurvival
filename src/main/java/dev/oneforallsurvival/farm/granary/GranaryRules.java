package dev.oneforallsurvival.farm.granary;

import java.util.Set;
import java.util.UUID;

/** Qui peut quoi au grenier, sans le monde. Déposer est ouvert à tous ; l'équipe passe partout. */
public final class GranaryRules {

    private GranaryRules() {}

    public static boolean canWithdraw(boolean staff, String roleId, UUID player, Set<String> allowedRoles,
            Set<UUID> named) {
        return staff || allowedRoles.contains(roleId) || named.contains(player);
    }

    /** Autoriser ou retirer un rôle : un agriculteur. */
    public static boolean canSetRoles(boolean staff, boolean farmer) {
        return staff || farmer;
    }

    /** Nommer un joueur : un agriculteur ou le maire. */
    public static boolean canName(boolean staff, boolean farmer, boolean mayor) {
        return staff || farmer || mayor;
    }
}
