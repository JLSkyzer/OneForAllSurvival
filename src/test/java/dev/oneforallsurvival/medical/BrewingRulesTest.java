package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class BrewingRulesTest {

    private static final UUID MEDECIN = new UUID(0, 1);
    private static final UUID CITOYEN = new UUID(0, 2);
    private static final Predicate<UUID> EST_MEDECIN = MEDECIN::equals;

    @Test
    void unResultatReserveNeSortQuePourUnMedecin() {
        assertTrue(BrewingRules.mayBrew(MEDECIN, true, EST_MEDECIN));
        assertFalse(BrewingRules.mayBrew(CITOYEN, true, EST_MEDECIN));
        assertFalse(BrewingRules.mayBrew(null, true, EST_MEDECIN), "un support jamais ouvert");
    }

    @Test
    void unResultatLibreSortPourToutLeMonde() {
        assertTrue(BrewingRules.mayBrew(CITOYEN, false, EST_MEDECIN));
        assertTrue(BrewingRules.mayBrew(null, false, EST_MEDECIN));
    }
}
