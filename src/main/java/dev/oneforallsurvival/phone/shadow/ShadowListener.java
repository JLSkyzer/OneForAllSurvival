package dev.oneforallsurvival.phone.shadow;

import java.util.UUID;

/**
 * Ce que la couche réseau (tâche 8) veut savoir d'Ombre pour pousser la pastille de l'icône (ni son ni bandeau). Appelé
 * sur le fil du serveur ; ne porte ni auteur ni texte : la clé du canal et l'identifiant du message.
 */
public interface ShadowListener {

    /** Un message vient d'être écrit dans ce canal ; {@code members} sont les téléphones qui le lisent (serveur seulement). */
    default void messagePosted(String channelKey, UUID message, java.util.Set<UUID> members) {}

    /** L'équipe a retiré ce message : la page des membres le retire aussi. */
    default void messageRemoved(String channelKey, UUID message, java.util.Set<UUID> members) {}

    /** L'équipe a fermé ce canal : ses membres (capturés avant la fermeture) le perdent. */
    default void channelClosed(String channelKey, java.util.Set<UUID> members) {}
}
