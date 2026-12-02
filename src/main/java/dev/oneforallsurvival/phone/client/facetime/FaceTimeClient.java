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

    private FaceTimeClient() {}

    public static FaceTimeView view() {
        return VIEW;
    }

    /** Un paquet de pose ou de profil ({@link PhoneFaceTimePacket#handle}). */
    public static void accept(PhoneFaceTimePacket packet) {
        VIEW.accept(packet, Util.getMillis());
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
        }
    }

    public static void reset() {
        VIEW.clear();
        FaceTimeRenderer.forget();
    }
}
