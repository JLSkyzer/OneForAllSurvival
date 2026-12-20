package dev.oneforallsurvival.phone.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.PhoneCallStatePacket.Phase;
import dev.oneforallsurvival.phone.client.CallOverlayModel.Hit;
import dev.oneforallsurvival.phone.client.CallOverlayModel.Layout;
import org.junit.jupiter.api.Test;

/** La surcouche d'appel : quand elle se montre, où sont ses deux boutons, ce qu'un clic touche, la durée, aucune touche par défaut. */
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
            for (CallOverlayModel.Rect b : new CallOverlayModel.Rect[] {l.hangup(), l.open()}) {
                assertTrue(b.x() >= l.panel().x() && b.x() + b.width() <= l.panel().x() + l.panel().width(), "bouton dedans");
                assertTrue(b.y() >= l.panel().y() && b.y() + b.height() <= l.panel().y() + l.panel().height());
            }
            assertTrue(l.hangup().x() + l.hangup().width() <= l.open().x(), "boutons côte à côte, sans chevauchement");
            assertTrue(CallOverlayModel.textWidth(l) > 0);
        }
    }

    @Test
    void UnClicTouchePrecisementUnBouton() {
        Layout l = CallOverlayModel.layout(427, 240);
        assertEquals(Hit.HANGUP, CallOverlayModel.hit(l, l.hangup().x() + 1, l.hangup().y() + 1));
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, l.hangup().x() - 5, l.hangup().y() + 5), "à gauche du premier bouton : rien (plus de micro)");
        assertEquals(2, Hit.values().length - 1, "deux boutons seulement : raccrocher et ouvrir");
        assertEquals(Hit.OPEN, CallOverlayModel.hit(l, l.open().x() + l.open().width() - 1, l.open().y() + 2));
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, l.panel().x() + 2, l.panel().y() + 2), "le texte ne touche rien");
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, 0, 0));
        assertEquals(Hit.NONE, CallOverlayModel.hit(l, l.open().x() + l.open().width(), l.open().y() + 2), "bord exclu");
        assertTrue(CallOverlayModel.inPanel(l, l.panel().x() + 2, l.panel().y() + 2));
        assertFalse(CallOverlayModel.inPanel(l, 0, 0));
    }

    @Test
    void AucuneToucheParDefautEtAucuneToucheMicro() throws Exception {
        assertEquals(-1, CallOverlayModel.DEFAULT_KEY, "GLFW_KEY_UNKNOWN : non assignée");
        java.nio.file.Path source = java.nio.file.Path.of(
                "src/main/java/dev/oneforallsurvival/phone/client/CallOverlayClient.java");
        String text = java.nio.file.Files.readString(source);
        assertFalse(text.contains("GLFW_KEY_"), "aucune touche en dur (H, N, B...) dans la surcouche");
        assertFalse(text.contains("call_mute"), "pas de touche micro : c'est Simple Voice Chat");
        assertEquals(2, text.split("CallOverlayModel\\.DEFAULT_KEY", -1).length - 1, "les deux touches restantes sont non assignées");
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
