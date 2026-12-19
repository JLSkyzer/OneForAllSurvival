package dev.oneforallsurvival.lore;

import net.minecraft.server.level.ServerPlayer;

/**
 * Les paquets du lore. Tâche 2 : seul le point d'entrée de la lecture est déclaré, vide ; la tâche 3 y met le paquet
 * {@code ID_LORE_OPEN} qui ouvre le document chez le joueur.
 */
public final class LoreNetwork {

    private LoreNetwork() {}

    /** Ouvre le document {@code documentId} (présent au catalogue) chez {@code player}. */
    public static void openDocument(ServerPlayer player, String documentId) {
        // Tâche 3 : paquet ID_LORE_OPEN vers le client.
    }
}
