package dev.oneforallsurvival.medical;

import static dev.oneforallsurvival.medical.WoundNature.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class NatureRulesTest {

    private static final Set<WoundNature> NONE = EnumSet.noneOf(WoundNature.class);

    @Test
    void unCoupDeJoueurAvecUneLameEstTranchant() {
        assertEquals(SLASHING, NatureRules.classify(NONE, true, true));
    }

    @Test
    void unCoupDeJoueurSansLameEstContondant() {
        assertEquals(BLUNT, NatureRules.classify(NONE, true, false));
    }

    @Test
    void unProjectileUneChuteUneBrulureUnChoc() {
        assertEquals(PROJECTILE, NatureRules.classify(EnumSet.of(PROJECTILE), false, false));
        assertEquals(FALL, NatureRules.classify(EnumSet.of(FALL), false, false));
        assertEquals(BURN, NatureRules.classify(EnumSet.of(BURN), false, false));
        assertEquals(ELECTRIC, NatureRules.classify(EnumSet.of(ELECTRIC), false, false));
    }

    @Test
    void lElectriciteEtLeProjectilePassentAvantLeCoupPorte() {
        assertEquals(ELECTRIC, NatureRules.classify(EnumSet.of(ELECTRIC), true, true));
        assertEquals(PROJECTILE, NatureRules.classify(EnumSet.of(PROJECTILE), true, true));
    }

    @Test
    void lesGroupesTranchantEtContondant() {
        assertEquals(SLASHING, NatureRules.classify(EnumSet.of(SLASHING), false, false));
        assertEquals(BLUNT, NatureRules.classify(EnumSet.of(BLUNT), false, false));
    }

    @Test
    void rienDeReconnuEstIndetermine() {
        assertEquals(UNKNOWN, NatureRules.classify(NONE, false, false));
        assertEquals(UNKNOWN, WoundNature.byName("n'importe quoi"));
        assertEquals(BURN, WoundNature.byName("BURN"));
    }
}
