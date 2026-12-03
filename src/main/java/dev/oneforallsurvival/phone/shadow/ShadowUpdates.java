package dev.oneforallsurvival.phone.shadow;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.social.SocialSend;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Ce qu'Ombre pousse (lot T5, tâche 8), aux seuls écrans déverrouillés ouverts sur un téléphone membre du canal : la
 * pastille d'un message neuf (ni son, ni bandeau, ni rien à l'écran fermé), un message retiré, un canal fermé. Rien de
 * l'auteur n'est lu pour l'envoi : seul son téléphone sert à ne pas lui annoncer son propre message. Fil du serveur.
 */
public final class ShadowUpdates {

    private static final ShadowUnread UNREAD = new ShadowUnread();

    static final ShadowListener LISTENER = new ShadowListener() {
        @Override
        public void messagePosted(String channelKey, UUID message, Set<UUID> members) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server == null) {
                return;
            }
            UUID author = ShadowBook.get(server).latest(channelKey, null, 1, m -> m.id().equals(message)).stream()
                    .map(ShadowBook.Message::phoneId).findFirst().orElse(null);
            UNREAD.posted(channelKey, members, author);
            toOpenScreens(server, members, author, PhoneShadowStatePacket.fresh(channelKey));
        }

        @Override
        public void messageRemoved(String channelKey, UUID message, Set<UUID> members) {
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                toOpenScreens(server, members, null, PhoneShadowStatePacket.removed(channelKey, message));
            }
        }

        @Override
        public void channelClosed(String channelKey, Set<UUID> members) {
            UNREAD.closed(channelKey);
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            if (server != null) {
                toOpenScreens(server, members, null, PhoneShadowStatePacket.closed(channelKey));
            }
        }
    };

    private ShadowUpdates() {}

    /** Ce téléphone a-t-il un message d'Ombre qu'il n'a pas ouvert ? (la pastille de l'accueil) */
    public static boolean unread(UUID phone) {
        return UNREAD.any(phone);
    }

    static boolean unread(UUID phone, String key) {
        return UNREAD.has(phone, key);
    }

    static void opened(UUID phone, String key) {
        UNREAD.opened(phone, key);
    }

    static void erased(UUID phone) {
        UNREAD.erased(phone);
    }

    /** Oublie toutes les pastilles (essais, arrêt du serveur). */
    public static void reset() {
        UNREAD.clear();
    }

    private static void toOpenScreens(MinecraftServer server, Set<UUID> members, UUID except,
            PhoneShadowStatePacket packet) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Optional<PhoneSession> session = PhoneService.session(player.getUUID());
            if (session.isEmpty()) {
                continue;
            }
            UUID phone = session.get().phoneId();
            if (members.contains(phone) && !phone.equals(except) && PhoneService.unlockedOn(player, phone)) {
                SocialSend.send(player, packet);
            }
        }
    }
}
