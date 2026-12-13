package dev.oneforallsurvival.hospital.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Les données de la pharmacie livrées avec le mod (lot M6). */
class PharmacyDataTest {

    private static final Path DATA = Path.of("src/main/resources/data/oneforallsurvival/hospital/pharmacy");

    private static PharmacyData.Table livree(List<String> errors) throws IOException {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        for (String name : new String[] {"families", "pills"}) {
            files.put(new ResourceLocation("oneforallsurvival", "pharmacy/" + name), JsonParser.parseString(
                    Files.readString(DATA.resolve(name + ".json"), StandardCharsets.UTF_8)));
        }
        return PharmacyData.parse(files, errors);
    }

    @Test
    void lesCinqFamillesEtLesQuantitesSontLues() throws IOException {
        List<String> errors = new ArrayList<>();
        PharmacyData.Table table = livree(errors);
        assertEquals(List.of(), errors);
        assertEquals(List.of("antalgic", "opioid", "antibiotic", "corticoid", "other"),
                table.families().stream().map(PharmacyData.Family::id).toList());
        assertEquals(new PharmacyData.Amounts(16, 1, 8, 5, 20, 15, 10), table.amounts());
    }

    @Test
    void lesQuaranteQuatrePilulesDHospitalsSontNommeesSansCelleDuCreatif() throws IOException {
        PharmacyData.Table table = livree(new ArrayList<>());
        assertEquals(44, table.pills().size());
        assertTrue(table.pills().contains(new ResourceLocation("hospitals:pill")));
        assertTrue(table.pills().contains(new ResourceLocation("hospitals:pill_43")));
        assertFalse(table.pills().contains(new ResourceLocation("hospitals:creative_pill")));
    }

    @Test
    void chaquePiluleDUneFamilleDeM4EstProduite() throws IOException {
        PharmacyData.Table table = livree(new ArrayList<>());
        for (String family : new String[] {"antalgic", "opioid", "antibiotic", "corticoid"}) {
            JsonElement json = JsonParser.parseString(Files.readString(
                    Path.of("src/main/resources/data/oneforallsurvival/pill_families", family + ".json"),
                    StandardCharsets.UTF_8));
            for (JsonElement e : json.getAsJsonObject().getAsJsonArray("items")) {
                String id = e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString();
                assertTrue(table.pills().contains(new ResourceLocation(id)), id);
            }
        }
    }

    @Test
    void uneFamilleMalFormeeEstIgnoreeEtLeResteSert() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(new ResourceLocation("t:pharmacy/families"), JsonParser.parseString("""
                {"families": [
                  {"id": "casse", "ingredients": [{"item": "minecraft:sugar", "tag": "minecraft:flowers"}]},
                  {"id": "other", "ingredients": [{"item": "minecraft:sugar", "count": 2}]}
                ]}"""));
        files.put(new ResourceLocation("t:centrifuge"), JsonParser.parseString("{\"families\": 3}"));
        List<String> errors = new ArrayList<>();
        PharmacyData.Table table = PharmacyData.parse(files, errors);
        assertEquals(1, errors.size(), errors.toString());
        assertEquals(List.of("other"), table.families().stream().map(PharmacyData.Family::id).toList());
    }
}
