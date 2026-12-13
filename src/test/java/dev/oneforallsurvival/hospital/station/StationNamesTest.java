package dev.oneforallsurvival.hospital.station;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Hospitals n'a que l'anglais : les blocs devenus des appareils portent un nom français (titre d'écran, infobulle). */
class StationNamesTest {

    private static JsonObject read(String path) throws IOException {
        String text = Files.readString(Path.of("src/main/resources", path), StandardCharsets.UTF_8);
        return JsonParser.parseString(text.replace("﻿", "")).getAsJsonObject();
    }

    @Test
    void chaqueAppareilAUnNomFrancais() throws IOException {
        JsonObject french = read("assets/oneforallsurvival/lang/fr_fr.json");
        List<String> missing = new ArrayList<>();
        for (JsonElement station : read("data/oneforallsurvival/hospital/stations.json").getAsJsonArray("stations")) {
            String block = station.getAsJsonObject().get("block").getAsString();
            if (!french.has("block." + block.replace(':', '.'))) {
                missing.add(block);
            }
        }
        assertTrue(missing.isEmpty(), "sans nom français : " + missing);
    }
}
