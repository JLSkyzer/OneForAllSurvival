package dev.oneforallsurvival.phone.call;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Les gestes de la surcouche d'appel passent par le numéro de session 0, qu'aucune session réelle ne porte. */
class CallActionsOverlayTest {

    @Test
    void leNumeroSansEcranEstZeroEtUnePremiereSessionCommenceAUn() {
        assertEquals(0, CallActions.NO_SCREEN);
        PhoneCallActionPacket hangup = new PhoneCallActionPacket(CallActions.NO_SCREEN,
                PhoneCallActionPacket.Action.HANGUP, "12", "");
        assertEquals(0, hangup.session());
        assertTrue(hangup.toString().contains("session=0"));
    }
}
