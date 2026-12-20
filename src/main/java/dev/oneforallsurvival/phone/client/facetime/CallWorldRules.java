package dev.oneforallsurvival.phone.client.facetime;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;

/**
 * Quand la caméra d'appel montre le monde, règle pure : il faut que le joueur l'ait choisi (« Caméra : voir le monde »), que
 * le serveur le permette ({@code callWorldAllowed}), qu'un appel ordinaire soit décroché avec sa caméra allumée, et que
 * le jeu tourne (monde chargé, pas en pause). Sinon rien ne part : l'interlocuteur voit l'avatar.
 */
public final class CallWorldRules {

    private CallWorldRules() {}

    public static boolean sending(boolean chosen, boolean allowedByServer, PhoneCallStatePacket call,
            boolean worldLoaded, boolean paused) {
        return chosen && allowedByServer && worldLoaded && !paused && call != null && call.phase() == Phase.ACTIVE
                && call.cameraMine() && call.callId() > 0;
    }
}
