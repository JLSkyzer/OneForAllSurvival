package dev.oneforallsurvival.economy.town;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.junit.jupiter.api.Test;

/**
 * Le refus de pose et le refus de casse des blocs de la ville disent la même règle : l'ingénieur n'agit qu'avec l'outil
 * de maintenance ({@link TownBlockRules#engineerMayMove}). Le refus de casse ne le disait pas.
 */
class TownBlockDeniedMessagesTest {

    private static JsonObject lang(String fichier) throws IOException {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        return JsonParser.parseString(Files.readString(Paths.get(racine).resolve(
                "assets/oneforallsurvival/lang/" + fichier), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void leRefusDeCasseDitQueLIngenieurABesoinDeSonOutil() throws IOException {
        for (String bloc : new String[] {"town_board", "treasury"}) {
            String cle = "message.oneforallsurvival." + bloc + ".break_denied";
            String fr = lang("fr_fr.json").get(cle).getAsString();
            assertTrue(fr.contains("outil de maintenance"), cle + " (fr) : " + fr);
            String en = lang("en_us.json").get(cle).getAsString();
            assertTrue(en.contains("maintenance tool"), cle + " (en) : " + en);
        }
    }
}
