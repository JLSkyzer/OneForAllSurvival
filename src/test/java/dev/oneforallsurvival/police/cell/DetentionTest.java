package dev.oneforallsurvival.police.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Sans monde (la dimension demande le jeu) : l'écriture et la relecture se voient dans {@code CelluleTempsGameTests}. */
class DetentionTest {

    private static Detention detention(long served) {
        return new Detention(UUID.fromString("00000000-0000-0000-0000-000000000007"), "Robin", 300_000L, served,
                null, new BlockPos(-4, 70, 12), List.of(new BlockPos(-3, 70, 12), new BlockPos(-3, 71, 12)), 42L);
    }

    @Test
    void elleEstPurgeeAuTempsDitPasAvant() {
        assertFalse(detention(299_999L).served());
        assertTrue(detention(300_000L).served());
        assertEquals(1L, detention(299_999L).remainingMillis());
        assertEquals(0L, detention(400_000L).remainingMillis());
    }

    @Test
    void sonTexteNeNommePersonne() {
        assertFalse(detention(0L).toString().contains("Robin"));
        assertFalse(detention(0L).toString().contains("00000000-"));
    }
}
