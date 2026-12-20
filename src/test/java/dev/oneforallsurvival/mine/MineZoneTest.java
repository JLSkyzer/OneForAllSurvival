package dev.oneforallsurvival.mine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MineZoneTest {

    private final MineZone zone = MineZone.ofSize(1000);

    @Test
    void thePlayableAreaIsTheThousandBlockSquareAroundTheArrival() {
        assertEquals(500, zone.half());
        assertTrue(zone.contains(0, 0));
        assertTrue(zone.contains(-500, 500));
        assertFalse(zone.contains(500.01, 0));
        assertFalse(zone.contains(0, -500.5));
    }

    @Test
    void aPlayerBeyondTheWallIsBroughtBackInside() {
        assertEquals(499.5, zone.clampX(900), 1e-9);
        assertEquals(-499.5, zone.clampZ(-7000), 1e-9);
        assertEquals(12.25, zone.clampX(12.25), 1e-9);
        assertTrue(zone.contains(zone.clampX(5000), zone.clampZ(-5000)));
    }

    @Test
    void chunksOutsideTheAreaAreSkippedAndTheEdgeChunkIsKept() {
        assertTrue(zone.intersectsChunk(0, 0));
        assertTrue(zone.intersectsChunk(31, 0));   // blocs 496 à 511 : touche la zone
        assertFalse(zone.intersectsChunk(32, 0));  // blocs 512 et plus
        assertTrue(zone.intersectsChunk(-32, -32)); // blocs -512 à -497 : touche -500
        assertFalse(zone.intersectsChunk(-33, 0));
        assertFalse(zone.intersectsChunk(0, 40));
    }

    @Test
    void theSizeIsConfigurable() {
        assertEquals(250, MineZone.ofSize(500).half());
        assertFalse(MineZone.ofSize(500).contains(300, 0));
    }

    @Test
    void oceansRiversAndBeachesBecomeLandAndLandIsLeftAlone() {
        assertEquals("plains", MineBiomes.replacement("deep_ocean", true));
        assertEquals("plains", MineBiomes.replacement("river", true));
        assertEquals("plains", MineBiomes.replacement("beach", true));
        assertEquals("snowy_plains", MineBiomes.replacement("frozen_ocean", true));
        assertEquals("snowy_plains", MineBiomes.replacement("frozen_river", true));
        assertEquals("taiga", MineBiomes.replacement("deep_cold_ocean", true));
        assertEquals("plains", MineBiomes.replacement("some_mod_sea", true));
        assertNull(MineBiomes.replacement("plains", false));
        assertNull(MineBiomes.replacement("dripstone_caves", false));
        assertNull(MineBiomes.replacement("deep_dark", false));
        assertNull(MineBiomes.replacement("swamp", false));
    }
}
