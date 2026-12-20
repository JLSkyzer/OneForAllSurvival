package dev.oneforallsurvival.phone.client.facetime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket;
import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

/** L'image du monde de l'autre bout : fraîche, périmée, d'un autre appel ; et quand la caméra d'appel envoie. */
class CallFrameViewTest {

    @Test
    void uneImageVautJusqu_aSonDelaiPuisL_avatarReprend() {
        CallFrameView v = new CallFrameView();
        assertFalse(v.fresh(5, 0L));
        assertTrue(v.accept(5, 5, 1_000L));
        assertTrue(v.fresh(5, 1_000L));
        assertTrue(v.fresh(5, 1_000L + CallFrameView.FRESH_MILLIS));
        assertFalse(v.fresh(5, 1_001L + CallFrameView.FRESH_MILLIS));
    }

    @Test
    void uneImageDUnAutreAppelOuSansAppelSuiviEstIgnoree() {
        CallFrameView v = new CallFrameView();
        assertFalse(v.accept(5, 6, 0L));
        assertFalse(v.accept(0, 0, 0L));
        assertFalse(v.fresh(5, 0L));
        v.accept(5, 5, 0L);
        assertFalse(v.fresh(6, 10L), "l'appel suivi a changé");
        assertFalse(v.fresh(0, 10L));
    }

    @Test
    void laFinOuUneHorlogeQuiReculeEffacent() {
        CallFrameView v = new CallFrameView();
        v.accept(5, 5, 10_000L);
        assertFalse(v.fresh(5, 9_000L), "horloge reculée");
        v.clear();
        assertFalse(v.fresh(5, 10_001L));
    }

    private static PhoneCallStatePacket call(Phase phase, boolean cameraMine) {
        return new PhoneCallStatePacket(phase, 9, "123", "", 0L, false, false, false, Component.empty(), null, "",
                cameraMine, false);
    }

    @Test
    void lesImagesNePartentQueSiToutEstReuni() {
        PhoneCallStatePacket ok = call(Phase.ACTIVE, true);
        assertTrue(CallWorldRules.sending(true, true, ok, true, false));
        assertFalse(CallWorldRules.sending(false, true, ok, true, false), "pas choisi : l'avatar seulement");
        assertFalse(CallWorldRules.sending(true, false, ok, true, false), "interdit par le serveur");
        assertFalse(CallWorldRules.sending(true, true, call(Phase.ACTIVE, false), true, false), "caméra éteinte");
        assertFalse(CallWorldRules.sending(true, true, call(Phase.OUTGOING, true), true, false), "pas décroché");
        assertFalse(CallWorldRules.sending(true, true, call(Phase.NONE, true), true, false));
        assertFalse(CallWorldRules.sending(true, true, null, true, false));
        assertFalse(CallWorldRules.sending(true, true, ok, false, false), "pas de monde");
        assertFalse(CallWorldRules.sending(true, true, ok, true, true), "jeu en pause");
    }
}
