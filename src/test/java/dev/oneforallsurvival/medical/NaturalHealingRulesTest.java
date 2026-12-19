package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.InfectionRules.Stage;
import dev.oneforallsurvival.medical.NaturalHealingRules.BleedTimes;
import dev.oneforallsurvival.medical.NaturalHealingRules.InfectionTimes;
import dev.oneforallsurvival.medical.NaturalHealingRules.SleepEffect;
import org.junit.jupiter.api.Test;

/** La guérison naturelle (demande de Killian du 19/12) : saignement léger, infection locale, sommeil. Règles pures. */
class NaturalHealingRulesTest {

    @Test
    void unSaignementLegerSArreteApresSonDelaiEtPasAvant() {
        assertFalse(NaturalHealingRules.lightBleedStops(0, 150));
        assertFalse(NaturalHealingRules.lightBleedStops(150 * 20 - 1, 150), "une seconde de moins : il coule encore");
        assertTrue(NaturalHealingRules.lightBleedStops(150 * 20, 150));
        assertTrue(NaturalHealingRules.lightBleedStops(150 * 20 + 7, 150));
    }

    @Test
    void zeroDesactiveChaqueArretNaturel() {
        assertFalse(NaturalHealingRules.lightBleedStops(1_000_000, 0));
        assertEquals(SleepEffect.NONE, NaturalHealingRules.sleepOnInfection(Stage.LOCAL, false));
        assertFalse(NaturalHealingRules.infectionFades(Stage.LOCAL, 1_000_000, false, new InfectionTimes(0, 0, 0)));
        assertFalse(NaturalHealingRules.infectionFades(Stage.SEVERE, 1_000_000, false, new InfectionTimes(0, 0, 0)));
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, true, false, 1_000_000, 1_000_000,
                new BleedTimes(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.lightBleedStops(1, -1));
    }

    @Test
    void lesSaignementsImportantsNeS_arretentPasSeulsSansUnSoin() {
        BleedTimes t = new BleedTimes(150, 10, 15);
        long long_ = 10_000_000L;
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_SEVERE, false, false, long_, long_, t),
                "grave sans garrot : jamais seul");
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, false, false, long_, long_, t),
                "interne non ralenti : jamais seul");
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, true, false, 10 * 1200L - 1, 0, t));
        assertTrue(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, true, false, 10 * 1200L, 0, t),
                "interne ralenti par un premier secours : s'arrête après 10 min");
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_SEVERE, false, true, 0, 15 * 1200L - 1, t));
        assertTrue(NaturalHealingRules.bleedStops(WoundKind.BLEED_SEVERE, false, true, 0, 15 * 1200L, t),
                "grave sous garrot : cesse après 15 min");
    }

    @Test
    void uneNuitChasseLInfectionLocaleEtFaitRetomberLesAutres() {
        assertEquals(SleepEffect.CURE, NaturalHealingRules.sleepOnInfection(Stage.LOCAL, true));
        assertEquals(SleepEffect.EASE, NaturalHealingRules.sleepOnInfection(Stage.FEVER, true));
        assertEquals(SleepEffect.EASE, NaturalHealingRules.sleepOnInfection(Stage.SEVERE, true),
                "même l'infection grave recule d'un stade : plus aucun passage obligé chez le médecin");
        assertEquals(Stage.FEVER, NaturalHealingRules.eased(Stage.SEVERE));
        assertEquals(Stage.LOCAL, NaturalHealingRules.eased(Stage.FEVER));
    }

    @Test
    void leTempsGuerritUneInfectionPropreEtLaGraveTresLentement() {
        InfectionTimes t = new InfectionTimes(10, 15, 30);
        assertTrue(NaturalHealingRules.infectionFades(Stage.LOCAL, 10 * 1200L, false, t));
        assertFalse(NaturalHealingRules.infectionFades(Stage.LOCAL, 10 * 1200L - 1, false, t), "pas avant le délai");
        assertFalse(NaturalHealingRules.infectionFades(Stage.LOCAL, 10 * 1200L, true, t), "plaie encore ouverte");
        assertTrue(NaturalHealingRules.infectionFades(Stage.FEVER, 15 * 1200L, false, t));
        assertFalse(NaturalHealingRules.infectionFades(Stage.FEVER, 15 * 1200L, true, t));
        assertFalse(NaturalHealingRules.infectionFades(Stage.SEVERE, 30 * 1200L - 1, false, t));
        assertTrue(NaturalHealingRules.infectionFades(Stage.SEVERE, 30 * 1200L, true, t),
                "l'infection grave finit par passer, plaie ouverte ou non");
    }

    @Test
    void laRegenerationEstLenteEveilleeEtPlusRapideAuLit() {
        assertEquals(900, NaturalHealingRules.regenInterval(45, false, 3));
        assertEquals(300, NaturalHealingRules.regenInterval(45, true, 3));
        assertEquals(-1, NaturalHealingRules.regenInterval(0, true, 3), "0 : coupée");
        assertTrue(NaturalHealingRules.mayRegenerate(400, 20, 18, 6));
        assertFalse(NaturalHealingRules.mayRegenerate(399, 20, 18, 6), "un coup récent suspend la régénération");
        assertFalse(NaturalHealingRules.mayRegenerate(4000, 20, 5, 6), "le ventre vide aussi");
        assertEquals(3f, NaturalHealingRules.regenerated(2.5f, 4, 0.5f), 1e-6f);
        assertEquals(4f, NaturalHealingRules.regenerated(3.9f, 4, 0.5f), 1e-6f, "jamais au-dessus du maximum");
    }
}
