package dev.oneforallsurvival.phone.photo;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * Ce qui suit le retrait d'une photo par l'équipe : les écouteurs (galeries, fils de messages et clients connectés
 * s'y inscrivent aux tâches suivantes) et l'avis à l'auteur, sans le nom du membre de l'équipe. Un auteur absent a son
 * avis gardé à l'index ({@link PhotoIndex#addNotice}) et le reçoit à sa connexion ({@link #onLoggedIn}).
 */
public final class PhotoRemovals {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Consumer<UUID>> LISTENERS = new CopyOnWriteArrayList<>();

    static final String MESSAGE = "message.oneforallsurvival.photo.";

    private PhotoRemovals() {}

    /** Inscrit un écouteur appelé avec l'identifiant de chaque photo retirée ; rend de quoi le retirer. */
    public static Runnable addListener(Consumer<UUID> listener) {
        LISTENERS.add(listener);
        return () -> LISTENERS.remove(listener);
    }

    /** Prévient les écouteurs que cette photo n'existe plus pour personne. Une faute d'un écouteur ne bloque pas les autres. */
    public static void fire(UUID photo) {
        for (Consumer<UUID> listener : LISTENERS) {
            try {
                listener.accept(photo);
            } catch (RuntimeException e) {
                LOGGER.error("Photo {} : un ecouteur de retrait a echoue", photo, e);
            }
        }
    }

    /** Après un retrait : écouteurs, puis avis à l'auteur (tout de suite s'il est en ligne, sinon à sa connexion). */
    static void onRemoved(MinecraftServer server, PhotoIndex.Entry entry) {
        fire(entry.id());
        ServerPlayer author = server.getPlayerList().getPlayer(entry.author());
        if (author != null) {
            author.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice"));
        } else {
            PhotoIndex.get(server).addNotice(entry.author(), entry.id());
        }
    }

    /** À la connexion : l'avis gardé pendant l'absence, une seule ligne quel que soit le nombre de photos retirées. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            List<UUID> notices = PhotoIndex.get(player.server).takeNotices(player.getUUID());
            if (notices.size() == 1) {
                player.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice"));
            } else if (notices.size() > 1) {
                player.sendSystemMessage(Component.translatable(MESSAGE + "removed_notice_many", notices.size()));
            }
        }
    }
}
