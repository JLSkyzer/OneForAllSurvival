package dev.oneforallsurvival.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** À la paillasse, aucun texte de refus, de retour ou d'infobulle ne parle d'établi. */
class BenchRefusalTest {

    private static JsonObject langue(String nom) throws IOException {
        try (InputStream in = BenchRefusalTest.class
                .getResourceAsStream("/assets/oneforallsurvival/lang/" + nom + ".json")) {
            assertNotNull(in, nom);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void lIngenieurGardeSesCles() {
        String debut = "message.oneforallsurvival.bench.refused.";
        assertEquals(debut + "too_far", OrderResult.TOO_FAR.refusalKey(BenchKind.ENGINEER));
        assertEquals(debut + "queue_full", OrderResult.QUEUE_FULL.refusalKey(BenchKind.ENGINEER));
        assertEquals(debut + "unknown_recipe", OrderResult.UNKNOWN_RECIPE.refusalKey(BenchKind.ENGINEER));
        assertEquals(debut + "wrong_role.engineer", OrderResult.WRONG_ROLE.refusalKey(BenchKind.ENGINEER));
        assertEquals(debut + "wrong_role.doctor", OrderResult.WRONG_ROLE.refusalKey(BenchKind.DOCTOR));
        assertEquals(debut + "too_far.doctor", OrderResult.TOO_FAR.refusalKey(BenchKind.DOCTOR));
        assertEquals(debut + "bad_count", OrderResult.BAD_COUNT.refusalKey(BenchKind.DOCTOR));
    }

    @Test
    void chaqueRefusDeLaPaillasseExisteEtNeParlePasDEtabli() throws IOException {
        for (String nom : List.of("fr_fr", "en_us")) {
            JsonObject langue = langue(nom);
            for (OrderResult refus : OrderResult.values()) {
                if (refus == OrderResult.OK) {
                    continue;
                }
                sansEtabli(langue, nom, refus.refusalKey(BenchKind.DOCTOR));
            }
            sansEtabli(langue, nom, "gui.oneforallsurvival.bench.stock.title.doctor");
            sansEtabli(langue, nom, "gui.oneforallsurvival.bench.stock.back.tooltip.doctor");
            sansEtabli(langue, nom, "block.oneforallsurvival.doctor_bench");
            sansEtabli(langue, nom, "block.oneforallsurvival.doctor_bench.tooltip");
        }
    }

    private static void sansEtabli(JsonObject langue, String nom, String cle) {
        assertNotNull(langue.get(cle), nom + " : clé absente " + cle);
        String texte = langue.get(cle).getAsString().toLowerCase(Locale.ROOT);
        assertFalse(texte.contains("établi") || texte.contains("workbench"), nom + " " + cle + " : " + texte);
    }
}
