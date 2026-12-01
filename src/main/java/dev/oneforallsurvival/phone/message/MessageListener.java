package dev.oneforallsurvival.phone.message;

import java.util.UUID;

/**
 * Ce que {@link MessageService} annonce : la page et le repli du téléphone (tâche 10). Appelé sur le fil du serveur, et
 * seulement pour un destinataire connecté qui porte son téléphone, hors mode avion ; un destinataire absent lit ses
 * messages à sa prochaine ouverture. Une exception d'un écouteur est journalisée et n'empêche ni les autres écouteurs ni
 * la distribution du message.
 */
public interface MessageListener {

    /**
     * Un message vient d'arriver chez ce joueur, déjà rangé par le serveur ({@link PhoneMessages}).
     *
     * @param phoneId le téléphone qui porte la carte du destinataire
     * @param simId la carte du destinataire, celle dont la conversation vient de changer
     * @param fromNumber le numéro de l'expéditeur, en dix chiffres sans espaces
     */
    void delivered(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber, Message message);

    /** Le correspondant est en train d'écrire. Rien n'en est gardé. Mêmes paramètres que {@link #delivered}. */
    void typing(UUID recipientPlayer, UUID phoneId, UUID simId, String fromNumber);
}
