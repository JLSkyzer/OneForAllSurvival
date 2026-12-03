package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket.Action;
import dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket.Issue;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialSend;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les gestes de l'application Ombre rejoués par le serveur (lot T5, tâche 8). D'abord les contrôles de {@link
 * PhoneService#held} (vrai joueur, session de ce numéro, même téléphone dans la même main), sinon rien n'est envoyé ;
 * pour choisir un pseudo, rejoindre, quitter et écrire, le frein des gestes de l'écran (lire ne le consomme pas) ; puis
 * le verrou. {@link ShadowService} juge ensuite le geste.
 */
public final class ShadowActions {

    private ShadowActions() {}

    public static void act(ServerPlayer player, PhoneShadowActionPacket packet) {
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            return;
        }
        PhoneService.Held held = found.get();
        Action action = packet.action();
        if (action != Action.OPEN && PhoneService.throttle(player)) {
            return;
        }
        if (!held.unlocked()) {
            return;
        }
        int session = held.session().id();
        UUID phone = held.session().phoneId();
        switch (action) {
            case PSEUDO -> {
                Issue issue = PhoneShadowStatePacket.issue(ShadowService.choosePseudo(player, session, packet.text()));
                outcome(player, action, issue, "", "", null);
                if (issue == Issue.OK) {
                    home(player, session, phone);
                }
            }
            case JOIN -> {
                Issue issue = PhoneShadowStatePacket.issue(ShadowService.join(player, session, packet.channel()));
                if (issue != Issue.OK) {
                    outcome(player, action, issue, "", "", null);
                    return;
                }
                String key = key(packet.channel());
                outcome(player, action, issue, name(player, key), key, null);
                home(player, session, phone);
            }
            case LEAVE -> {
                SocialGate.Checked gate = SocialGate.check(player, session, false);
                String key = key(packet.channel());
                String name = name(player, key);
                if (ShadowService.leave(player, session, packet.channel())) {
                    ShadowUpdates.opened(phone, key);
                    outcome(player, action, Issue.OK, name, key, null);
                    home(player, session, phone);
                } else {
                    outcome(player, action, gate.ok() ? Issue.NOT_MEMBER : issue(gate.gate()), "", "", null);
                }
            }
            case OPEN -> {
                if (packet.channel().isBlank()) {
                    home(player, session, phone);
                } else {
                    channel(player, session, phone, packet.channel(), packet.before());
                }
            }
            case SEND -> {
                ShadowService.Sent sent = ShadowService.send(player, session, packet.channel(), packet.text());
                Issue issue = PhoneShadowStatePacket.issue(sent.outcome());
                String key = issue == Issue.OK ? key(packet.channel()) : "";
                if (issue == Issue.OK) {
                    ShadowUpdates.opened(phone, key);
                }
                outcome(player, action, issue, issue == Issue.OK ? name(player, key) : "", key, sent.id());
            }
        }
    }

    private static void home(ServerPlayer player, int session, UUID phone) {
        SocialGate.Checked gate = SocialGate.check(player, session, false);
        String pseudo = ShadowService.ownPseudo(player, session).orElse("");
        List<PhoneShadowStatePacket.Entry> channels = ShadowService.joined(player, session).stream()
                .map(name -> {
                    String key = ShadowRules.channelKey(name);
                    return new PhoneShadowStatePacket.Entry(name, key, ShadowUpdates.unread(phone, key));
                }).toList();
        SocialSend.send(player, PhoneShadowStatePacket.home(issue(gate.gate()), pseudo, channels));
    }

    private static void channel(ServerPlayer player, int session, UUID phone, String raw, @Nullable UUID before) {
        ShadowService.Page page = ShadowService.view(player, session, raw, before);
        Issue issue = PhoneShadowStatePacket.issue(page.status());
        // Un canal inconnu ou non rejoint n'est pas nommé : la réponse est la même.
        String key = issue == Issue.OK ? key(raw) : "";
        if (issue == Issue.OK && before == null) {
            ShadowUpdates.opened(phone, key);
        }
        SocialSend.send(player, PhoneShadowStatePacket.channel(issue, issue == Issue.OK ? name(player, key) : "", key,
                before, page.messages().stream().map(PhoneShadowStatePacket.Line::of).toList()));
    }

    private static String key(String raw) {
        return ShadowRules.channel(raw).map(ShadowRules::channelKey).orElse("");
    }

    /** Le nom d'origine d'un canal d'après sa clé, vide s'il n'existe pas. */
    private static String name(ServerPlayer player, String key) {
        return ShadowBook.get(player.server).channelName(key).orElse("");
    }

    private static Issue issue(SocialGate.Gate gate) {
        return switch (gate) {
            case OK -> Issue.OK;
            case FAKE_PLAYER, NO_SESSION -> Issue.NO_SESSION;
            case LOCKED -> Issue.LOCKED;
            case NO_BATTERY -> Issue.NO_BATTERY;
            case NO_NETWORK -> Issue.NO_NETWORK;
        };
    }

    private static void outcome(ServerPlayer player, Action action, Issue issue, String name, String key,
            @Nullable UUID message) {
        SocialSend.send(player, PhoneShadowStatePacket.outcome(action, issue, name, key, message));
    }
}
