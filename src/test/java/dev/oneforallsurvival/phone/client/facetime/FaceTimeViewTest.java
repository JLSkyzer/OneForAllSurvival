package dev.oneforallsurvival.phone.client.facetime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.call.PhoneFaceTimePacket;
import java.util.List;
import org.junit.jupiter.api.Test;

class FaceTimeViewTest {

    private static PhoneFaceTimePacket pose(int call, float yaw, float pitch, boolean talking) {
        return PhoneFaceTimePacket.pose(call, yaw, pitch, talking);
    }

    @Test
    void laTeteVaVersSaCibleEnUnPas() {
        FaceTimeView v = new FaceTimeView();
        v.follow(7);
        assertTrue(v.accept(pose(7, 40, 10, false), 1000));
        assertEquals(0f, v.sample(1000).yaw(), 1e-4);
        assertEquals(20f, v.sample(1050).yaw(), 1e-4);
        assertEquals(5f, v.sample(1050).pitch(), 1e-4);
        assertEquals(40f, v.sample(1100).yaw(), 1e-4);
        assertEquals(40f, v.sample(9000).yaw(), 1e-4);
    }

    @Test
    void uneNouvellePosePartDeCeQuiEstMontreSansSaut() {
        FaceTimeView v = new FaceTimeView();
        v.follow(7);
        v.accept(pose(7, 40, 0, false), 1000);
        // À mi-chemin (20), une nouvelle cible à -20 : on part de 20, pas de 40.
        v.accept(pose(7, -20, 0, false), 1050);
        assertEquals(20f, v.sample(1050).yaw(), 1e-4);
        assertEquals(0f, v.sample(1100).yaw(), 1e-4);
        assertEquals(-20f, v.sample(1150).yaw(), 1e-4);
    }

    @Test
    void unePoseQuiNArrivePasEstGardeeEtNonOubliee() {
        FaceTimeView v = new FaceTimeView();
        v.follow(3);
        v.accept(pose(3, 30, -10, true), 100);
        // Cinq secondes sans paquet (le serveur n'envoie que ce qui change) : la tete reste et la voix aussi.
        FaceTimeView.Sample s = v.sample(5100);
        assertEquals(30f, s.yaw(), 1e-4);
        assertEquals(-10f, s.pitch(), 1e-4);
        assertTrue(s.talking());
    }

    @Test
    void unPaquetPerduNeFaitPasSauterLaTeteQuandLeSuivantArrive() {
        FaceTimeView v = new FaceTimeView();
        v.follow(3);
        v.accept(pose(3, 10, 0, false), 0 + 1);
        // Le paquet de 20 est perdu ; celui de 40 arrive 400 ms plus tard : la tête était déjà à 10, elle part de 10.
        v.accept(pose(3, 40, 0, false), 401);
        assertEquals(10f, v.sample(401).yaw(), 1e-4);
        assertEquals(25f, v.sample(451).yaw(), 1e-4);
    }

    @Test
    void unPaquetDUnAutreAppelEstIgnore() {
        FaceTimeView v = new FaceTimeView();
        v.follow(3);
        assertFalse(v.accept(pose(4, 40, 0, true), 10));
        assertEquals(0f, v.sample(1000).yaw(), 1e-4);
        assertFalse(v.sample(1000).talking());
    }

    @Test
    void leProfilPeutPrecederLEtatDAppel() {
        FaceTimeView v = new FaceTimeView();
        assertTrue(v.accept(PhoneFaceTimePacket.profile(9, "Maelle", List.of()), 5));
        assertEquals("Maelle", v.name());
        assertTrue(v.profiled());
        assertEquals(9, v.callId());
        // L'état d'appel du même appel ne le vide pas.
        v.follow(9);
        assertTrue(v.profiled());
        // Un autre appel repart de zéro.
        v.follow(10);
        assertFalse(v.profiled());
        assertEquals("", v.name());
    }

    @Test
    void clearOublieTout() {
        FaceTimeView v = new FaceTimeView();
        v.accept(pose(2, 20, 20, true), 1);
        v.clear();
        assertEquals(0, v.callId());
        assertEquals(0f, v.sample(1000).yaw(), 1e-4);
        assertFalse(v.sample(1000).talking());
    }

    @Test
    void leJournalNeMontreNiNomNiSkin() {
        FaceTimeView v = new FaceTimeView();
        v.accept(PhoneFaceTimePacket.profile(9, "Maelle", List.of(
                new PhoneFaceTimePacket.Property("textures", "SECRET", "SIGNATURE"))), 5);
        String text = v.toString();
        assertFalse(text.contains("Maelle"));
        assertFalse(text.contains("SECRET"));
        assertFalse(text.contains("SIGNATURE"));
    }
}
