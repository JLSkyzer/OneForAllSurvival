package dev.oneforallsurvival.identity.client;

import dev.oneforallsurvival.identity.NameVisibility;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Côté client : le nom à écrire à la place de celui d'un joueur masqué que ce client voit, pour les affichages des autres
 * mods qui nomment un joueur par son identifiant (Voice Physics). Appelé depuis leur fil (audio, rendu) : il ne lit que
 * la liste des joueurs du monde client et l'objet de tête, sans rien changer.
 */
public final class MaskedNamesClient {

    private MaskedNamesClient() {}

    /** Le nom masqué si ce joueur, vu par ce client, cache son nom ; sinon {@code null} (garder le nom d'origine). */
    @Nullable
    public static String maskedNameOf(@Nullable UUID id) {
        if (id == null) {
            return null;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        Player player;
        try {
            player = level.getPlayerByUUID(id);
        } catch (RuntimeException e) {
            // Liste des joueurs modifiée pendant la lecture depuis un autre fil : nom d'origine pour cette fois.
            return null;
        }
        return NameVisibility.hidesName(player) ? NameVisibility.maskedName().getString() : null;
    }
}
