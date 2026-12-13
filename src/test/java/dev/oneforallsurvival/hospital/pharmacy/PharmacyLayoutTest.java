package dev.oneforallsurvival.hospital.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.hospital.station.StationKind;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Les cases et la barre des quatre machines tiennent dans le menu sans se recouvrir. */
class PharmacyLayoutTest {

    private static boolean overlap(PharmacyLayout.Rect a, PharmacyLayout.Rect b) {
        return a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h();
    }

    @Test
    void lesCasesEtLaBarreTiennentSansSeRecouvrir() {
        for (StationKind kind : PharmacyService.KINDS) {
            List<PharmacyLayout.Rect> rects = new ArrayList<>();
            // Le cadre d'une case déborde d'un pixel autour de l'objet.
            PharmacyLayout.slots(kind).forEach(s -> rects.add(new PharmacyLayout.Rect(s.x() - 1, s.y() - 1, 18, 18)));
            rects.add(PharmacyLayout.bar(kind));
            for (int i = 0; i < rects.size(); i++) {
                PharmacyLayout.Rect a = rects.get(i);
                assertTrue(a.x() >= 6 && a.x() + a.w() <= PharmacyLayout.WIDTH - 6, kind + " dans la largeur : " + a);
                for (int j = i + 1; j < rects.size(); j++) {
                    assertFalse(overlap(a, rects.get(j)), kind + " : " + a + " recouvre " + rects.get(j));
                }
            }
        }
    }

    @Test
    void lesQuatreMachinesSontAuMedecinEtDemandentDuCourant() {
        for (StationKind kind : PharmacyService.KINDS) {
            assertTrue(kind.doctorOnly(), kind + " : au médecin seul");
            assertTrue(kind.needsPower(), kind + " : sous courant");
            assertTrue(kind.pharmacy(), kind + " : une machine de la pharmacie");
        }
    }

    @Test
    void chaqueMachineASesEntreesPuisSesSorties() {
        for (StationKind kind : PharmacyService.KINDS) {
            assertTrue(PharmacyLayout.slots(kind).size() == kind.slots(), kind + " : " + kind.slots() + " cases");
        }
    }

    @Test
    void lesCompositionsNeSeCoupentQuEntreDeuxIngredients() {
        // Largeur : un pixel par caractère. « Sel ×1 » reste d'un seul tenant, la virgule reste en fin de ligne.
        assertEquals(List.of("  Coquelicot ×3, Poudre d'os ×1,", "  Sel ×1"),
                PharmacyLayout.pack(List.of("Coquelicot ×3", "Poudre d'os ×1", "Sel ×1"), String::length, 36));
        assertEquals(List.of("  Sucre ×2, Sel ×1"),
                PharmacyLayout.pack(List.of("Sucre ×2", "Sel ×1"), String::length, 36));
        assertEquals(List.of(), PharmacyLayout.pack(List.of(), String::length, 36));
    }
}
