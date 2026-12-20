package dev.oneforallsurvival.phone.client.camera;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FramePacerTest {

    @Test
    void laPremiereImageEstDueToutDeSuiteEtLesSuivantesParIntervalle() {
        FramePacer p = new FramePacer(4);
        assertEquals(250L, p.intervalMillis());
        assertTrue(p.due(0L));
        p.started(0L);
        p.finished();
        assertFalse(p.due(249L));
        assertTrue(p.due(250L));
    }

    @Test
    void uneImageEnCoursBloqueLaSuivante() {
        FramePacer p = new FramePacer(10);
        p.started(0L);
        assertFalse(p.due(500L));
        p.finished();
        assertTrue(p.due(500L));
    }

    @Test
    void uneHorlogeQuiReculeNeBloquePasPourToujours() {
        FramePacer p = new FramePacer(2);
        p.started(1_000_000L);
        p.finished();
        assertTrue(p.due(10L));
    }

    @Test
    void uneCadenceAbsurdeEstRamenee() {
        assertEquals(1000L, new FramePacer(0).intervalMillis());
        assertEquals(1000L, new FramePacer(-3).intervalMillis());
    }
}
