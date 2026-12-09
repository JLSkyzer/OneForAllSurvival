package dev.oneforallsurvival.medical.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.client.MarkerSpacing.Box;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarkerSpacingTest {

    private static boolean touche(Box a, Box b) {
        return Math.min(a.x + a.dx() + a.w, b.x + b.dx() + b.w) > Math.max(a.x + a.dx(), b.x + b.dx())
                && Math.min(a.y + a.dy() + a.h, b.y + b.dy() + b.h) > Math.max(a.y + a.dy(), b.y + b.dy());
    }

    @Test
    void deuxBoitesSepareesNeBougentPas() {
        List<Box> boxes = List.of(new Box(10, 10, 30, 30), new Box(100, 10, 30, 30));
        assertTrue(MarkerSpacing.separate(boxes, 0, 0, 320, 240));
        assertEquals(0, boxes.get(0).dx() + boxes.get(0).dy() + boxes.get(1).dx() + boxes.get(1).dy());
    }

    @Test
    void deuxBoitesEmpileesSEcartentSurLAxeLePlusCourt() {
        // Collées au bord gauche, à quelques pixels l'une de l'autre en hauteur : elles s'écartent en hauteur.
        List<Box> boxes = List.of(new Box(2, 100, 40, 30), new Box(2, 110, 40, 30));
        assertTrue(MarkerSpacing.separate(boxes, 2, 2, 318, 238));
        assertFalse(touche(boxes.get(0), boxes.get(1)));
        assertEquals(0, boxes.get(0).dx());
        assertEquals(0, boxes.get(1).dx());
    }

    @Test
    void huitReperesAuMemeBordTiennentSansSeChevaucherAUneInterfaceDe640Sur360() {
        List<Box> boxes = new ArrayList<>();
        for (int i = 0; i < MarkerSpacing.MAX_DRAWN; i++) {
            boxes.add(new Box(2, 100 + i, 60, 33));
        }
        assertTrue(MarkerSpacing.separate(boxes, 2, 2, 638, 298));
        for (int i = 0; i < boxes.size(); i++) {
            Box a = boxes.get(i);
            assertTrue(a.x + a.dx() >= 2 && a.x + a.dx() + a.w <= 638, "largeur de la boîte " + i);
            assertTrue(a.y + a.dy() >= 2 && a.y + a.dy() + a.h <= 298, "hauteur de la boîte " + i);
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(touche(a, boxes.get(j)), "boîtes " + i + " et " + j);
            }
        }
    }

    @Test
    void uneZoneTropPetiteDitQueToutNeTientPas() {
        List<Box> boxes = List.of(new Box(2, 2, 100, 100), new Box(2, 2, 100, 100));
        assertFalse(MarkerSpacing.separate(boxes, 0, 0, 100, 100));
    }
}
