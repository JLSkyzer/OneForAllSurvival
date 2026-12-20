package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import dev.oneforallsurvival.phone.client.CallOverlayModel.Hit;
import dev.oneforallsurvival.phone.client.CallOverlayModel.Layout;
import org.junit.jupiter.api.Test;

/** La surcouche d'appel : quand elle se montre, où sont ses boutons, ce qu'un clic touche, la durée. */
class CallOverlayModelTest {

    @Test
    void ElleSeMontreSeulementPendantUnAppelQuiSonneCoteAppelantOuDecroche() {
        assertTrue(CallOverlayModel.visible(Phase.ACTIVE, false, false));
        assertTrue(CallOverlayModel.visible(Phase.OUTGOING, false, false));
        assertFalse(CallOverlayModel.visible(Phase.INCOMING, false, false));
        assertFalse(CallOverlayModel.visible(Phase.NONE, false, false));
    }

    @Test
    void ElleSeCacheQuandLeTelephoneEstOuvertOuLeViseurActif() {
        assertFalse(CallOverlayModel.visible(Phase.ACTIVE, true, false));
        assertFalse(CallOverlayModel.visible(Phase.ACTIVE, false, true));
    }

    @Test
    void LePanneauEstEnBasADroiteEtLesBoutonsDansLePanneau() {
        for (int[] size : new int[][] {{427, 240}, {320, 180}, {200, 120}, {1000, 600}}) {
            Layout l = CallOverlayModel.layout(size[0], size[1]);
            assertEquals(size[0] - CallOverlayModel.MARGIN, l.panel().x() + l.panel().width(), "marge droite " + size[0]);
            assertEquals(size[1] - CallOverlayModel.MARGIN, l.panel().y() + l.panel().height(), "marge basse");
            for (CallOverlayModel.Rect b : new CallOverlayModel.Rect[] {l.hangup(), l.mute(), l.open()}) {
                assertTrue(b.x() >= l.panel().x() && b.x() + b.width() <= l.panel().x() + l.panel().width(), "bouton dedans");
                assertTrue(b.y() >= l.panel().y() && b.y() + b.height() <= l.panel().y() + l.panel().height());
            }
            assertTrue(l.hangup().x() + l.hangup().width() <= l.mute().x(), "boutons côte à côte, sans chevauchement");
            assertTrue(l.mute().x() + l.mute().width() <= l.open().x());
            assertTrue(CallOverlayModel.textWidth(l) > 0);
        }
    }

    @Test
    void UnClicTouchePrecisementUnBouton() {
        Layout l = CallOverlayModel.layout(427, 240);
        assertEquals(Hit.HANGUP, CallOverlayModel.hit(l, l.hangup().x() + 1, l.hangup().y() + 1));
        assertEquals(Hit.MUTE, CallOverlayModel.hit(l, l.mute().x() + 5, l.mute().y() + 5));
        assertEquals(Hit.OPEN, CallOverlayModel.hit(l, l.open().x() + l.open().width() - 1, l.open().y() + 2));
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, l.panel().x() + 2, l.panel().y() + 2), "le texte ne touche rien");
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, 0, 0));
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, l.open().x() + l.open().width(), l.open().y() + 2), "bord exclu");
        assertTrue(CallOverlayModel.inPanel(l, l.panel().x() + 2, l.panel().y() + 2));
        assertFalse(CallOverlayModel.inPanel(l, 0, 0));
    }

    @Test
    void LaDureeSEcritMinutesSecondes() {
        assertEquals("0:00", CallOverlayModel.duration(0));
        assertEquals("0:09", CallOverlayModel.duration(9));
        assertEquals("1:05", CallOverlayModel.duration(65));
        assertEquals("59:59", CallOverlayModel.duration(3599));
        assertEquals("1:00:00", CallOverlayModel.duration(3600));
        assertEquals("0:00", CallOverlayModel.duration(-4));
    }
}
