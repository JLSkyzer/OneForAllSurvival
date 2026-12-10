package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BleedingRulesTest {

    private static final BleedingRules.Thresholds T = new BleedingRules.Thresholds(3f, 4f, 4f);
    private static final BleedingRules.Intervals I = new BleedingRules.Intervals(8, 4, 6, 3);

    private static Optional<WoundKind> hit(EnumPlayerPart part, float removed) {
        return BleedingRules.classify(part, removed, true, T);
    }

    @Test
    void unMembreSaigneAuxSeuils() {
        for (EnumPlayerPart part : new EnumPlayerPart[] {EnumPlayerPart.LEFT_ARM, EnumPlayerPart.RIGHT_LEG,
                EnumPlayerPart.LEFT_FOOT, EnumPlayerPart.RIGHT_FOOT}) {
            assertEquals(Optional.empty(), hit(part, 2.9f));
            assertEquals(Optional.of(WoundKind.BLEED_LIGHT), hit(part, 3f));
            assertEquals(Optional.of(WoundKind.BLEED_LIGHT), hit(part, 3.9f));
            assertEquals(Optional.of(WoundKind.BLEED_SEVERE), hit(part, 4f));
        }
    }

    @Test
    void laTeteSeulementLegerLeTorsePeutEtreInterne() {
        assertEquals(Optional.of(WoundKind.BLEED_LIGHT), hit(EnumPlayerPart.HEAD, 4f));
        assertEquals(Optional.of(WoundKind.BLEED_LIGHT), hit(EnumPlayerPart.BODY, 3.9f));
        assertEquals(Optional.of(WoundKind.BLEED_INTERNAL), hit(EnumPlayerPart.BODY, 4f));
        assertEquals(Optional.empty(), hit(EnumPlayerPart.BODY, 2.9f));
    }

    @Test
    void uneCauseNonListeeNeFaitPasSaigner() {
        assertEquals(Optional.empty(), BleedingRules.classify(EnumPlayerPart.LEFT_ARM, 20f, false, T));
    }

    @Test
    void desPointsInvalidesSontRefuses() {
        assertThrows(IllegalArgumentException.class, () -> hit(EnumPlayerPart.LEFT_ARM, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> hit(EnumPlayerPart.LEFT_ARM, Float.POSITIVE_INFINITY));
    }

    @Test
    void unPlusFortRemplaceUnPlusFaibleJamaisLInverse() {
        assertTrue(BleedingRules.replaces(WoundKind.BLEED_SEVERE, WoundKind.BLEED_LIGHT, false));
        assertTrue(BleedingRules.replaces(WoundKind.BLEED_INTERNAL, WoundKind.BLEED_LIGHT, false));
        assertFalse(BleedingRules.replaces(WoundKind.BLEED_LIGHT, WoundKind.BLEED_SEVERE, false));
        assertFalse(BleedingRules.replaces(WoundKind.BLEED_LIGHT, WoundKind.BLEED_LIGHT, false));
        assertFalse(BleedingRules.replaces(WoundKind.BLEED_SEVERE, WoundKind.BLEED_SEVERE, false));
        assertFalse(BleedingRules.replaces(WoundKind.BLEED_SEVERE, WoundKind.BLEED_LIGHT, true));
    }

    @Test
    void laPartieLaPlusToucheeEstSeule() {
        assertEquals(2, BleedingRules.mostHit(new float[] {1f, 3f, 4f, 0f}, 0.99));
        assertEquals(1, BleedingRules.mostHit(new float[] {1f, 3f, 3f, 0f}, 0.0));
        assertEquals(2, BleedingRules.mostHit(new float[] {1f, 3f, 3f, 0f}, 0.99));
        assertEquals(-1, BleedingRules.mostHit(new float[] {0f, 0f}, 0.5));
    }

    @Test
    void lesIntervalles() {
        assertEquals(160, BleedingRules.intervalTicks(WoundKind.BLEED_LIGHT, false, I));
        assertEquals(80, BleedingRules.intervalTicks(WoundKind.BLEED_SEVERE, true, I));
        assertEquals(120, BleedingRules.intervalTicks(WoundKind.BLEED_INTERNAL, false, I));
        assertEquals(360, BleedingRules.intervalTicks(WoundKind.BLEED_INTERNAL, true, I));
        assertThrows(IllegalArgumentException.class,
                () -> BleedingRules.intervalTicks(WoundKind.FRACTURE, false, I));
    }

    /** Parties dans l'ordre de First Aid ; plancher 6,8 points, tête et torse à 1. */
    private static float[] corps(float head, float body, float limb) {
        float[] c = new float[EnumPlayerPart.VALUES.length];
        java.util.Arrays.fill(c, limb);
        c[FirstAidBody.index(EnumPlayerPart.HEAD)] = head;
        c[FirstAidBody.index(EnumPlayerPart.BODY)] = body;
        return c;
    }

    private static int[] maximums() {
        int[] max = new int[EnumPlayerPart.VALUES.length];
        java.util.Arrays.fill(max, 4);
        max[FirstAidBody.index(EnumPlayerPart.BODY)] = 6;
        return max;
    }

    private static float loss(float[] current, EnumPlayerPart part) {
        return BleedingRules.loss(current, maximums(), FirstAidBody.index(part), 6.8f, 1f, 0.5f);
    }

    @Test
    void laPerteSArreteAuPlancher() {
        float[] plein = corps(4f, 6f, 4f);
        assertEquals(0.5f, loss(plein, EnumPlayerPart.LEFT_ARM), 1e-4f);
        assertEquals(0.5f, loss(plein, EnumPlayerPart.HEAD), 1e-4f);
        assertEquals(0.2f, loss(corps(1.2f, 6f, 4f), EnumPlayerPart.HEAD), 1e-4f, "la tête garde 1");
        assertEquals(0f, loss(corps(4f, 1f, 4f), EnumPlayerPart.BODY), "le torse garde 1");
        float[] membreVide = corps(4f, 6f, 4f);
        membreVide[FirstAidBody.index(EnumPlayerPart.LEFT_ARM)] = 0.3f;
        assertEquals(0.3f, loss(membreVide, EnumPlayerPart.LEFT_ARM), 1e-4f, "rien ne déborde");
        assertEquals(0f, loss(corps(1f, 2f, 0.6f), EnumPlayerPart.LEFT_ARM), "somme 6,6 sous le plancher");
        assertEquals(0.1f, loss(corps(1.1f, 2.2f, 0.6f), EnumPlayerPart.LEFT_ARM), 1e-4f, "somme 6,9");
        assertTrue(BleedingRules.shouldHurt(plein, maximums(), FirstAidBody.index(EnumPlayerPart.LEFT_ARM), 6.8f, 1f));
        assertFalse(BleedingRules.shouldHurt(corps(1f, 2f, 0.6f), maximums(),
                FirstAidBody.index(EnumPlayerPart.LEFT_ARM), 6.8f, 1f));
    }
}
