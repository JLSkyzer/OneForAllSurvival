package dev.oneforallsurvival.phone.client.camera;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.photo.PhoneMediaStatePacket;
import dev.oneforallsurvival.phone.photo.PhoneMediaUploadPacket;
import dev.oneforallsurvival.phone.photo.PhotoStore;
import dev.oneforallsurvival.phone.photo.client.PhotoClient;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Le viseur de l'appareil photo, côté client (lot T4, tâche 5). Ce n'est pas un écran : un écran ouvert enfermerait la
 * souris hors du jeu et l'on ne pourrait plus cadrer. Le téléphone ferme son écran sans fermer sa session (le serveur la
 * garde ouverte, au plus {@code cameraMaxSeconds}) et le viseur prend la suite : le monde plein écran, sans main ni
 * interface du jeu, le cadre et le déclencheur dessinés par {@link CameraOverlay}.
 *
 * <ul>
 *   <li>clic gauche (attaque) : la photo ; clic droit (utiliser) : bascule photo et selfie ; aucune liaison de touche
 *       n'est changée (l'évènement {@code InteractionKeyMappingTriggered} de Forge est annulé le temps du viseur) ;
 *   <li>Échap (le menu pause qui s'ouvrirait) : retour au téléphone ; tout autre écran qui s'ouvre (inventaire, chat)
 *       ferme le viseur ;
 *   <li>selfie : la caméra passe à la troisième personne de face tant que le mode selfie est choisi (l'aperçu est ce qui
 *       part) et revient à la caméra d'avant en sortant.
 * </ul>
 *
 * <p>Prendre une photo ne demande pas de réseau. Les paquets d'un envoi partent deux par tic ({@link PhotoUploader}) ;
 * si le serveur refuse tout de suite (mémoire pleine, frein), le reste n'est pas envoyé.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CameraClient {

    private static final String KEY = "screen.oneforallsurvival.phone.camera.status.";
    private static final long NOTE_MILLIS = 2600L;
    private static final long FLASH_MILLIS = 260L;
    private static final int PACKETS_PER_TICK = 2;

    private static final CameraMode MODE = new CameraMode();
    private static final AtomicInteger UPLOADS = new AtomicInteger();
    private static final Deque<PhoneMediaUploadPacket> OUTGOING = new ArrayDeque<>();
    @Nullable private static CameraType previousType;
    private static long flashAt = Long.MIN_VALUE / 2;
    private static String note = "";
    private static boolean noteAlert;
    private static long noteUntil;
    /** L'envoi dont on attend l'issue (0 : aucun), et celui dont l'issue a déjà été montrée. */
    private static int awaiting;
    private static int shots;

    private CameraClient() {}

    // --- Lu par le jeu et par un automate ---------------------------------------------------------------------------

    public static boolean active() {
        return MODE.active();
    }

    public static int session() {
        return MODE.session();
    }

    public static boolean selfie() {
        return MODE.selfie();
    }

    /** Le nombre de photos prises depuis le lancement (essais). */
    public static int shots() {
        return shots;
    }

    /** La ligne d'état montrée (essais). */
    public static String note() {
        return note;
    }

    /** Un envoi est-il en cours de préparation ou de départ ? (essais) */
    public static boolean busy() {
        return MODE.busy() || !OUTGOING.isEmpty() || PhotoCapture.waiting();
    }

    // --- Entrée et sortie -------------------------------------------------------------------------------------------

    /**
     * Ouvre le viseur sur cette session (l'écran du téléphone vient de se fermer sans fermer la session). Prévient le
     * serveur, qui garde la session ouverte et surveille la durée.
     */
    public static void enter(int session, boolean selfie) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !MODE.enter(session, selfie, System.currentTimeMillis())) {
            return;
        }
        previousType = mc.options.getCameraType();
        PhoneClient.sendCamera(session, true);
        applyCamera(mc);
        note = "";
        noteUntil = 0L;
    }

    /**
     * Ferme le viseur : la caméra revient, le serveur est prévenu et, avec {@code toPhone}, l'écran du téléphone se rouvre
     * sur la même session. Sans effet viseur fermé.
     */
    public static void exit(boolean toPhone) {
        if (!MODE.active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int session = MODE.session();
        MODE.exit();
        PhotoCapture.cancel();
        if (previousType != null) {
            mc.options.setCameraType(previousType);
            previousType = null;
        }
        if (toPhone) {
            PhoneClient.sendCamera(session, false);
            PhoneClient.reopen(session);
        }
    }

    /** Le serveur a fermé la session pendant le viseur : le viseur se ferme, rien n'est renvoyé. */
    public static void closedByServer(@Nullable Component why) {
        if (!MODE.active()) {
            return;
        }
        exit(false);
        if (why != null) {
            Minecraft.getInstance().gui.setOverlayMessage(why, false);
        }
    }

    private static void applyCamera(Minecraft mc) {
        CameraType wanted = MODE.selfie() ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON;
        if (mc.options.getCameraType() != wanted) {
            mc.options.setCameraType(wanted);
        }
    }

    // --- Le déclencheur ---------------------------------------------------------------------------------------------

    /** Un appui sur le déclencheur (clic gauche du viseur). */
    public static void shutter() {
        Minecraft mc = Minecraft.getInstance();
        CameraMode.Shot shot = MODE.trigger(System.currentTimeMillis());
        if (shot != CameraMode.Shot.TAKEN) {
            return;
        }
        shots++;
        flashAt = Util.getMillis();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6f));
        say(Component.translatable(KEY + "sending").getString(), false, 60_000L);
        int session = MODE.session();
        boolean selfie = MODE.selfie();
        // Plafonds : ceux du fichier de réglages du client (les mêmes valeurs par défaut que le serveur).
        PhotoCapture.request(PhoneConfig.photoMaxBytes(), PhoneConfig.photoMaxWidth(), PhoneConfig.photoMaxHeight(), jpeg -> afterCapture(session, selfie, jpeg));
    }

    private static void afterCapture(int session, boolean selfie, Optional<byte[]> jpeg) {
        MODE.done();
        if (!MODE.active() || session != MODE.session()) {
            return;
        }
        List<PhoneMediaUploadPacket> packets = jpeg.map(j -> {
            int upload = UPLOADS.incrementAndGet();
            awaiting = upload;
            return PhotoUploader.packets(session, upload, j, selfie);
        }).orElse(List.of());
        if (packets.isEmpty()) {
            awaiting = 0;
            say(Component.translatable(KEY + "failed").getString(), true, NOTE_MILLIS);
            return;
        }
        OUTGOING.clear();
        OUTGOING.addAll(packets);
    }

    private static void say(String text, boolean alert, long millis) {
        note = text;
        noteAlert = alert;
        noteUntil = Util.getMillis() + millis;
    }

    // --- Évènements -------------------------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        PhotoCapture.tick();
        if (MODE.active()) {
            if (mc.player == null || mc.level == null) {
                exit(false);
                return;
            }
            if (MODE.expired(System.currentTimeMillis())) {
                int session = MODE.session();
                exit(false);
                PhoneClient.sendClose(session);
                mc.gui.setOverlayMessage(Component.translatable("message.oneforallsurvival.phone.closed.camera_timeout"),
                        false);
                return;
            }
            applyCamera(mc); // une autre liaison (F5) ne change pas ce que le viseur montre
            outcome();
        }
        sendNext(mc);
    }

    /** Deux paquets de l'envoi en cours par tic ; un refus du serveur (voir {@link #outcome}) retire le reste. */
    private static void sendNext(Minecraft mc) {
        for (int i = 0; i < PACKETS_PER_TICK && !OUTGOING.isEmpty(); i++) {
            if (mc.getConnection() == null) {
                OUTGOING.clear();
                return;
            }
            BenchNetwork.CHANNEL.sendToServer(OUTGOING.poll());
        }
    }

    /** La première issue de l'envoi en cours fait la ligne d'état ; les suivantes (refus des morceaux perdus) s'ignorent. */
    private static void outcome() {
        PhoneMediaStatePacket last = PhotoClient.lastOutcome();
        if (awaiting != 0 && last != null && last.upload() == awaiting) {
            int upload = awaiting;
            awaiting = 0;
            PhotoStore.Outcome o = last.outcome();
            switch (o) {
                case STORED -> say(Component.translatable(KEY + "saved").getString(), false, NOTE_MILLIS);
                case PLAYER_FULL, SERVER_FULL -> say(Component.translatable(KEY + "full").getString(), true, NOTE_MILLIS);
                case TOO_FAST -> say(Component.translatable(KEY + "slow").getString(), true, NOTE_MILLIS);
                default -> say(Component.translatable(KEY + "refused").getString(), true, NOTE_MILLIS);
            }
            if (o != PhotoStore.Outcome.STORED) {
                OUTGOING.removeIf(p -> p.upload() == upload);
            }
        }
        if (awaiting == 0 && !note.isEmpty() && Util.getMillis() > noteUntil) {
            note = "";
        }
    }

    /** Clic gauche : la photo ; clic droit : photo ou selfie. Les liaisons du jeu ne sont pas touchées. */
    @SubscribeEvent
    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!MODE.active()) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (event.isAttack()) {
            shutter();
        } else if (event.isUseItem()) {
            if (MODE.toggleSelfie()) {
                applyCamera(Minecraft.getInstance());
            }
        }
    }

    /** Aucun élément vanilla de l'interface (barre d'objets, viseur, vie…) pendant le viseur. */
    @SubscribeEvent
    public static void onOverlay(RenderGuiOverlayEvent.Pre event) {
        if (MODE.active()) {
            event.setCanceled(true);
        }
    }

    /** Pas de main à l'écran : ni dans l'aperçu ni dans l'image. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (MODE.active()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onStage(RenderLevelStageEvent event) {
        if (MODE.active()) {
            PhotoCapture.onStage(event);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        if (!MODE.active()) {
            return;
        }
        float flash = Math.max(0f, 1f - (Util.getMillis() - flashAt) / (float) FLASH_MILLIS);
        CameraOverlay.render(event.getGuiGraphics(), MODE.selfie(), MODE.busy(), flash, note, noteAlert);
    }

    /**
     * Échap ouvre le menu pause : pendant le viseur, c'est le retour au téléphone. Tout autre écran (inventaire, chat)
     * qui s'ouvre ferme le viseur sans rouvrir le téléphone.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScreen(ScreenEvent.Opening event) {
        if (!MODE.active() || event.getNewScreen() == null) {
            return;
        }
        Screen next = event.getNewScreen();
        if (next instanceof net.minecraft.client.gui.screens.PauseScreen) {
            event.setCanceled(true);
            exit(true);
        } else {
            int session = MODE.session();
            exit(false);
            PhoneClient.sendClose(session); // l'écran du téléphone ne reviendra pas : la session se ferme
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        PhotoCapture.cancel();
        OUTGOING.clear();
        awaiting = 0;
        if (MODE.active()) {
            MODE.exit();
            previousType = null;
        }
    }
}
