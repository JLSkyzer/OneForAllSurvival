package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Lecture des fichiers {@code medical_items} ({@link CareItems#parse}, {@link CareItems#load}) : valeurs lues, valeurs
 * hors bornes refusées, un fichier invalide laisse la table précédente en service. Les fichiers livrés se lisent tous.
 */
class CareItemsTest {

    private static final Path SHIPPED = Path.of("src/main/resources/data/oneforallsurvival/medical_items");
    private static final ResourceLocation FILE = new ResourceLocation("oneforallsurvival", "essai");
    private static final ResourceLocation BANDAGES = new ResourceLocation("marbledsfirstaid", "bandages");

    @AfterEach
    void rendre() {
        CareItems.load(Map.of());
    }

    private static Map<ResourceLocation, JsonElement> fichier(String json) {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(FILE, JsonParser.parseString(json));
        return files;
    }

    private static String entree(String champs) {
        return "{\"items\": {\"marbledsfirstaid:bandages\": {" + champs + "}}}";
    }

    @Test
    void litLesValeurs() {
        Map<ResourceLocation, CareItems.Values> table = CareItems.parse(fichier(entree(
                "\"heal\": 12, \"use_ticks\": 30, \"cap\": 0.5, \"own_flow\": true,"
                        + " \"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 1200, \"amplifier\": 1}],"
                        + " \"clears\": [\"minecraft:slowness\"]")));
        CareItems.Values v = table.get(BANDAGES);
        assertEquals(12f, v.heal());
        assertEquals(30, v.useTicks());
        assertEquals(0.5f, v.cap());
        assertTrue(v.ownFlow());
        assertEquals(List.of(new CareItem.EffectGrant(new ResourceLocation("minecraft", "speed"), 1200, 1)), v.effects());
        assertEquals(List.of(new ResourceLocation("minecraft", "slowness")), v.clears());
    }

    @Test
    void lesChampsAbsentsPrennentLeursDefauts() {
        CareItems.Values v = CareItems.parse(fichier(entree(""))).get(BANDAGES);
        assertEquals(0f, v.heal());
        assertEquals(CareItems.DEFAULT_USE_TICKS, v.useTicks());
        assertTrue(Float.isNaN(v.cap()), "plafond absent : celui du réglage s'appliquera");
        assertFalse(v.ownFlow());
        assertTrue(v.effects().isEmpty());
        assertTrue(v.clears().isEmpty());
        assertEquals(0, CareItems.parse(fichier(entree("\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 20}]")))
                .get(BANDAGES).effects().get(0).amplifier(), "niveau I par défaut");
    }

    @Test
    void lesBornesSontAcceptees() {
        CareItems.parse(fichier(entree("\"heal\": 0, \"use_ticks\": 1, \"cap\": 1")));
        CareItems.parse(fichier(entree("\"heal\": 40, \"use_ticks\": 1200, \"cap\": 0.01,"
                + " \"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 72000, \"amplifier\": 9}]")));
    }

    @Test
    void refuseLesValeursHorsBornes() {
        for (String champs : new String[] {
                "\"heal\": -1", "\"heal\": 40.5", "\"heal\": \"beaucoup\"",
                "\"use_ticks\": 0", "\"use_ticks\": 1201", "\"use_ticks\": 2.5",
                "\"cap\": 0", "\"cap\": -0.5", "\"cap\": 1.01",
                "\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 0}]",
                "\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 72001}]",
                "\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 20, \"amplifier\": 10}]",
                "\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 20, \"amplifier\": -1}]",
                "\"effects\": [{\"ticks\": 20}]",
                "\"effects\": [{\"effect\": \"Pas Un Id\", \"ticks\": 20}]",
                "\"effects\": [{\"effect\": \"minecraft:speed\", \"ticks\": 20, \"duree\": 3}]",
                "\"clears\": [\"Pas Un Id\"]",
                "\"own_flow\": \"oui\"",
                "\"soin\": 3"}) {
            assertThrows(IllegalArgumentException.class, () -> CareItems.parse(fichier(entree(champs))), champs);
        }
    }

    @Test
    void refuseUnFichierMalFait() {
        for (String json : new String[] {
                "[]", "{}", "{\"items\": []}", "{\"items\": {}, \"autre\": 1}",
                "{\"items\": {\"Pas Un Id\": {}}}", "{\"items\": {\"marbledsfirstaid:bandages\": 3}}"}) {
            assertThrows(IllegalArgumentException.class, () -> CareItems.parse(fichier(json)), json);
        }
    }

    @Test
    void unObjetDansDeuxFichiersEstRefuse() {
        Map<ResourceLocation, JsonElement> files = fichier(entree("\"heal\": 1"));
        files.put(new ResourceLocation("oneforallsurvival", "autre"), JsonParser.parseString(entree("\"heal\": 2")));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> CareItems.parse(files));
        assertTrue(e.getMessage().contains("marbledsfirstaid:bandages"), e.getMessage());
    }

    @Test
    void unFichierInvalideGardeLaTablePrecedente() {
        assertTrue(CareItems.load(fichier(entree("\"heal\": 12"))));
        Map<ResourceLocation, CareItems.Values> avant = CareItems.table();
        assertEquals(12f, avant.get(BANDAGES).heal());

        assertFalse(CareItems.load(fichier(entree("\"heal\": -3"))), "valeur hors bornes : refusé");
        assertSame(avant, CareItems.table(), "la table précédente reste en service");

        assertTrue(CareItems.load(fichier(entree("\"heal\": 4"))));
        assertEquals(4f, CareItems.table().get(BANDAGES).heal(), "un fichier valide remplace la table");
    }

    /** Chaque fichier livré se lit, et ensemble ils ne nomment jamais deux fois le même objet. */
    @Test
    void lesFichiersLivresSeLisent() throws IOException {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.list(SHIPPED)) {
            for (Path p : paths.sorted().toList()) {
                String nom = p.getFileName().toString().replace(".json", "");
                files.put(new ResourceLocation("oneforallsurvival", nom),
                        JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
            }
        }
        assertEquals(List.of("firstaid", "hospitals", "marbledsfirstaid", "oneforallsurvival"),
                files.keySet().stream().map(ResourceLocation::getPath).toList());
        Map<ResourceLocation, CareItems.Values> table = CareItems.parse(files);
        CareItems.Values bandages = table.get(BANDAGES);
        assertEquals(30, bandages.useTicks());
        assertTrue(bandages.ownFlow());
        // Soins du relevé F7 (Medical Remedies 1.3.0.0, points de vie vanilla), écrits en points de partie (tâche 3).
        Map<String, Float> releveF7 = Map.of("bandaid", 4f, "bandaid_box", 4f, "bandages", 12f, "splint", 4f,
                "first_aid_kit", 16f, "medkit", 20f, "medical_bag", 8f, "stimpack", 8f);
        releveF7.forEach((objet, vanilla) -> assertEquals(CareRules.fromVanilla(vanilla),
                table.get(new ResourceLocation("marbledsfirstaid", objet)).heal(), 1e-5f, objet + " converti"));
        assertTrue(bandages.heal() < CareRules.LIMB_POINTS, "un bandage ne remplit pas une partie à lui seul");
        CareItems.Values splint = table.get(new ResourceLocation("marbledsfirstaid", "splint"));
        assertEquals(List.of(new ResourceLocation("minecraft", "slowness")), splint.clears());
        assertFalse(table.get(new ResourceLocation("marbledsfirstaid", "morphine")).ownFlow(), "fiole : bue par soi");
        assertFalse(table.containsKey(new ResourceLocation("marbledsfirstaid", "antibiotic_pills")),
                "pilules : aucun niveau (Q7)");
        // Tâche 4 : ce que Medical Remedies rend après usage (FirstAidItem.returnItem, relu par javap).
        ResourceLocation syringe = new ResourceLocation("marbledsfirstaid", "syringe");
        for (String seringue : List.of("stimpack", "adrenaline_syringe", "morphine_syringe")) {
            assertEquals(syringe, table.get(new ResourceLocation("marbledsfirstaid", seringue)).returns(),
                    seringue + " rend sa seringue vide");
        }
        assertEquals(new ResourceLocation("marbledsfirstaid", "medicine_bottle"),
                table.get(new ResourceLocation("marbledsfirstaid", "eye_drops")).returns(), "collyre : rend son flacon");
        assertEquals(null, bandages.returns(), "un bandage ne rend rien");
    }

    /** Tâche 4 : l'objet rendu après usage ({@code returns}), facultatif, est un identifiant d'objet. */
    @Test
    void lObjetRenduSeLit() {
        assertEquals(new ResourceLocation("marbledsfirstaid", "syringe"),
                CareItems.parse(fichier(entree("\"returns\": \"marbledsfirstaid:syringe\""))).get(BANDAGES).returns());
        assertEquals(null, CareItems.parse(fichier(entree(""))).get(BANDAGES).returns(), "absent : rien de rendu");
        assertThrows(IllegalArgumentException.class, () -> CareItems.parse(fichier(entree("\"returns\": 3"))));
        assertThrows(IllegalArgumentException.class, () -> CareItems.parse(fichier(entree("\"returns\": \"syringe\""))));
    }

    /** Lot M4 : les blessures traitées ({@code treats}), facultatives, par leur nom ; un nom inconnu est refusé. */
    @Test
    void lesBlessuresTraiteesSeLisent() throws IOException {
        assertEquals(java.util.Set.of(CareTreat.BLEED_LIGHT, CareTreat.TOURNIQUET), CareItems.parse(fichier(entree(
                "\"treats\": [\"bleed_light\", \"tourniquet\"]"))).get(BANDAGES).treats());
        assertTrue(CareItems.parse(fichier(entree(""))).get(BANDAGES).treats().isEmpty(), "absent : rien");
        for (String faux : new String[] {"[\"bleed\"]", "[\"BLEED_LIGHT\"]", "[3]", "\"bleed_light\""}) {
            assertThrows(IllegalArgumentException.class,
                    () -> CareItems.parse(fichier(entree("\"treats\": " + faux))), faux);
        }
        Map<ResourceLocation, JsonElement> livres = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(SHIPPED)) {
            for (Path f : files.sorted().toList()) {
                livres.put(new ResourceLocation("oneforallsurvival", f.getFileName().toString().replace(".json", "")),
                        JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)));
            }
        }
        var table = CareItems.parse(livres);
        assertEquals(java.util.Set.of(CareTreat.TOURNIQUET),
                table.get(new ResourceLocation("hospitals", "tourniquet")).treats());
        assertEquals(java.util.Set.of(CareTreat.BLEED_LIGHT),
                table.get(new ResourceLocation("firstaid", "bandage")).treats(), "un pansement n'arrête que le léger");
    }

    @Test
    void leBandageDeFortuneLivreNAPlusDePlafondPropre() throws Exception {
        Map<ResourceLocation, JsonElement> files = Map.of(FILE, JsonParser.parseString(Files.readString(
                SHIPPED.resolve("oneforallsurvival.json"), StandardCharsets.UTF_8)));
        CareItems.Values v = CareItems.parse(files).get(new ResourceLocation("oneforallsurvival", "makeshift_bandage"));
        assertEquals(2f, v.heal(), "1 cœur");
        assertTrue(Float.isNaN(v.cap()), "plus de plafond de 50 % : celui du réglage firstAidCeiling (100 %) s'applique");
    }
}

