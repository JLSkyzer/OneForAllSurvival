package dev.oneforallsurvival.phone.client;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.client.web.WebAvailability;
import dev.oneforallsurvival.client.web.WebFallbackNotice;
import dev.oneforallsurvival.phone.PhoneActionPacket;
import dev.oneforallsurvival.phone.PhoneActionPacket.Action;
import dev.oneforallsurvival.phone.PhoneItem;
import dev.oneforallsurvival.phone.PhoneStatePacket;
import dev.oneforallsurvival.phone.PhoneStatePacket.CloseReason;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.net.OperatorNoticePacket;
import dev.oneforallsurvival.phone.net.OperatorView;
import dev.oneforallsurvival.phone.net.client.OperatorPanelScreen;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le téléphone côté client : reçoit les états du serveur (sur le fil du client, par {@code DistExecutor} depuis
 * {@link PhoneStatePacket#handle}) et ouvre, met à jour ou ferme l'écran de la session. Le client ne décide rien : il
 * montre ce que le serveur envoie et lui propose des gestes. Aucun code saisi n'est écrit au journal.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PhoneClient {

    /** Un écran du téléphone (web ou repli). */
    interface Shown {
        /** La session montrée. */
        int session();

        /** Un nouvel état de la même session. */
        void show(PhoneStatePacket state);

        /** Le serveur a fermé la session (ou une autre l'a remplacée) : l'écran ne lui renverra pas {@code CLOSE}. */
        void closedByServer();

        /** Lot T3 : un nouvel état d'appel du porteur (il ne dépend pas de la session). */
        void showCall(PhoneCallStatePacket call);

        /** Retours d'essai du 27/11 : la liste « Partager mon numéro » ; l'écran de repli n'en a pas (pas d'envoi). */
        default void showShare(dev.oneforallsurvival.phone.call.PhoneSharePacket share) {}

        /** Lot T3, tâche 10 : un état de la messagerie (liste, fil, issue d'un envoi, « X écrit… »). */
        default void showMessage(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket message) {}

        /** Lot T4, tâche 6 : un état des photos (galerie, image reçue, introuvable, retirée) déjà pris par {@code PhotoClient}. */
        default void showMedia(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket media,
                dev.oneforallsurvival.phone.photo.client.PhotoClient.Event event) {}

        /** Lot T5 : un état d'Écho (page, issue, publication disparue, pastille) ; la page le prendra (tâche 10). */
        default void showEcho(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket echo) {}

        /** Lot T5 : un état d'Ombre (accueil, canal, issue, pastille) ; la page le prendra (tâche 11). */
        default void showShadow(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket shadow) {}

        /** Lot T5 : un état de l'App Store et de ses applis ; la page le prendra (tâche 12). */
        default void showStore(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket store) {}

        default void showTown(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket town) {}
    }

    @Nullable private static PhoneStatePacket last;
    /** Le dernier état d'appel reçu (lot T3) ; oublié à la déconnexion. */
    @Nullable private static PhoneCallStatePacket lastCall;
    /** La dernière liste de conversations reçue (lot T3, tâche 10) ; oubliée à la déconnexion. */
    @Nullable private static dev.oneforallsurvival.phone.message.PhoneMessageStatePacket lastMessages;
    /** Le dernier panneau de l'appli « Antenne » fermé par le joueur : une vue de ce numéro arrivée après ne le rouvre pas. */
    private static int closedAntenna = -1;

    /** Les brouillons de notes (lot T5) : en mémoire, tant que le jeu tourne. */
    private static final NoteDrafts DRAFTS = new NoteDrafts();

    private PhoneClient() {}

    /** La case du brouillon de notes de l'écran qui montre {@code shown}. */
    static NoteDrafts.Slot noteSlot(Supplier<PhoneStatePacket> shown) {
        return new NoteDrafts.Slot() {
            @Override
            public Optional<NoteDrafts.Draft> get() {
                return noteKey(shown.get()).flatMap(DRAFTS::get);
            }

            @Override
            public void keep(@Nullable NoteDrafts.Draft draft) {
                noteKey(shown.get()).ifPresent(key -> DRAFTS.keep(key, draft));
            }
        };
    }

    private static Optional<NoteDrafts.Key> noteKey(PhoneStatePacket state) {
        Minecraft mc = Minecraft.getInstance();
        if (state.lock() != PhoneStatePacket.Lock.UNLOCKED || mc.player == null) {
            return Optional.empty();
        }
        UUID player = mc.player.getUUID();
        return DRAFTS.phoneOf(state.session(), PhoneClient::heldPhone)
                .map(phone -> new NoteDrafts.Key(player, phone, state.owner() + ":" + state.ownerName()));
    }

    /** Le téléphone en main, comme un clic droit le choisit : la main principale s'il y est, sinon l'autre. */
    private static Optional<UUID> heldPhone() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return Optional.empty();
        }
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof PhoneItem)) {
            stack = mc.player.getOffhandItem();
        }
        return stack.getItem() instanceof PhoneItem ? PhoneItem.phoneId(stack) : Optional.empty();
    }

    /** Un téléphone effacé (fermé comme tel, ou revenu à son assistant) perd son brouillon. */
    private static void draftsOf(PhoneStatePacket state) {
        if (state.kind() == PhoneStatePacket.Kind.OPEN) {
            DRAFTS.forgetSessions();
        }
        boolean erased = state.kind() == PhoneStatePacket.Kind.CLOSE ? state.reason() == CloseReason.ERASED
                : state.lock() == PhoneStatePacket.Lock.SETUP;
        if (erased) {
            DRAFTS.phoneOf(state.session(), PhoneClient::heldPhone).ifPresent(DRAFTS::erase);
        } else if (state.kind() == PhoneStatePacket.Kind.OPEN) {
            DRAFTS.phoneOf(state.session(), PhoneClient::heldPhone);
        }
    }

    /** Le dernier état reçu du serveur, quelle que soit sa sorte. */
    public static Optional<PhoneStatePacket> last() {
        return Optional.ofNullable(last);
    }

    /** La sortie du monde oublie le dernier état (il peut porter le nom du propriétaire). */
    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        last = null;
        lastCall = null;
        lastMessages = null;
        // Les numéros de panneau repartent de 1 sur un serveur relancé (revue de la tâche 10, mineur 5).
        closedAntenna = -1;
        DRAFTS.forgetSessions();
        OperatorPanelScreen.forgetSessions();
        dev.oneforallsurvival.phone.photo.client.PhotoClient.reset();
        dev.oneforallsurvival.phone.vocal.client.VoiceClient.reset();
        dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.reset();
    }

    static void remember(PhoneStatePacket state) {
        last = state;
    }

    /** Le dernier état d'appel reçu du serveur (lot T3), écran ouvert ou non. */
    public static Optional<PhoneCallStatePacket> lastCall() {
        return Optional.ofNullable(lastCall);
    }

    /**
     * Un état d'appel (lot T3) : gardé, et passé à l'écran du téléphone s'il est ouvert (page ou repli, sous le panneau
     * de l'appli « Antenne » compris). Écran fermé, le serveur passe lui-même ses messages en barre d'action.
     */
    public static void acceptCall(PhoneCallStatePacket call) {
        lastCall = call;
        dev.oneforallsurvival.phone.client.facetime.FaceTimeClient.onCall(call);
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showCall(call);
        }
    }

    /** La dernière liste de conversations reçue du serveur (lot T3, tâche 10), écran ouvert ou non. */
    public static Optional<dev.oneforallsurvival.phone.message.PhoneMessageStatePacket> lastMessages() {
        return Optional.ofNullable(lastMessages);
    }

    /**
     * Un état de la messagerie (lot T3, tâche 10) : la liste est gardée (pastille de l'icône, ouverture suivante), puis
     * tout est passé à l'écran du téléphone s'il est ouvert. Écran fermé, le serveur passe lui-même « Message de … » en
     * barre d'action.
     */
    public static void acceptMessage(dev.oneforallsurvival.phone.message.PhoneMessageStatePacket message) {
        if (message.kind() == dev.oneforallsurvival.phone.message.PhoneMessageStatePacket.Kind.LIST) {
            lastMessages = message;
        }
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showMessage(message);
        }
    }

    /**
     * L'état des photos (lot T4) : issue d'un envoi, galerie, morceaux d'image, retrait. Gardé par
     * {@code PhotoClient}, en mémoire seulement.
     */
    public static void acceptMedia(dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket media) {
        dev.oneforallsurvival.phone.photo.client.PhotoClient.Event event =
                dev.oneforallsurvival.phone.photo.client.PhotoClient.accept(media);
        Minecraft mc = Minecraft.getInstance();
        Shown shown = shown(mc.screen);
        if (shown != null) {
            shown.showMedia(media, event);
        } else if (event == dev.oneforallsurvival.phone.photo.client.PhotoClient.Event.IMAGE_PUSHED
                && (mc.screen == null || mc.screen instanceof dev.oneforallsurvival.phone.photo.client.PhotoViewerScreen)
                && !dev.oneforallsurvival.phone.client.camera.CameraClient.active()) {
            // Une image que personne n'a demandée : celle de /phone photos voir, chez le membre de l'équipe.
            java.util.UUID photo = dev.oneforallsurvival.phone.photo.client.PhotoClient.lastReady();
            if (photo != null) {
                mc.setScreen(new dev.oneforallsurvival.phone.photo.client.PhotoViewerScreen(photo));
            }
        }
    }

    /** Un état d'Écho (lot T5) : à l'écran du téléphone ouvert seulement, rien n'en est gardé écran fermé. */
    public static void acceptEcho(dev.oneforallsurvival.phone.echo.PhoneEchoStatePacket echo) {
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showEcho(echo);
        }
    }

    /** Un état d'Ombre (lot T5) : à l'écran du téléphone ouvert seulement, sans son ni message à l'écran. */
    public static void acceptShadow(dev.oneforallsurvival.phone.shadow.PhoneShadowStatePacket shadow) {
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showShadow(shadow);
        }
    }

    /** Un état de l'App Store et de ses applis (lot T5) : à l'écran du téléphone ouvert seulement. */
    public static void acceptStore(dev.oneforallsurvival.phone.store.PhoneStoreStatePacket store) {
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showStore(store);
        }
    }

    /** La réponse de l'appli Mairie (lot Maire M4) : à l'écran du téléphone ouvert seulement. */
    public static void acceptTown(dev.oneforallsurvival.townhall.app.PhoneTownStatePacket town) {
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showTown(town);
        }
    }

    /** La liste « Partager mon numéro » : à l'écran du téléphone ouvert seulement (écran fermé, rien). */
    public static void acceptShare(dev.oneforallsurvival.phone.call.PhoneSharePacket share) {
        Shown shown = shown(Minecraft.getInstance().screen);
        if (shown != null) {
            shown.showShare(share);
        }
    }

    /**
     * L'écran du téléphone montré : la page ou le repli, ou le repli caché sous le panneau de l'appli « Antenne »
     * (tâche 10 : ses états lui arrivent toujours, et une fermeture de la session ferme aussi le panneau).
     */
    @Nullable
    static Shown shown(@Nullable net.minecraft.client.gui.screens.Screen screen) {
        if (screen instanceof Shown s) {
            return s;
        }
        return screen instanceof OperatorPanelScreen p && p.back() instanceof Shown s ? s : null;
    }

    public static void accept(PhoneStatePacket state) {
        Minecraft mc = Minecraft.getInstance();
        remember(state);
        draftsOf(state);
        if (dev.oneforallsurvival.phone.client.camera.CameraClient.active()) {
            // Le viseur garde la session : une ouverture la remplace, une fermeture du serveur la ferme.
            if (state.kind() == PhoneStatePacket.Kind.OPEN) {
                dev.oneforallsurvival.phone.client.camera.CameraClient.exit(false);
            } else if (state.kind() == PhoneStatePacket.Kind.CLOSE
                    && state.session() == dev.oneforallsurvival.phone.client.camera.CameraClient.session()) {
                dev.oneforallsurvival.phone.client.camera.CameraClient.closedByServer(closeMessage(state.reason()));
                return;
            }
        }
        if (state.kind() == PhoneStatePacket.Kind.OPEN) {
            dev.oneforallsurvival.phone.photo.client.PhotoClient.newSession();
            // Revue de la tâche 4a, I3 : une ouverture oublie l'état d'appel d'avant (message, numéro, carnet d'un autre
            // téléphone) ; le serveur envoie l'état de cette session juste après.
            lastCall = null;
        }
        Shown shown = shown(mc.screen);
        if ((state.kind() == PhoneStatePacket.Kind.OPEN || state.kind() == PhoneStatePacket.Kind.CLOSE)
                && mc.screen instanceof OperatorPanelScreen panel && shown != null
                && (state.kind() == PhoneStatePacket.Kind.OPEN || shown.session() == state.session())) {
            // La session sous le panneau est fermée ou remplacée par le serveur : le panneau se retire sans rien dire.
            panel.phoneClosedByServer();
        }
        switch (state.kind()) {
            case OPEN -> {
                if (shown != null) {
                    // Une nouvelle session remplace l'ancienne : le serveur l'a déjà oubliée.
                    shown.closedByServer();
                }
                if (WebAvailability.ready()) {
                    mc.setScreen(new PhoneWebScreen(state));
                } else {
                    WebFallbackNotice.warnOnce(WebAvailability.failure());
                    mc.setScreen(new PhoneFallbackScreen(state));
                }
            }
            case UPDATE -> {
                if (shown != null && shown.session() == state.session()) {
                    shown.show(state);
                }
            }
            case CLOSE -> {
                if (shown != null && shown.session() == state.session()) {
                    shown.closedByServer();
                    mc.setScreen(null);
                    Component why = closeMessage(state.reason());
                    if (why != null) {
                        mc.gui.setOverlayMessage(why, false);
                    }
                }
            }
        }
    }

    /**
     * Une vue de l'appli « Antenne » (source {@code PHONE}, lot T2, tâche 10) : la page du téléphone la reçoit
     * ({@code window.phone.antenna}) ; sur l'écran de repli, elle ouvre le panneau Minecraft par-dessus ; un panneau
     * déjà ouvert de ce numéro est mis à jour. Ailleurs (téléphone fermé), rien.
     */
    public static void acceptAntenna(OperatorView view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof OperatorPanelScreen open && open.back() != null) {
            open.show(view);
        } else if (mc.screen instanceof PhoneWebScreen web && view.session() != closedAntenna) {
            web.antenna(view);
        } else if (mc.screen instanceof PhoneFallbackScreen fallback && view.session() != closedAntenna) {
            fallback.openAntenna(view);
        }
    }

    /** Un mot du serveur pour l'appli « Antenne » de la page (retour d'un geste, ou fermeture). */
    public static void antennaNotice(OperatorNoticePacket notice) {
        if (Minecraft.getInstance().screen instanceof PhoneWebScreen web) {
            web.antennaNotice(notice);
        }
    }

    /** Le joueur a fermé l'appli de ce numéro : une vue en route ne la rouvre pas. */
    public static void antennaClosed(int session) {
        closedAntenna = session;
    }

    /** Le message en barre d'action d'une fermeture par le serveur ; rien pour une fermeture ordinaire. */
    @Nullable
    static Component closeMessage(CloseReason reason) {
        return switch (reason) {
            case BATTERY_EMPTY, PHONE_GONE, ERASED, CAMERA_TIMEOUT -> Component.translatable(
                    "message.oneforallsurvival.phone.closed." + reason.name().toLowerCase(Locale.ROOT));
            case NONE, CLOSED -> null;
        };
    }

    /** Envoie un geste au serveur (sans effet hors connexion). */
    static void send(PhoneActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste d'appel au serveur (repli, lot T3 tâche 7 ; sans effet hors connexion). */
    static void sendCall(dev.oneforallsurvival.phone.call.PhoneCallActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste de messagerie au serveur (page et repli, lot T3 tâche 10 ; sans effet hors connexion). */
    static void sendMessage(dev.oneforallsurvival.phone.message.PhoneMessageActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste de photos au serveur (page et repli, lot T4, tâche 6 ; sans effet hors connexion). */
    static void sendMedia(dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste de l'App Store ou d'une de ses applis (repli, lot T5, tâche 13 ; sans effet hors connexion). */
    static void sendStore(dev.oneforallsurvival.phone.store.PhoneStoreActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste de l'appli Mairie (lot Maire M4 ; sans effet hors connexion). */
    static void sendTown(dev.oneforallsurvival.townhall.app.PhoneTownActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste d'Écho (repli, lot T5, tâche 13 ; sans effet hors connexion). */
    static void sendEcho(dev.oneforallsurvival.phone.echo.PhoneEchoActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Envoie un geste d'Ombre (repli, lot T5, tâche 13 ; sans effet hors connexion). */
    static void sendShadow(dev.oneforallsurvival.phone.shadow.PhoneShadowActionPacket packet) {
        if (Minecraft.getInstance().getConnection() != null) {
            BenchNetwork.CHANNEL.sendToServer(packet);
        }
    }

    /** Le joueur a fermé l'écran : le serveur arrête la session (et la dépense de batterie). */
    public static void sendClose(int session) {
        send(new PhoneActionPacket(session, Action.CLOSE, "", "", false));
    }

    /** Le viseur de l'appareil photo s'ouvre ({@code enter}) ou se ferme : le serveur garde la session et surveille la durée. */
    public static void sendCamera(int session, boolean enter) {
        send(new PhoneActionPacket(session, enter ? Action.CAMERA_ENTER : Action.CAMERA_EXIT, "", "", false));
    }

    /**
     * Rouvre l'écran du téléphone sur la session que le viseur a gardée (page, ou repli sans navigateur), avec le dernier
     * état reçu : le serveur en a envoyé un à la sortie du viseur. Sans état de cette session, rien.
     */
    public static void reopen(int session) {
        Minecraft mc = Minecraft.getInstance();
        PhoneStatePacket state = last;
        if (state == null || state.session() != session) {
            return;
        }
        mc.tell(() -> {
            if (mc.screen != null) {
                return;
            }
            if (WebAvailability.ready()) {
                mc.setScreen(new PhoneWebScreen(state));
            } else {
                mc.setScreen(new PhoneFallbackScreen(state));
            }
        });
    }
}
