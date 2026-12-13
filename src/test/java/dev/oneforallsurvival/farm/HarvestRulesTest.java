package dev.oneforallsurvival.farm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HarvestRulesTest {

    private static Set<String> cases(int radius) {
        Set<String> s = new HashSet<>();
        for (int[] d : HarvestRules.square(radius)) {
            s.add(d[0] + "," + d[1]);
        }
        return s;
    }

    @Test
    void laFaucilleCouvreTroisSurTroisEtLaFauxCinqSurCinq() {
        assertEquals(9, HarvestRules.square(1).size());
        assertEquals(9, cases(1).size());
        assertEquals(25, HarvestRules.square(2).size());
        assertEquals(25, cases(2).size());
    }

    @Test
    void laCaseViseeEstRecolteeLaPremiere() {
        List<int[]> cases = HarvestRules.square(2);
        assertEquals(0, cases.get(0)[0]);
        assertEquals(0, cases.get(0)[1]);
    }

    @Test
    void leBuissonRevientEnFeuillesLesAutresAuDebut() {
        assertEquals(1, HarvestRules.perennialAge(true, 0));
        assertEquals(0, HarvestRules.perennialAge(false, 0));
    }
}
