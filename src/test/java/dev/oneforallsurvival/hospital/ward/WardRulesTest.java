package dev.oneforallsurvival.hospital.ward;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class WardRulesTest {

    @Test
    void lesBonusSAdditionnentJusquAuPlafond() {
        assertEquals(1.0, WardRules.rate(false, false, 1.0), 1e-9);
        assertEquals(2.0, WardRules.rate(true, false, 1.0), 1e-9);
        assertEquals(1.5, WardRules.rate(false, true, 1.0), 1e-9);
        assertEquals(3.0, WardRules.rate(true, true, 1.0), 1e-9);
        assertEquals(1.0, WardRules.rate(true, true, 0.5, 4.0, 4.0, 2.0), 1e-9, "plafond : deux fois la base");
    }

    @Test
    void leSoinNeDepasseJamaisLeMaximumEtNeBaisseJamais() {
        float[] out = WardRules.heal(new float[] {0f, 3.5f, 4f, 9f}, new int[] {4, 4, 4, 4}, 1.0);
        assertArrayEquals(new float[] {1f, 4f, 4f, 9f}, out, 1e-6f);
        assertArrayEquals(new float[] {2f}, WardRules.heal(new float[] {2f}, new int[] {4}, 0.0), 1e-6f);
    }

    @Test
    void unNombreAbsurdeEstRefuse() {
        assertThrows(IllegalArgumentException.class,
                () -> WardRules.heal(new float[] {1f}, new int[] {4}, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> WardRules.heal(new float[] {1f}, new int[] {4}, -1.0));
        assertThrows(IllegalArgumentException.class,
                () -> WardRules.heal(new float[] {Float.NaN}, new int[] {4}, 1.0));
        assertThrows(IllegalArgumentException.class, () -> WardRules.heal(new float[] {1f, 1f}, new int[] {4}, 1.0));
    }

    @Test
    void leSommeilNeGardeQuUnePartDuSoin() {
        assertEquals(2.5f, WardRules.afterSleep(2f, 3f, 0.5), 1e-6f);
        assertEquals(2f, WardRules.afterSleep(2f, 3f, 0.0), 1e-6f);
        assertEquals(3f, WardRules.afterSleep(2f, 3f, 1.0), 1e-6f);
        assertEquals(1f, WardRules.afterSleep(2f, 1f, 0.5), 1e-6f, "une blessure pendant le réveil reste");
    }

    /** Revue M6 : le message du lit remplace aussitôt « Vous êtes allongé » ; il doit dire comment se relever. */
    @Test
    void leMessageDuReposDitCommentSeRelever() throws Exception {
        for (String[] langue : new String[][] {{"fr_fr", "Accroupissez-vous"}, {"en_us", "Sneak"}}) {
            try (var flux = WardRulesTest.class.getResourceAsStream(
                    "/assets/oneforallsurvival/lang/" + langue[0] + ".json")) {
                var textes = com.google.gson.JsonParser.parseString(
                        new String(flux.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                String repos = textes.get("message.oneforallsurvival.bed.rest").getAsString();
                org.junit.jupiter.api.Assertions.assertTrue(repos.contains(langue[1]), langue[0] + " : " + repos);
            }
        }
    }
}
