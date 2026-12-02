package dev.oneforallsurvival.phone.photo.client;

import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import javax.annotation.Nullable;

/**
 * Ce que le client sait des photos (lot T4), en mémoire seulement, oublié à la déconnexion : aucune image n'est jamais
 * écrite sur le disque du client. La tâche 3 ne garde que la dernière issue d'envoi ; la galerie et les images
 * viennent à la tâche 4.
 */
public final class PhotoClient {

    @Nullable
    private static PhoneMediaStatePacket lastOutcome;

    private PhotoClient() {}

    /** Un état reçu du serveur, sur le fil principal du client. */
    public static void accept(PhoneMediaStatePacket media) {
        if (media.kind() == PhoneMediaStatePacket.Kind.OUTCOME) {
            lastOutcome = media;
        }
    }

    /** La dernière issue d'envoi reçue ({@code null} avant le premier envoi). */
    @Nullable
    public static PhoneMediaStatePacket lastOutcome() {
        return lastOutcome;
    }

    /** Oublie tout (déconnexion). */
    public static void reset() {
        lastOutcome = null;
    }
}
