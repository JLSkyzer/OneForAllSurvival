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
}
