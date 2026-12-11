package dev.oneforallsurvival.townhall.desk;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.economy.town.TreasuryLedger;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * « Derniers mouvements » de l'onglet Trésor nomme chaque genre qu'il montre ({@link TownDeskViews#MONEY}). Sans sa
 * clé, une contravention payée s'y lisait « gui.oneforallsurvival.desk.kind.fine ».
 */
class TownDeskMoveKindsTest {

    private static JsonObject lang(String fichier) throws IOException {
        String racine = System.getProperty("oneforallsurvival.mainResources");
        return JsonParser.parseString(Files.readString(Paths.get(racine).resolve(
                "assets/oneforallsurvival/lang/" + fichier), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test
    void chaqueMouvementMontreAUnNom() throws IOException {
        for (String fichier : new String[] {"fr_fr.json", "en_us.json"}) {
            JsonObject textes = lang(fichier);
            for (TreasuryLedger.Kind kind : TownDeskViews.MONEY) {
                String cle = "gui.oneforallsurvival.desk.kind." + kind.name().toLowerCase(Locale.ROOT);
                assertTrue(textes.has(cle), fichier + " : clé absente " + cle);
            }
        }
    }
}
