package dev.oneforallsurvival.phone.client.facetime;

import dev.oneforallsurvival.bench.BenchNetwork;
import dev.oneforallsurvival.phone.PhoneConfig;
import dev.oneforallsurvival.phone.call.PhoneCallFrameUpPacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.client.PhoneClient;
import dev.oneforallsurvival.phone.client.PhoneClientPrefs;
import dev.oneforallsurvival.phone.client.camera.FramePacer;
import dev.oneforallsurvival.phone.client.camera.FrameGrab;
import dev.oneforallsurvival.phone.client.camera.PhotoFrame;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * La caméra d'appel qui montre le monde : pendant un appel vidéo décroché dont la caméra est allumée, et si le joueur a
 * choisi « Caméra : voir le monde » ({@link PhoneClientPrefs}), ce que sa vue montre (le monde autour de lui, les joueurs
 * compris, sans main ni interface) est réduit à {@code callWorldWidth} x {@code callWorldHeight}, encodé en JPEG sous
 * {@code callWorldFrameMaxBytes} et envoyé {@code callWorldFps} fois par seconde au serveur, qui le relaie à l'autre bout
 * seulement ({@code CallFrames}). Le téléphone peut être ouvert ou fermé. Aucune image n'est gardée ni journalisée.
 */
@Mod.EventBusSubscriber(modid = "oneforallsurvival", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CallWorldClient {

    private static final FrameGrab.Slot SLOT = FrameGrab.slot();
    private static FramePacer pacer = new FramePacer(PhoneConfig.callWorldFps());
    private static int sentFrames;

    private CallWorldClient() {}

    /** Les images envoyées depuis le lancement (essais). */
    public static int sentFrames() {
        return sentFrames;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        PhoneCallStatePacket call = PhoneClient.lastCall().orElse(null);
        boolean sending = CallWorldRules.sending(PhoneClientPrefs.instance().callWorld(), PhoneConfig.callWorldAllowed(),
                call, mc.level != null && mc.player != null && mc.getConnection() != null, mc.isPaused());
        if (!sending) {
            SLOT.cancel();
            pacer.reset();
            return;
        }
        long now = System.currentTimeMillis();
        if (!pacer.due(now) || SLOT.waiting()) {
            return;
        }
        if (pacer.intervalMillis() != 1000L / Math.max(1, PhoneConfig.callWorldFps())) {
            pacer = new FramePacer(PhoneConfig.callWorldFps());
        }
        pacer.started(now);
        int callId = call.callId();
        PhotoFrame.Size size = PhotoFrame.fit(mc.getWindow().getWidth(), mc.getWindow().getHeight(),
                PhoneConfig.callWorldWidth(), PhoneConfig.callWorldHeight());
        SLOT.request(Math.min(PhoneConfig.callWorldFrameMaxBytes(), PhoneCallFrameUpPacket.MAX_BYTES), size.width(),
                size.height(), frame -> {
                    pacer.finished();
                    if (frame.isEmpty() || Minecraft.getInstance().getConnection() == null) {
                        return;
                    }
                    PhoneCallStatePacket now2 = PhoneClient.lastCall().orElse(null);
                    if (now2 == null || now2.callId() != callId || !now2.cameraMine()) {
                        return; // la caméra a été coupée ou l'appel fini pendant la prise
                    }
                    BenchNetwork.CHANNEL.sendToServer(new PhoneCallFrameUpPacket(callId, frame.get().width(),
                            frame.get().height(), frame.get().jpeg()));
                    sentFrames++;
                });
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        SLOT.cancel();
        pacer.reset();
    }
}
