package dev.oneforallsurvival.phone.echo;

import java.util.UUID;
import javax.annotation.Nullable;

/**
 * Ce qu'un lecteur voit d'une publication (lot T5, tâche 2) : jamais l'UUID ni le vrai nom d'une publication officielle,
 * jamais la liste de ceux qui aiment. L'identifiant de la publication sert aux gestes (aimer, supprimer) ; l'heure est
 * arrondie à la minute.
 *
 * @param name le nom Minecraft de l'auteur, ou « Mairie » pour une publication officielle
 * @param verified le compte vérifié (« Mairie »)
 * @param photo l'identifiant de la photo (à demander à part, sous contrôle de droit), ou nul
 * @param hasThumb la vignette est prête
 * @param atMinute l'instant de la publication, arrondi à la minute (millisecondes)
 * @param mine l'auteur de la publication est le lecteur
 */
public record EchoView(UUID id, String name, boolean verified, String text, @Nullable UUID photo, boolean hasThumb,
        long atMinute, int likes, boolean likedByMe, boolean mine) {

    /** Ni le nom, ni le texte, ni l'identifiant entier. */
    @Override
    public String toString() {
        return "EchoView[" + id.toString().substring(0, 8) + "]";
    }
}
