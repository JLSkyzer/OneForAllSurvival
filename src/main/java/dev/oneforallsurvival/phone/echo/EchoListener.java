package dev.oneforallsurvival.phone.echo;

import java.util.UUID;

/**
 * Ce que le service d'Écho annonce (lot T5) ; les paquets de la tâche 8 s'y branchent pour pousser la page. Rien d'autre
 * qu'un identifiant : la page relit la vue par le service. Fil du serveur seulement.
 */
public interface EchoListener {

    /** Ce joueur, en ligne, vient d'être mentionné dans cette publication. */
    default void mentioned(UUID player, UUID post) {}

    /** La photo de cette publication n'existe plus (retirée par l'équipe) : la publication reste, sans photo. */
    default void photoRemoved(UUID post) {}

    /** Cette publication n'existe plus pour personne (supprimée par son auteur, retirée par l'équipe, tombée du plafond). */
    default void postRemoved(UUID post) {}
}
