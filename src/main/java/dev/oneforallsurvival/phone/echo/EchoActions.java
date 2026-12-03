package dev.oneforallsurvival.phone.echo;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket.Action;
import dev.oneforallsurvival.phone.social.SocialGate;
import dev.oneforallsurvival.phone.social.SocialSend;
import dev.oneforallsurvival.role.RoleGate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;

/**
 * Les gestes de l'application Écho rejoués par le serveur (lot T5, tâche 8). D'abord les contrôles de {@link
 * PhoneService#held} (vrai joueur, session de ce numéro, même téléphone dans la même main), sinon rien n'est envoyé ;
 * pour publier, aimer, retirer un « j'aime » et supprimer, le frein des gestes de l'écran (lire une page ne le consomme
 * pas) ; puis le verrou. Lire, aimer et supprimer passent {@link SocialGate#check} avec le réseau (le service ne porte
 * pas de session pour ces trois-là) ; publier est jugé par {@link EchoService#publish}.
 */
public final class EchoActions {

    private EchoActions() {}

    public static void act(ServerPlayer player, PhoneEchoActionPacket packet) {
        Optional<PhoneService.Held> found = PhoneService.held(player, packet.session());
        if (found.isEmpty()) {
            return;
        }
        PhoneService.Held held = found.get();
        Action action = packet.action();
        if (action != Action.PAGE && PhoneService.throttle(player)) {
            return;
        }
        if (!held.unlocked()) {
            return;
        }
        PhoneSession session = held.session();
        switch (action) {
            case PAGE -> page(player, session, packet.feed(), packet.target());
            case POST -> {
                EchoService.Published done = EchoService.publish(player, session.id(), packet.text(), packet.photo(),
                        packet.official());
                outcome(player, action, PhoneEchoStatePacket.issue(done.outcome()), done.id());
            }
            case LIKE, UNLIKE -> {
                SocialGate.Checked gate = SocialGate.check(player, session.id(), true);
                outcome(player, action, gate.ok()
                        ? PhoneEchoStatePacket.issue(EchoService.like(player, packet.target(), action == Action.LIKE))
                        : PhoneEchoStatePacket.issue(gate.gate()), packet.target());
            }
            case DELETE -> {
                SocialGate.Checked gate = SocialGate.check(player, session.id(), true);
                outcome(player, action, !gate.ok() ? PhoneEchoStatePacket.issue(gate.gate())
                        : EchoService.delete(player, packet.target()) ? PhoneEchoStatePacket.Issue.OK
                                : PhoneEchoStatePacket.Issue.NO_SUCH_POST, packet.target());
            }
        }
    }

    private static void page(ServerPlayer player, PhoneSession session, EchoService.Feed feed, @Nullable UUID before) {
        SocialGate.Checked gate = SocialGate.check(player, session.id(), true);
        List<PhoneEchoStatePacket.Post> posts = gate.ok()
                ? EchoService.page(player, feed, before, EchoService.PAGE_MAX).stream()
                        .map(PhoneEchoStatePacket.Post::of).toList()
                : List.of();
        // Compté après la page : ouvrir « Mentions » depuis le haut les a marquées comme vues.
        SocialSend.send(player, PhoneEchoStatePacket.page(feed, before, PhoneEchoStatePacket.issue(gate.gate()),
                player.hasPermissions(2) || RoleGate.isMayor(player),
                EchoService.unreadMentions(player.getUUID(), player.server), posts));
    }

    private static void outcome(ServerPlayer player, Action action, PhoneEchoStatePacket.Issue issue,
            @Nullable UUID post) {
        // La publication à jour ne part qu'avec un geste réussi : un refus (réseau compris) n'apprend rien d'elle.
        boolean known = issue == PhoneEchoStatePacket.Issue.OK || issue == PhoneEchoStatePacket.Issue.UNCHANGED;
        PhoneEchoStatePacket.Post view = known && post != null
                ? EchoService.view(player, post).map(PhoneEchoStatePacket.Post::of).orElse(null)
                : null;
        SocialSend.send(player, PhoneEchoStatePacket.outcome(action, issue, post, view));
    }
}
