package dev.oneforallsurvival.phone.echo;

import dev.oneforallsurvival.phone.PhoneService;
import dev.oneforallsurvival.phone.PhoneSession;
import dev.oneforallsurvival.phone.social.SocialSend;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Ce qu'Écho pousse sans qu'on le demande (lot T5, tâche 8) : au joueur mentionné et en ligne, sa pastille ; aux écrans
 * déverrouillés ouverts, la publication qui disparaît ou perd sa photo (un identifiant seulement). Fil du serveur.
 */
final class EchoUpdates implements EchoListener {

    @Override
    public void mentioned(UUID player, UUID post) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ServerPlayer target = server == null ? null : server.getPlayerList().getPlayer(player);
        if (target != null) {
            SocialSend.send(target, PhoneEchoStatePacket.badge(EchoService.unreadMentions(player, server)));
        }
    }

    @Override
    public void photoRemoved(UUID post) {
        toOpenScreens(PhoneEchoStatePacket.photoRemoved(post));
    }

    @Override
    public void postRemoved(UUID post) {
        toOpenScreens(PhoneEchoStatePacket.removed(post));
    }

    private static void toOpenScreens(PhoneEchoStatePacket packet) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Optional<PhoneSession> session = PhoneService.session(player.getUUID());
            if (session.isPresent() && PhoneService.unlockedOn(player, session.get().phoneId())) {
                SocialSend.send(player, packet);
            }
        }
    }
}
