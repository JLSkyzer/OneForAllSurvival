package dev.oneforallsurvival.casino;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Le coffre de casino retenu par un membre de l'équipe (accroupi + clic droit sur le coffre) : le prochain bloc de jeu
 * ou PNJ qu'il fait apparaître y est relié. Elle dure jusqu'à la déconnexion ou une nouvelle sélection.
 */
public final class CasinoSelection {

    private static final Map<UUID, String> SELECTED = new ConcurrentHashMap<>();

    private CasinoSelection() {}

    public static void select(UUID player, String casino) {
        SELECTED.put(player, casino);
    }

    public static Optional<String> of(UUID player) {
        return Optional.ofNullable(SELECTED.get(player));
    }

    public static void clear(UUID player) {
        SELECTED.remove(player);
    }

    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        SELECTED.remove(event.getEntity().getUUID());
    }
}
