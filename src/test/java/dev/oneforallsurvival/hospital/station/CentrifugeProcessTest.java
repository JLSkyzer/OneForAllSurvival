package dev.oneforallsurvival.hospital.station;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.hospital.HospitalConfig;
import dev.oneforallsurvival.hospital.station.CentrifugeProcess.Step;
import dev.oneforallsurvival.hospital.station.CentrifugeRecipes.Recipe;
import dev.oneforallsurvival.hospital.station.CentrifugeRecipes.Table;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Le déroulé d'un traitement de la centrifugeuse (lot M5, tâche 8) : la durée, la progression qui n'avance que sous
 * courant, la fin ; et la lecture de la table de conversion de départ, relevée dans le jar d'Hospitals.
 */
class CentrifugeProcessTest {

    private static ResourceLocation id(String s) {
        return new ResourceLocation(s);
    }

    private static Table parse(List<String> errors, String json) {
        return CentrifugeRecipes.parse(Map.of(id("t:centrifuge"), JsonParser.parseString(json)), errors);
    }

    private static Table shipped(List<String> errors) throws Exception {
        try (Reader reader = new InputStreamReader(
                CentrifugeProcessTest.class.getResourceAsStream("/data/oneforallsurvival/hospital/centrifuge.json"),
                StandardCharsets.UTF_8)) {
            Map<ResourceLocation, JsonElement> files = Map.of(id("oneforallsurvival:centrifuge"),
                    JsonParser.parseReader(reader));
            return CentrifugeRecipes.parse(files, errors);
        }
    }

    // --- la durée ---

    @Test
    void laCentrifugeuseDeDepartPrendTrenteSecondes() {
        assertEquals(30, HospitalConfig.centrifugeSeconds());
        assertEquals(600, CentrifugeProcess.duration(30, 0.7, false));
        assertEquals(600, CentrifugeProcess.duration(StationKind.CENTRIFUGE, false));
    }

    @Test
    void laRefrigereeVaTrenteCentPlusVite() {
        assertEquals(0.7, HospitalConfig.refrigeratedFactor(), 1e-9);
        assertEquals(420, CentrifugeProcess.duration(30, 0.7, true));
        assertEquals(420, CentrifugeProcess.duration(StationKind.CENTRIFUGE, true));
        assertTrue(CentrifugeProcess.duration(30, 0.7, true) < CentrifugeProcess.duration(30, 0.7, false));
    }

    @Test
    void lePurificateurPrendVingtSecondesSansBonusDeFroid() {
        assertEquals(400, CentrifugeProcess.duration(StationKind.PURIFIER, false));
        assertEquals(400, CentrifugeProcess.duration(StationKind.PURIFIER, true));
    }

    @Test
    void uneDureeNEstJamaisNulle() {
        assertEquals(1, CentrifugeProcess.duration(0, 0.05, true));
        assertEquals(20, CentrifugeProcess.duration(1, 0.7, false));
    }

    @Test
    void lesChargesDeDepart() {
        assertEquals(15, CentrifugeProcess.load(StationKind.CENTRIFUGE));
        assertEquals(8, CentrifugeProcess.load(StationKind.PURIFIER));
    }

    // --- la progression ---

    @Test
    void sousCourantLeTraitementAvanceD_unTickParTick() {
        Step step = CentrifugeProcess.step(0, 600, true, true, 1);
        assertEquals(new Step(1, 600, true, false), step);
        assertEquals(new Step(11, 600, true, false), CentrifugeProcess.step(10, 600, true, true, 1));
    }

    @Test
    void sansCourantRienNAvance() {
        Step step = CentrifugeProcess.step(250, 600, true, false, 1);
        assertEquals(new Step(250, 600, true, false), step);
        for (int i = 0; i < 100; i++) {
            step = CentrifugeProcess.step(step.progress(), step.total(), step.running(), false, 1);
        }
        assertEquals(250, step.progress());
        assertTrue(step.running(), "la marche est gardée : le traitement reprendra");
    }

    @Test
    void uneCoupureSuspendPuisReprendOuIlEtait() {
        Step step = new Step(0, 100, true, false);
        for (int i = 0; i < 40; i++) {
            step = CentrifugeProcess.step(step.progress(), step.total(), step.running(), true, 1);
        }
        assertEquals(40, step.progress());
        for (int i = 0; i < 500; i++) {
            step = CentrifugeProcess.step(step.progress(), step.total(), step.running(), false, 1);
        }
        assertEquals(40, step.progress());
        for (int i = 0; i < 59; i++) {
            step = CentrifugeProcess.step(step.progress(), step.total(), step.running(), true, 1);
        }
        assertEquals(99, step.progress());
        assertFalse(step.finished());
        step = CentrifugeProcess.step(step.progress(), step.total(), step.running(), true, 1);
        assertTrue(step.finished());
    }

    @Test
    void rienNEstFiniAuTickZero() {
        assertFalse(CentrifugeProcess.step(0, 600, true, true, 0).finished());
        assertFalse(CentrifugeProcess.step(0, 600, true, true, 1).finished());
        assertFalse(CentrifugeProcess.step(598, 600, true, true, 1).finished());
        assertTrue(CentrifugeProcess.step(599, 600, true, true, 1).finished());
    }

    @Test
    void laProgressionNeDepassePasLaDuree() {
        Step step = CentrifugeProcess.step(590, 600, true, true, 50);
        assertEquals(600, step.progress());
        assertTrue(step.finished());
        assertFalse(step.running());
    }

    @Test
    void sansTraitementEnCoursRienNeChange() {
        assertEquals(new Step(0, 0, false, false), CentrifugeProcess.step(0, 0, false, true, 5));
        assertEquals(new Step(7, 10, false, false), CentrifugeProcess.step(7, 10, false, true, 5));
    }

    @Test
    void uneDureeNulleSeTermineAussitot() {
        assertTrue(CentrifugeProcess.step(0, 0, true, true, 1).finished());
        assertTrue(CentrifugeProcess.step(0, 0, true, false, 1).finished());
    }

    // --- la table de départ ---

    @Test
    void laTableDeDepartReleveeDansHospitals() throws Exception {
        List<String> errors = new ArrayList<>();
        Table table = shipped(errors);
        assertEquals(List.of(), errors);
        assertEquals(8, table.pairs().size());
        assertEquals(List.of("bag_to_syringes", "syringes_to_bag", "mixed_syringes_purified", "mixed_bucket_purified"),
                table.recipes().stream().map(Recipe::id).toList());
        Recipe fill = table.recipes().get(0);
        // poche pleine (case 0) et 4 seringues vides (case 1) donnent une poche vide (case 2) et 4 seringues (case 3)
        assertEquals(1, fill.inputs().get(0).count());
        assertEquals(4, fill.inputs().get(1).count());
        assertEquals(1, fill.outputs().get(0).count());
        assertEquals(4, fill.outputs().get(1).count());
        assertEquals(0, fill.outputs().get(1).counterpartOf());
        Recipe empty = table.recipes().get(1);
        assertEquals(4, empty.inputs().get(0).count());
        assertEquals(1, empty.inputs().get(1).count());
        assertTrue(table.recipes().get(0).machines().contains(StationKind.CENTRIFUGE));
        assertFalse(table.recipes().get(0).machines().contains(StationKind.PURIFIER));
        assertTrue(table.recipes().get(2).machines().contains(StationKind.PURIFIER));
        assertFalse(table.recipes().get(2).machines().contains(StationKind.CENTRIFUGE));
    }

    @Test
    void chaqueGroupeADeuxJumeauxDistincts() throws Exception {
        Table table = shipped(new ArrayList<>());
        long bags = table.pairs().stream().map(CentrifugeRecipes.Pair::bag).distinct().count();
        long syringes = table.pairs().stream().map(CentrifugeRecipes.Pair::syringe).distinct().count();
        assertEquals(8, bags);
        assertEquals(8, syringes);
    }

    @Test
    void uneEntreeMalFormeeEstIgnoreeLesAutresServent() {
        List<String> errors = new ArrayList<>();
        Table table = parse(errors, """
                {"recipes": [
                  {"id": "bonne", "inputs": [{"slot": 0, "item": "minecraft:gold_ingot"}],
                   "outputs": [{"slot": 2, "item": "minecraft:iron_ingot"}]},
                  {"id": "sans_sortie", "inputs": [{"slot": 0, "item": "minecraft:gold_ingot"}], "outputs": []},
                  {"id": "case_9", "inputs": [{"slot": 9, "item": "minecraft:gold_ingot"}],
                   "outputs": [{"slot": 2, "item": "minecraft:iron_ingot"}]},
                  {"id": "deux_sources", "inputs": [{"slot": 0, "item": "minecraft:gold_ingot", "tag": "a:b"}],
                   "outputs": [{"slot": 2, "item": "minecraft:iron_ingot"}]},
                  {"id": "sortie_sur_entree", "inputs": [{"slot": 0, "item": "minecraft:gold_ingot"}],
                   "outputs": [{"slot": 0, "item": "minecraft:iron_ingot"}]},
                  {"id": "machine_inconnue", "machines": ["ANAESTHETIC"], "inputs": [{"slot": 0, "item": "a:b"}],
                   "outputs": [{"slot": 2, "item": "a:c"}]},
                  {"id": "quantite_nulle", "inputs": [{"slot": 0, "item": "a:b", "count": 0}],
                   "outputs": [{"slot": 2, "item": "a:c"}]},
                  {"id": "jumeau_vide", "inputs": [{"slot": 0, "item": "a:b"}],
                   "outputs": [{"slot": 2, "counterpart_of": 1}]},
                  {"id": "meme_que_inconnu", "inputs": [{"slot": 0, "item": "a:b"}],
                   "outputs": [{"slot": 3, "same_as": 2}]}
                ]}
                """);
        assertEquals(List.of("bonne"), table.recipes().stream().map(Recipe::id).toList());
        assertEquals(8, errors.size(), errors.toString());
    }

    @Test
    void uneRecetteNommeeDeuxFoisGardeLaPremiere() {
        List<String> errors = new ArrayList<>();
        Table table = parse(errors, """
                {"recipes": [
                  {"id": "x", "inputs": [{"slot": 0, "item": "a:b"}], "outputs": [{"slot": 2, "item": "a:one"}]},
                  {"id": "x", "inputs": [{"slot": 0, "item": "a:b"}], "outputs": [{"slot": 2, "item": "a:two"}]}
                ]}
                """);
        assertEquals(1, table.recipes().size());
        assertEquals("a:one", table.recipes().get(0).outputs().get(0).item().toString());
    }

    @Test
    void sansMachineLaRecetteEstPourLaCentrifugeuse() {
        Table table = parse(new ArrayList<>(), """
                {"recipes": [{"id": "x", "inputs": [{"slot": 0, "item": "a:b"}],
                              "outputs": [{"slot": 2, "item": "a:c"}]}]}
                """);
        assertEquals(java.util.Set.of(StationKind.CENTRIFUGE), table.recipes().get(0).machines());
    }

    @Test
    void unFichierQuiNEstPasUneTableNEstPasLu() {
        List<String> errors = new ArrayList<>();
        Table table = CentrifugeRecipes.parse(Map.of(id("t:stations"), JsonParser.parseString(
                "{\"recipes\": [{\"id\": \"x\", \"inputs\": [{\"slot\": 0, \"item\": \"a:b\"}], "
                        + "\"outputs\": [{\"slot\": 2, \"item\": \"a:c\"}]}]}")), errors);
        assertEquals(0, table.recipes().size());
        table = CentrifugeRecipes.parse(Map.of(id("t:essai_centrifuge"), JsonParser.parseString(
                "{\"recipes\": [{\"id\": \"x\", \"inputs\": [{\"slot\": 0, \"item\": \"a:b\"}], "
                        + "\"outputs\": [{\"slot\": 2, \"item\": \"a:c\"}]}]}")), errors);
        assertEquals(1, table.recipes().size(), "un fichier « *_centrifuge » (extension, essai) est lu aussi");
    }
}
