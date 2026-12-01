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
     * @param fromNumber le numéro de l'expéditeur, en dix chiffres sans espaces
     */
    void delivered(UUID recipientPlayer, String fromNumber, Message message);

    /** Le correspondant est en train d'écrire. Rien n'en est gardé. */
    void typing(UUID recipientPlayer, String fromNumber);
}
