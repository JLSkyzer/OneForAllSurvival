package dev.oneforallsurvival.hospital.ward;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class BonusRulesTest {

    private static final BlockPos BED = new BlockPos(0, 64, 0);
    private static final BlockPos HEAD = new BlockPos(0, 64, 1);

    @Test
    void leRayonEstInclus() {
        assertTrue(BonusRules.monitorActive(BED, List.of(BED.east(2)), 2.0));
        assertFalse(BonusRules.monitorActive(BED, List.of(BED.east(3)), 2.0));
        assertFalse(BonusRules.monitorActive(BED, List.of(BED.east(2).south()), 2.0));
        assertTrue(BonusRules.monitorActive(BED, List.of(BED.east(2).south()), 2.3));
    }

    @Test
    void lAutreBoutDuLitCompteAussi() {
        assertFalse(BonusRules.monitorActive(BED, List.of(HEAD.south(2)), 2.0));
        assertTrue(BonusRules.monitorActive(List.of(BED, HEAD), List.of(HEAD.south(2)), 2.0));
    }

    @Test
    void sansMoniteurAucunBonus() {
        assertFalse(BonusRules.monitorActive(List.of(BED, HEAD), List.of(), 2.0));
    }
}
