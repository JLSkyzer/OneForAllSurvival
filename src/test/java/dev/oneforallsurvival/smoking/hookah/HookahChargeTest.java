package dev.oneforallsurvival.smoking.hookah;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HookahChargeTest {

    @Test
    void leTabacPuisLeCharbonDonnentTrenteBouffees() {
        HookahKind k = HookahKind.SINGLE;
        HookahCharge c = HookahCharge.EMPTY;
        assertTrue(c.wantsTobacco(k));
        assertFalse(c.wantsCharcoal(k));
        assertEquals(c, c.addCharcoal(k), "pas de charbon avant le tabac");
        c = c.addTobacco(k);
        assertFalse(c.lit());
        c = c.addCharcoal(k);
        assertEquals(30, c.puffs());
        assertTrue(c.returnable(k));
        c = c.smoke();
        assertFalse(c.returnable(k), "entamée");
        for (int i = 0; i < 29; i++) {
            assertTrue(c.lit());
            c = c.smoke();
        }
        assertEquals(HookahCharge.EMPTY, c);
        assertEquals(HookahCharge.EMPTY, c.smoke());
    }

    @Test
    void lesChichasADeuxEtQuatreTuyauxPrennentDeuxTabacs() {
        for (HookahKind k : new HookahKind[] {HookahKind.DOUBLE, HookahKind.GRAND}) {
            HookahCharge c = HookahCharge.EMPTY.addTobacco(k);
            assertEquals(c, c.addCharcoal(k), k + " : il manque un tabac");
            c = c.addTobacco(k).addCharcoal(k);
            assertEquals(k == HookahKind.DOUBLE ? 60 : 100, c.puffs());
        }
    }

    @Test
    void unContenuHorsBornesEstRamene() {
        assertEquals(new HookahCharge(1, true, 30), HookahCharge.read(HookahKind.SINGLE, 5, true, 999));
        assertEquals(HookahCharge.EMPTY, HookahCharge.read(HookahKind.SINGLE, 1, true, 0));
        assertEquals(new HookahCharge(1, false, 0), HookahCharge.read(HookahKind.GRAND, 1, true, 50));
        assertEquals(HookahCharge.EMPTY, HookahCharge.read(HookahKind.GRAND, -3, false, -1));
    }

    @Test
    void lesPrisesTournentAvecLeBloc() {
        assertEquals(0.33D, HookahKind.SINGLE.outlet(0, 0).z, 1.0e-9);
        assertEquals(0.67D, HookahKind.SINGLE.outlet(0, 1).x, 1.0e-9);
        assertEquals(0.67D, HookahKind.DOUBLE.outlet(1, 0).z, 1.0e-9);
        assertEquals(0.33D, HookahKind.GRAND.outlet(3, 0).x, 1.0e-9);
        assertEquals(0.80D, HookahKind.GRAND.outlet(2, 0).y, 1.0e-9);
    }
}
