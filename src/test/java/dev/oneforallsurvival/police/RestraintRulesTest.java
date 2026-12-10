package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.police.RestraintRules.Gesture;
import dev.oneforallsurvival.police.RestraintRules.Level;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** La règle commune des contraintes : la table des permis (attendus écrits en clair), le niveau, le joueur à terre. */
class RestraintRulesTest {

    private static final Set<Gesture> TOUS = EnumSet.allOf(Gesture.class);

    private static void attendu(Level niveau, Set<Gesture> permis) {
        for (Gesture geste : TOUS) {
            assertEquals(permis.contains(geste), RestraintRules.may(niveau, geste), niveau + " / " + geste);
        }
    }

    @Test
    void unJoueurLibreFaitTout() {
        attendu(Level.FREE, TOUS);
    }

    @Test
    void unEtourdiNiFrappeNiSeSertNiCourt() {
        attendu(Level.STUNNED, EnumSet.of(Gesture.PLACE, Gesture.BREAK, Gesture.OPEN_SCREEN, Gesture.DROP,
                Gesture.SWAP_HANDS));
        assertFalse(RestraintRules.may(Level.STUNNED, Gesture.USE_ITEM));
        assertFalse(RestraintRules.may(Level.STUNNED, Gesture.ATTACK));
        assertFalse(RestraintRules.may(Level.STUNNED, Gesture.SPRINT));
    }

    @Test
    void unMenotteNeFaitRien() {
        attendu(Level.CUFFED, EnumSet.noneOf(Gesture.class));
    }

    @Test
    void leMenotteLEmporteSurLEtourdi() {
        assertEquals(Level.FREE, RestraintRules.levelOf(false, false));
        assertEquals(Level.STUNNED, RestraintRules.levelOf(false, true));
        assertEquals(Level.CUFFED, RestraintRules.levelOf(true, false));
        assertEquals(Level.CUFFED, RestraintRules.levelOf(true, true));
    }

    @Test
    void lesLenteursSontCellesDuCahier() {
        assertEquals(0.0, RestraintRules.slowness(Level.FREE));
        assertEquals(0.8, RestraintRules.slowness(Level.STUNNED));
        assertEquals(0.6, RestraintRules.slowness(Level.CUFFED));
    }

    @Test
    void laPoliceNAAucunGesteSurUnJoueurATerre() {
        assertTrue(RestraintRules.policeMayAct(false));
        assertFalse(RestraintRules.policeMayAct(true));
    }

    @Test
    void seulUnMenotteMisATerreEstLibere() {
        assertTrue(RestraintRules.releasesWhenDowned(Level.CUFFED, true));
        assertFalse(RestraintRules.releasesWhenDowned(Level.CUFFED, false), "debout : menottes gardées");
        assertFalse(RestraintRules.releasesWhenDowned(Level.STUNNED, true));
        assertFalse(RestraintRules.releasesWhenDowned(Level.FREE, true));
    }

    private static final double EPS = 1e-9;

    @Test
    void laChanceDeSeDebattreMonteAvecLeTempsConnecteEtPlafonne() {
        assertEquals(0.5, RestraintRules.strugglePercent(0L, 0.5, 0.5, 10.0), EPS, "0 min");
        assertEquals(5.5, RestraintRules.strugglePercent(10 * 60_000L, 0.5, 0.5, 10.0), EPS, "10 min");
        assertEquals(10.0, RestraintRules.strugglePercent(60 * 60_000L, 0.5, 0.5, 10.0), EPS, "60 min : plafond");
        assertEquals(0.5, RestraintRules.strugglePercent(-5L, 0.5, 0.5, 10.0), EPS, "jamais sous la base");
        // Les réglages par défaut du serveur (config non chargée en JUnit) donnent les mêmes valeurs.
        assertEquals(5.5, RestraintRules.strugglePercent(10 * 60_000L), EPS);
    }

    @Test
    void unTirageSousLaChanceOuvre() {
        assertTrue(RestraintRules.struggles(0.0, 0.5));
        assertTrue(RestraintRules.struggles(0.49, 0.5));
        assertFalse(RestraintRules.struggles(0.5, 0.5));
        assertFalse(RestraintRules.struggles(99.9, 10.0));
    }

    @Test
    void lesMenottesSOuvrentAuDelaiExactEnTempsConnecte() {
        assertFalse(RestraintRules.timedOut(30 * 60_000L - 1_000L, 30), "29:59");
        assertTrue(RestraintRules.timedOut(30 * 60_000L, 30), "30:00");
        assertTrue(RestraintRules.timedOut(31 * 60_000L, 30));
        assertFalse(RestraintRules.timedOut(0L, 30));
    }
}
