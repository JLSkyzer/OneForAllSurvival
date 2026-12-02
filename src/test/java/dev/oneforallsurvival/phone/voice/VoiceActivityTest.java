package dev.oneforallsurvival.phone.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Qui parle (FaceTime, lot T4, tâche 8) : lu au tic serveur, écrit par le fil vocal, mémoire bornée. */
class VoiceActivityTest {

    private static final UUID ROBIN = new UUID(1, 1);
    private static final UUID ALEX = new UUID(2, 2);

    @BeforeEach
    @AfterEach
    void remettreAZero() {
        VoiceActivity.reset();
    }

    @Test
    void personneNeParleAuDepart() {
        assertFalse(VoiceActivity.talking(ROBIN));
        assertFalse(VoiceActivity.talking(null));
    }

    @Test
    void unMicroSimuleFaitParlerPuisPlusUneSecondeApres() {
        VoiceActivity.tick(1_000);
        VoiceActivity.mark(ROBIN);
        assertTrue(VoiceActivity.talking(ROBIN), "dans le tic même");
        assertFalse(VoiceActivity.talking(ALEX), "un autre joueur ne parle pas");
        VoiceActivity.tick(1_000 + VoiceActivity.TALK_WINDOW_TICKS);
        assertTrue(VoiceActivity.talking(ROBIN), "à la limite de la fenêtre");
        VoiceActivity.tick(1_000 + VoiceActivity.TALK_WINDOW_TICKS + 1);
        assertFalse(VoiceActivity.talking(ROBIN), "passée la fenêtre");
        VoiceActivity.tick(1_020);
        assertFalse(VoiceActivity.talking(ROBIN), "une seconde après : faux");
    }

    @Test
    void uneTrameNouvelleRepousseLaFenetre() {
        VoiceActivity.tick(50);
        VoiceActivity.mark(ROBIN);
        VoiceActivity.tick(58);
        VoiceActivity.mark(ROBIN);
        VoiceActivity.tick(66);
        assertTrue(VoiceActivity.talking(ROBIN), "8 tics après la dernière trame");
    }

    @Test
    void uneFinDeParoleOuUnOubliCoupeTout() {
        VoiceActivity.tick(10);
        VoiceActivity.mark(ROBIN);
        VoiceActivity.mark(ALEX);
        VoiceActivity.stop(ROBIN);
        assertFalse(VoiceActivity.talking(ROBIN));
        assertTrue(VoiceActivity.talking(ALEX));
        VoiceActivity.forget(ALEX);
        assertFalse(VoiceActivity.talking(ALEX));
        VoiceActivity.stop(null);
        VoiceActivity.forget(null);
        VoiceActivity.mark(null);
        assertEquals(0, VoiceActivity.size());
    }

    @Test
    void laMemoireResteBornee() {
        VoiceActivity.tick(95);
        for (int i = 0; i < 500; i++) {
            VoiceActivity.mark(new UUID(0, i));
        }
        assertEquals(500, VoiceActivity.size());
        VoiceActivity.tick(VoiceActivity.PURGE_PERIOD);
        assertEquals(500, VoiceActivity.size(), "les récents restent");
        VoiceActivity.tick(VoiceActivity.PURGE_PERIOD * 2);
        assertEquals(0, VoiceActivity.size(), "les muets depuis longtemps sont oubliés");
    }

    /** Le fil vocal écrit pendant que le serveur lit : rien ne casse, tout est vu. */
    @Test
    void leFilVocalEcritSansVerrou() throws InterruptedException {
        ExecutorService vocal = Executors.newFixedThreadPool(4);
        CountDownLatch fini = new CountDownLatch(4);
        for (int t = 0; t < 4; t++) {
            int fil = t;
            vocal.execute(() -> {
                for (int i = 0; i < 2_000; i++) {
                    VoiceActivity.mark(new UUID(fil, i % 50));
                }
                fini.countDown();
            });
        }
        for (int tic = 0; tic < 300; tic++) {
            VoiceActivity.tick(tic);
            VoiceActivity.talking(ROBIN);
        }
        assertTrue(fini.await(10, TimeUnit.SECONDS));
        vocal.shutdown();
        assertTrue(VoiceActivity.size() <= 200, "au plus un par parleur distinct : " + VoiceActivity.size());
    }
}
