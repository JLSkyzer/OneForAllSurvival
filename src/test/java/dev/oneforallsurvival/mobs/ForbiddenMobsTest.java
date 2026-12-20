package dev.oneforallsurvival.mobs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ForbiddenMobsTest {

    @Test
    void listeParDefautInterditPhantomEtVampbiter() {
        Set<String> s = ForbiddenMobs.parse(ForbiddenMobs.DEFAULTS);
        assertTrue(ForbiddenMobs.isForbidden(s, "minecraft:phantom"));
        assertTrue(ForbiddenMobs.isForbidden(s, "enemyexpansion:vampbiter"));
        assertFalse(ForbiddenMobs.isForbidden(s, "minecraft:bat"));
        assertFalse(ForbiddenMobs.isForbidden(s, "minecraft:zombie"));
    }

    @Test
    void idInconnuOuModAbsentNeFaitRienEtNeLevePasDErreur() {
        Set<String> s = ForbiddenMobs.parse(List.of("modabsent:truc", "  ", "Phantom"));
        assertTrue(ForbiddenMobs.isForbidden(s, "modabsent:truc"));
        assertTrue(ForbiddenMobs.isForbidden(s, "minecraft:phantom"));
        assertFalse(ForbiddenMobs.isForbidden(s, "autre:inconnu"));
        assertFalse(ForbiddenMobs.isForbidden(s, null));
    }

    @Test
    void listeVideNInterditRien() {
        assertFalse(ForbiddenMobs.isForbidden(ForbiddenMobs.parse(List.of()), "minecraft:phantom"));
        assertFalse(ForbiddenMobs.isForbidden(ForbiddenMobs.parse(null), "minecraft:phantom"));
    }
}
