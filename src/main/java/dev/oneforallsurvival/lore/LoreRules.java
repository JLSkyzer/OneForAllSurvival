package dev.oneforallsurvival.lore;

import net.minecraft.world.entity.player.Player;

/** Qui peut modifier les blocs de lore : le staff (niveau 2) en créatif. Le serveur décide, jamais le client. */
public final class LoreRules {

    private LoreRules() {}

    public static boolean canStaffEdit(Player player) {
        return player.hasPermissions(2) && player.isCreative();
    }
}
