package dev.oneforallsurvival.hospital.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class StationCatalogTest {

    private static ResourceLocation id(String s) {
        return new ResourceLocation(s);
    }

    private static Map<ResourceLocation, JsonElement> file(String name, String json) {
        return Map.of(id("t:" + name), JsonParser.parseString(json));
    }

    private static Map<ResourceLocation, StationCatalog.Entry> parse(List<String> errors, boolean everythingExists,
            Map<ResourceLocation, JsonElement> files) {
        return StationCatalog.parse(files, b -> everythingExists, errors);
    }

    private static Map<ResourceLocation, JsonElement> shipped() throws Exception {
        try (Reader reader = new InputStreamReader(
                StationCatalogTest.class.getResourceAsStream("/data/oneforallsurvival/hospital/stations.json"),
                StandardCharsets.UTF_8)) {
            return Map.of(id("oneforallsurvival:stations"), JsonParser.parseReader(reader));
        }
    }

    @Test
    void leFichierDeDepartListeLesDouzeBlocsEtSeulementEux() throws Exception {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, true, shipped());
        Set<String> expected = new TreeSet<>(Set.of("hospitals:x_ray_machine", "hospitals:xray_bucky_stand",
                "hospitals:xray_light_box_blank", "hospitals:operating_table", "hospitals:anaesthetic_machine",
                "hospitals:centrifuge", "hospitals:refridgerated_centrifuge", "hospitals:purifier",
                "hospitals:analytical_balance", "hospitals:compounding_isolator", "hospitals:capsule_filling_machine",
                "hospitals:bottle_filling_machine",
                "hospitals:hospital_bed", "hospitals:heart_rate_monitor", "hospitals:bedside_head_unit",
                "hospitals:iv_stand"));
        Set<String> actual = new TreeSet<>();
        out.keySet().forEach(k -> actual.add(k.toString()));
        assertEquals(expected, actual);
        assertEquals(List.of(), errors);
        assertEquals(StationKind.CENTRIFUGE, out.get(id("hospitals:centrifuge")).kind());
        assertEquals(StationKind.CENTRIFUGE, out.get(id("hospitals:refridgerated_centrifuge")).kind());
        assertTrue(out.get(id("hospitals:refridgerated_centrifuge")).refrigerated());
        assertFalse(out.get(id("hospitals:centrifuge")).refrigerated());
        assertEquals(StationKind.PURIFIER, out.get(id("hospitals:purifier")).kind());
        assertEquals(StationKind.LIGHT_BOX, out.get(id("hospitals:xray_light_box_blank")).kind());
        assertEquals(StationKind.BOTTLE_MACHINE, out.get(id("hospitals:bottle_filling_machine")).kind());
    }

    @Test
    void unBlocInconnuNEstJamaisUneStation() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, false, file("stations",
                "{\"stations\":[{\"block\":\"h:centrifuge\",\"kind\":\"CENTRIFUGE\"}]}"));
        assertEquals(Map.of(), out);
        assertEquals(1, errors.size(), "un bloc requis et absent est une erreur : " + errors);
    }

    @Test
    void requiredFauxIgnoreSansBruitUnModAbsent() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, false, file("stations",
                "{\"stations\":[{\"block\":\"h:centrifuge\",\"kind\":\"CENTRIFUGE\",\"required\":false}]}"));
        assertEquals(Map.of(), out);
        assertEquals(List.of(), errors);
    }

    @Test
    void uneEntreeMalFormeNeCasseNiLesAutresNiLeFichier() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, true, file("stations", "{\"stations\":["
                + "{\"block\":\"h:a\",\"kind\":\"VAISSEAU\"},"
                + "{\"kind\":\"PURIFIER\"},"
                + "{\"block\":\"Pas Un Id\",\"kind\":\"PURIFIER\"},"
                + "{\"block\":\"h:b\",\"kind\":\"purifier\"}]}"));
        assertEquals(1, out.size());
        assertEquals(StationKind.PURIFIER, out.get(id("h:b")).kind());
        assertEquals(3, errors.size(), errors.toString());
    }

    @Test
    void unFichierQuiNEstPasDeStationsEstLaisseAuxAutresLecteurs() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, true, file("centrifuge", "{\"conversions\":[]}"));
        assertEquals(Map.of(), out);
        assertEquals(List.of(), errors, "un autre fichier du dossier n'est pas une erreur");
    }

    @Test
    void lesFichiersDExtensionServentAussi() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, true, file("test_stations",
                "{\"stations\":[{\"block\":\"minecraft:warped_wart_block\",\"kind\":\"CENTRIFUGE\"}]}"));
        assertEquals(StationKind.CENTRIFUGE, out.get(id("minecraft:warped_wart_block")).kind());
    }

    @Test
    void unBlocNommeDeuxFoisGardeLaPremiereEntree() {
        List<String> errors = new ArrayList<>();
        var out = parse(errors, true, file("stations", "{\"stations\":["
                + "{\"block\":\"h:x\",\"kind\":\"PURIFIER\"},{\"block\":\"h:x\",\"kind\":\"CENTRIFUGE\"}]}"));
        assertEquals(StationKind.PURIFIER, out.get(id("h:x")).kind());
    }

    @Test
    void lesReglesDesGenres() {
        assertTrue(StationKind.CENTRIFUGE.doctorOnly() && StationKind.PURIFIER.doctorOnly()
                && StationKind.XRAY_MACHINE.doctorOnly());
        assertFalse(StationKind.OPERATING_TABLE.doctorOnly() || StationKind.XRAY_STAND.doctorOnly()
                || StationKind.LIGHT_BOX.doctorOnly());
        assertTrue(StationKind.CENTRIFUGE.needsPower() && StationKind.ANAESTHETIC.needsPower());
        assertFalse(StationKind.OPERATING_TABLE.needsPower());
        assertTrue(StationKind.CENTRIFUGE.replacesHospitalsUse() && StationKind.PURIFIER.replacesHospitalsUse());
        assertFalse(StationKind.XRAY_STAND.replacesHospitalsUse());
        assertEquals(StationKind.PURIFIER, StationKind.named(" purifier ").orElseThrow());
        assertTrue(StationKind.named("nope").isEmpty() && StationKind.named(null).isEmpty());
    }

}
