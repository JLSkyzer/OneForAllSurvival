package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class PillFamiliesTest {

    private static ResourceLocation id(String s) {
        return new ResourceLocation(s);
    }

    private static Map.Entry<ResourceLocation, JsonElement> file(String name, String json) {
        return Map.entry(id("t:" + name), JsonParser.parseString(json));
    }

    @SafeVarargs
    private static Map<ResourceLocation, PillRules.Family> parse(List<String> errors,
            Map.Entry<ResourceLocation, JsonElement>... files) {
        return PillFamilies.parse(Map.ofEntries(files), errors);
    }

    @Test
    void litLesDeuxEcritures() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, file("a", "{\"family\":\"antibiotic\",\"items\":[\"h:pill_11\","
                + "{\"id\":\"h:pill_12\",\"required\":false}]}"));
        assertEquals(Map.of(id("h:pill_11"), PillRules.Family.ANTIBIOTIC, id("h:pill_12"),
                PillRules.Family.ANTIBIOTIC), out);
        assertEquals(List.of(), errors);
        assertEquals(null, out.get(id("h:pill_3")), "pilule inconnue");
    }

    @Test
    void unFichierMalFormeEstIgnoreSansCasserLesAutres() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors,
                file("a", "{\"family\":\"vitamine\",\"items\":[\"h:pill_3\"]}"),
                file("b", "{\"items\":[\"h:pill_4\"]}"),
                file("c", "{\"family\":\"opioid\",\"items\":[\"h:pill_22\",\"Pas Un Id\"]}"),
                file("d", "{\"family\":\"antalgic\",\"items\":[\"h:pill_1\"]}"),
                file("e", "[1]"));
        assertEquals(Map.of(id("h:pill_1"), PillRules.Family.ANTALGIC), out);
        assertEquals(4, errors.size(), errors.toString());
    }

    @Test
    void uneSecondeLectureRemplaceLaPremiere() {
        List<String> errors = new ArrayList<>();
        var one = parse(errors, file("a", "{\"family\":\"antalgic\",\"items\":[\"h:pill_1\"]}"));
        var two = parse(errors, file("a", "{\"family\":\"corticoid\",\"items\":[\"h:pill_1\"]}"),
                file("b", "{\"family\":\"antalgic\",\"items\":[\"h:pill_1\"]}"));
        assertEquals(PillRules.Family.ANTALGIC, one.get(id("h:pill_1")));
        assertEquals(PillRules.Family.CORTICOID, two.get(id("h:pill_1")), "deux familles : le premier fichier");
    }
}
