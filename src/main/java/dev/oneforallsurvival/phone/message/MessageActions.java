package dev.oneforallsurvival.phone.message;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.message.PhoneMessageActionPacket.Action;
import dev.oneforallsurvival.phone.net.PhoneSims;
import dev.oneforallsurvival.phone.net.SimCard;
import dev.oneforallsurvival.phone.net.SimNumbers;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les gestes de l'application Messages (lot T3, tâche 10), rejoués par le serveur. D'abord les contrôles de
 * {@link PhoneService#held} (vrai joueur, session de ce numéro, même téléphone dans la même main), sinon rien n'est
 * envoyé ; puis le verrou (tout geste de messagerie exige l'écran déverrouillé) ; puis, pour écrire, renvoyer et
 * supprimer, le frein des gestes de l'écran ({@link PhoneService#throttle}) : lire, ouvrir et signaler la saisie ne le
 * consomment pas (la saisie a son propre frein dans {@link MessageService#typing}), pour qu'une saisie suivie d'un
 * envoi ne perde pas l'envoi.
 *
 * <p>Le téléphone jugé est celui de la main de la session, jamais une pile envoyée par le client ; le numéro est relu
 * ({@link SimNumbers#parse}) et le texte nettoyé par {@link MessageService} ({@link MessageRules#cleanText}). Réponses :
 * l'issue d'un envoi, puis le fil et la liste à jour ({@link MessageUpdates}). Rien de ce qui est écrit n'est journalisé.
 */
public final class MessageActions {

    private MessageActions() {}

    public static void act(ServerPlayer player, PhoneMessageActionPacket packet) {
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            return;
        }
        PhoneService.Held held = found.get();
        Action action = packet.action();
        boolean writes = action == Action.SEND || action == Action.RESEND || action == Action.DELETE
                || action == Action.SEND_PHOTO || action == Action.SEND_LOCATION || action == Action.SEND_CONTACT;
        if (writes && PhoneService.throttle(player)) {
            return;
        }
        if (!held.unlocked()) {
            return;
        }
        boolean airplane = held.record().airplane();
        Optional<SimCard> line = PhoneSims.line(player.server, held.phone());
        switch (action) {
            case SEND -> {
                MessageService.Send send = MessageService.send(player, held.phone(), airplane, packet.number(),
                        packet.text());
                afterSend(player, line, packet.number(), send);
            }
            case SEND_PHOTO -> {
                if (packet.photo() != null) {
                    afterSend(player, line, packet.number(), MessageService.sendPhoto(player, held.phone(), airplane,
                            packet.number(), packet.photo(), packet.text()));
                }
            }
            case SEND_LOCATION -> {
                // La position est celle de l'expéditeur, lue ici : le client n'envoie aucune coordonnée.
                var pos = player.blockPosition();
                Extra where = Extra.location(player.level().dimension().location().toString(), pos.getX(),
                        pos.getZ());
                afterSend(player, line, packet.number(),
                        MessageService.sendExtra(player, held.phone(), airplane, packet.number(), where));
            }
            case SEND_CONTACT -> {
                Optional<Extra> contact = contact(packet.text());
                if (contact.isPresent()) {
                    afterSend(player, line, packet.number(),
                            MessageService.sendExtra(player, held.phone(), airplane, packet.number(), contact.get()));
                }
            }
            case RESEND -> {
                Optional<UUID> id = messageId(packet.text());
                if (id.isPresent()) {
                    afterSend(player, line, packet.number(),
                            MessageService.resend(player, held.phone(), airplane, packet.number(), id.get()));
                }
            }
            case OPEN -> {
                Optional<String> number = SimNumbers.parse(packet.number());
                if (line.isPresent() && number.isPresent()) {
                    PhoneMessages.get(player.server).markRead(line.get().simId(), number.get());
                    MessageUpdates.send(player, MessageUpdates.thread(player.server, line.get(), number.get()));
                    MessageUpdates.send(player, MessageUpdates.list(player.server, line.get()));
                }
            }
            case DELETE -> {
                Optional<String> number = SimNumbers.parse(packet.number());
                if (line.isPresent() && number.isPresent()) {
                    PhoneMessages.get(player.server).delete(line.get().simId(), number.get());
                    MessageUpdates.send(player, MessageUpdates.list(player.server, line.get()));
                }
            }
            case TYPING -> MessageService.typing(player, held.phone(), airplane, packet.number());
            case LIST -> MessageUpdates.send(player, MessageUpdates.list(player.server, line.orElse(null)));
        }
    }

    /** (Public pour les vocaux, qui répondent après l'écriture du fichier.) L'issue d'un envoi, puis, quand le message est rangé (distribué ou non), le fil et la liste à jour. */
    public static void afterSend(ServerPlayer player, Optional<SimCard> line, String rawNumber,
            MessageService.Send send) {
        Optional<String> number = SimNumbers.parse(rawNumber);
        MessageUpdates.send(player, PhoneMessageStatePacket.outcome(number.orElse(""), send));
        boolean stored = send.outcome() == MessageService.Outcome.DELIVERED
                || send.outcome() == MessageService.Outcome.UNDELIVERED;
        if (stored && line.isPresent() && number.isPresent()) {
            MessageUpdates.send(player, MessageUpdates.thread(player.server, line.get(), number.get()));
            MessageUpdates.send(player, MessageUpdates.list(player.server, line.get()));
        }
    }

    /** Le contact d'un geste « numéro, saut de ligne, nom » ; vide si le numéro n'en est pas un ou si le nom est vide. */
    static Optional<Extra> contact(String text) {
        int cut = text.indexOf('\n');
        if (cut < 0) {
            return Optional.empty();
        }
        Optional<String> number = SimNumbers.parse(text.substring(0, cut));
        Optional<String> name = MessageRules.clean(text.substring(cut + 1), dev.oneforallsurvival.phone.call.ContactRules.MAX_NAME)
                .filter(n -> !n.isEmpty());
        if (number.isEmpty() || name.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(Extra.contact(name.get(), number.get()));
    }

    /** L'identifiant d'un message tel que le geste l'écrit ; vide si ce n'est pas un UUID. */
    static Optional<UUID> messageId(String text) {
        try {
            return text.length() == 36 ? Optional.of(UUID.fromString(text)) : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
