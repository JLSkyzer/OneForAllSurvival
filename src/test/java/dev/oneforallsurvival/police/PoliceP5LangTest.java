package dev.oneforallsurvival.police;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Lot P5 : le sifflet, l'alerte avec repère, le transmetteur d'alarme et l'enregistreur de passage existent dans les deux
 * langues, avec les mêmes arguments de format (un texte anglais ne doit pas perdre un « %s » du français).
 */
class PoliceP5LangTest {

    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?[sd]");

    private static JsonObject lang(String fichier) throws IOException {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        return JsonParser.parseString(Files.readString(Paths.get(racine).resolve(
                "assets/oneforallsurvival/lang/" + fichier), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static boolean duLot(String cle) {
        return cle.contains(".whistle") || cle.contains(".alarm") || cle.contains(".alert.") || cle.contains(".recorder")
                || cle.contains("passage_recorder") || cle.contains("alarm_transmitter");
    }

    private static int arguments(String texte) {
        Matcher m = ARGUMENT.matcher(texte);
        TreeSet<String> vus = new TreeSet<>();
        int sansIndice = 0;
        while (m.find()) {
            if (m.group(1) == null) {
                sansIndice++;
            } else {
                vus.add(m.group(1));
            }
        }
        return sansIndice + vus.size();
    }

    @Test
    void chaqueCleDuLotEstDansLesDeuxLanguesAvecLesMemesArguments() throws IOException {
        JsonObject fr = lang("fr_fr.json");
        JsonObject en = lang("en_us.json");
        int comptees = 0;
        for (String cle : fr.keySet()) {
            if (!duLot(cle)) {
                continue;
            }
            comptees++;
            assertTrue(en.has(cle), "clé absente en anglais : " + cle);
            assertEquals(arguments(fr.get(cle).getAsString()), arguments(en.get(cle).getAsString()),
                    "arguments différents : " + cle);
            assertFalse(en.get(cle).getAsString().isBlank(), "texte anglais vide : " + cle);
        }
        assertTrue(comptees >= 30, "les clés du lot P5 ont disparu : " + comptees);
    }
}
