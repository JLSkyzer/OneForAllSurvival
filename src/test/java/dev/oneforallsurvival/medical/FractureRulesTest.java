package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FractureRulesTest {

    private static final FractureRules.Thresholds T = new FractureRules.Thresholds(3f, 4f, 4f, 0.35, 0.3);

    private static Optional<FractureRules.Fracture> coup(EnumPlayerPart part, float points,
            FractureRules.DamageKind kind) {
        return FractureRules.classify(part, points, kind, 0.99, 0.99, T);
    }

    @Test
    void lesSeuilsDeChuteEtDeCoupSontTenusAuxBornes() {
        var simple = Optional.of(new FractureRules.Fracture(false, false));
        assertEquals(simple, coup(EnumPlayerPart.LEFT_FOOT, 3f, FractureRules.DamageKind.FALL));
        assertEquals(Optional.empty(), coup(EnumPlayerPart.LEFT_FOOT, 2.99f, FractureRules.DamageKind.FALL));
        assertEquals(simple, coup(EnumPlayerPart.RIGHT_ARM, 4f, FractureRules.DamageKind.HIT));
        assertEquals(Optional.empty(), coup(EnumPlayerPart.RIGHT_ARM, 3.99f, FractureRules.DamageKind.HIT));
        assertEquals(Optional.empty(), coup(EnumPlayerPart.RIGHT_LEG, 3f, FractureRules.DamageKind.HIT));
    }

    @Test
    void laTeteEtLeTorseNeSeCassentPasEtUneChuteNeCasseAucunBras() {
        for (FractureRules.DamageKind kind : FractureRules.DamageKind.values()) {
            assertEquals(Optional.empty(), coup(EnumPlayerPart.HEAD, 20f, kind));
            assertEquals(Optional.empty(), coup(EnumPlayerPart.BODY, 20f, kind));
        }
        assertEquals(Optional.empty(), coup(EnumPlayerPart.LEFT_ARM, 4f, FractureRules.DamageKind.FALL));
        assertEquals(Optional.empty(), coup(EnumPlayerPart.RIGHT_ARM, 4f, FractureRules.DamageKind.FALL));
    }

    @Test
    void lOuverteEtLaCacheeSeTirentAuxBornesEtNeSeCumulentPas() {
        var part = EnumPlayerPart.LEFT_LEG;
        var hit = FractureRules.DamageKind.HIT;
        assertEquals(new FractureRules.Fracture(true, false),
                FractureRules.classify(part, 4f, hit, 0.349, 0.0, T).orElseThrow(), "ouverte : jamais cachée");
        assertEquals(new FractureRules.Fracture(false, true),
                FractureRules.classify(part, 4f, hit, 0.35, 0.299, T).orElseThrow());
        assertEquals(new FractureRules.Fracture(false, false),
                FractureRules.classify(part, 4f, hit, 0.35, 0.3, T).orElseThrow());
        assertEquals(new FractureRules.Fracture(false, false), FractureRules.classify(part, 3.5f,
                FractureRules.DamageKind.FALL, 0.0, 0.99, T).orElseThrow(), "sous le seuil des ouvertes");
        assertThrows(IllegalArgumentException.class,
                () -> FractureRules.classify(part, Float.NaN, hit, 0, 0, T));
    }

    @Test
    void lAttelleOteSaPart() {
        assertEquals(1.0, FractureRules.malus(false, 0.5));
        assertEquals(0.5, FractureRules.malus(true, 0.5));
        assertEquals(0.0, FractureRules.malus(true, 1.0));
        assertThrows(IllegalArgumentException.class, () -> FractureRules.malus(true, 1.1));
        assertThrows(IllegalArgumentException.class, () -> FractureRules.malus(true, Double.NaN));
    }

    @Test
    void laGeneCumuleeNePassePasLePlancher() {
        assertArrayEquals(new float[] {-0.3f, -0.3f}, FractureRules.capped(new float[] {-0.3f, -0.3f}, -0.6f), 1e-5f,
                "deux membres : 0,49, au-dessus du plancher");
        float[] quatre = FractureRules.capped(new float[] {-0.3f, -0.3f, -0.3f, -0.3f}, -0.6f);
        float produit = 1f;
        for (float a : quatre) {
            produit *= 1f + a;
        }
        assertEquals(0.4f, produit, 1e-5f, "quatre membres : rogné à 40 %");
        assertEquals(0f, quatre[3], 1e-5f);
        assertThrows(IllegalArgumentException.class, () -> FractureRules.capped(new float[0], 0.1f));
    }
}
