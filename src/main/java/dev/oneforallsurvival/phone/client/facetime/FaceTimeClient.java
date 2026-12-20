package dev.oneforallsurvival.phone.client.facetime;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import net.minecraft.Util;

/**
 * Le FaceTime vu du client (lot T4, tâche 9) : une seule {@link FaceTimeView}, à l'appel en cours. Fil principal du
 * client seulement ; oubliée à la déconnexion et à la fin de l'appel.
 */
public final class FaceTimeClient {

    private static final FaceTimeView VIEW = new FaceTimeView();
    private static final CallFrameView FRAME_VIEW = new CallFrameView();
    /** L'image du monde de l'autre bout, en texture (une seule, remplacée à chaque image). */
    @javax.annotation.Nullable private static dev.oneforallsurvival.phone.photo.client.PhotoTexture frame;

    private FaceTimeClient() {}

    public static FaceTimeView view() {
        return VIEW;
    }

    /** Un paquet de pose ou de profil ({@link PhoneFaceTimePacket#handle}). */
    public static void accept(PhoneFaceTimePacket packet) {
        VIEW.accept(packet, Util.getMillis());
    }

    /** Une image de ce que la caméra de l'autre bout voit ({@link PhoneCallFrameDownPacket}). */
    public static void acceptFrame(dev.oneforallsurvival.phone.call.PhoneCallFrameDownPacket packet) {
        if (!FRAME_VIEW.accept(VIEW.callId(), packet.callId(), Util.getMillis())) {
            return;
        }
        dev.oneforallsurvival.phone.photo.client.PhotoTexture.of(packet.jpeg()).ifPresent(texture -> {
            closeFrame();
            frame = texture;
        });
    }

    /** L'image du monde de l'autre bout, si une image récente de cet appel est là ; sinon nulle (l'avatar est montré). */
    @javax.annotation.Nullable
    public static dev.oneforallsurvival.phone.photo.client.PhotoTexture worldFrame() {
        return frame != null && FRAME_VIEW.fresh(VIEW.callId(), Util.getMillis()) ? frame : null;
    }

    private static void closeFrame() {
        if (frame != null) {
            frame.close();
            frame = null;
        }
    }

    /**
     * Un état d'appel : on suit l'appel décroché dont l'autre bout montre sa caméra, et rien d'autre. Sinon on ne garde
     * rien : un profil reviendra à la prochaine caméra allumée.
     */
    public static void onCall(PhoneCallStatePacket call) {
        boolean shown = call.here() && call.phase() == PhoneCallStatePacket.Phase.ACTIVE && call.cameraTheirs();
        if (shown) {
            VIEW.follow(call.callId());
        } else {
            VIEW.clear();
            FRAME_VIEW.clear();
            closeFrame();
        }
    }

    public static void reset() {
        VIEW.clear();
        FRAME_VIEW.clear();
        closeFrame();
        FaceTimeRenderer.forget();
    }
}
