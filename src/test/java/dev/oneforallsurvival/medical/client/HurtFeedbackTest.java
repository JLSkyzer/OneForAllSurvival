package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HurtFeedbackTest {

    @Test
    void uneVieQuiMonteEstSilencieuse() {
        assertTrue(HurtFeedback.silent(10f, 10.5f, 0));
        assertTrue(HurtFeedback.silent(10f, 10.5f, 7), "même juste après un coup : un soin n'est pas un coup");
        assertTrue(HurtFeedback.silent(10f, 10f, 0));
    }

    @Test
    void uneVieQuiBaisseSansCoupAnnonceEstSilencieuse() {
        assertTrue(HurtFeedback.silent(10f, 9.5f, 0), "goutte de sang, infection : pas d'animation");
    }

    @Test
    void unVraiCoupGardeSonAnimation() {
        assertFalse(HurtFeedback.silent(10f, 6f, 10), "le paquet de dégât a posé hurtTime : l'animation reste");
        assertFalse(HurtFeedback.silent(10f, 6f, 1));
    }

    @Test
    void laMortSuitSonCours() {
        assertFalse(HurtFeedback.silent(3f, 0f, 0));
        assertFalse(HurtFeedback.silent(3f, -1f, 0));
    }
}
