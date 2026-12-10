package dev.oneforallsurvival.townhall;

import com.mojang.logging.LogUtils;
import dev.oneforallsurvival.economy.EconomyClock;
import dev.oneforallsurvival.phone.echo.EchoService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.slf4j.Logger;

/**
 * Porter une annonce à l'île (lot M1, tâche 4) : au chat des joueurs connectés, à la connexion des autres tant qu'elle
 * est ouverte, et sur Écho par le compte « Mairie ». Le texte est affiché tel quel ({@code Component.literal}) : ni mise
 * en forme, ni clic, ni mention. Fil du serveur.
 */
public final class AnnouncementDelivery {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String MESSAGE = "message.oneforallsurvival.townhall.announcement";

    private AnnouncementDelivery() {}

    /** « [Mairie] Titre » puis le texte à la ligne. */
    public static Component chat(Announcements.Announcement a) {
        return Component.translatable(MESSAGE, Component.literal(a.title()).withStyle(ChatFormatting.BOLD))
                .append("\n").append(Component.literal(a.text()));
    }

    /** Diffuse une annonce née dans les annonces du serveur. */
    public static void deliver(MinecraftServer server, Announcements.Announcement a) {
        deliver(server, Announcements.get(server), a);
    }

    static void deliver(MinecraftServer server, Announcements store, Announcements.Announcement a) {
        Component message = chat(a);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!(player instanceof FakePlayer)) {
                player.sendSystemMessage(message);
                store.markSeen(player.getUUID(), a.seq());
            }
        }
        EchoService.publishOfficial(server, AnnouncementTexts.echo(a),
                a.automatic() ? EchoService.Origin.AUTOMATIC : EchoService.Origin.ANNOUNCEMENT);
    }

    /**
     * L'écouteur des décisions ({@link TownHall#setAutoAnnouncer}) : celles qui s'annoncent
     * ({@link AnnouncementTexts#forDecision}) le sont, dans la limite du frein horaire ; au-delà, la décision reste au
     * registre seulement.
     */
    public static void afterDecision(MinecraftServer server, TownRecord.Entry entry) {
        AnnouncementTexts.forDecision(entry).ifPresent(texts -> {
            Announcements store = Announcements.get(server);
            store.automatic(texts[0], texts[1], EconomyClock.now()).ifPresentOrElse(
                    a -> deliver(server, store, a),
                    () -> LOGGER.info("Mairie : trop d'annonces automatiques dans l'heure ; la decision n° {} reste au"
                            + " registre seulement", entry.seq()));
        });
    }

    /** À la connexion (priorité basse, après les autres avis) : les annonces ouvertes pas encore vues, une fois. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        Announcements store = Announcements.get(player.server);
        for (Announcements.Announcement a : store.dueAtLogin(player.getUUID(), EconomyClock.now())) {
            player.sendSystemMessage(chat(a));
            store.markSeen(player.getUUID(), a.seq());
        }
    }
}
