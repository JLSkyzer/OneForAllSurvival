package dev.oneforallsurvival.hospital.surgery;

import static dev.oneforallsurvival.hospital.surgery.OperationRules.StepResult.DONE;
import static dev.oneforallsurvival.hospital.surgery.OperationRules.StepResult.NOT_AN_INSTRUMENT;
import static dev.oneforallsurvival.hospital.surgery.OperationRules.StepResult.RIGHT;
import static dev.oneforallsurvival.hospital.surgery.OperationRules.StepResult.WRONG;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.oneforallsurvival.medical.FractureRules;
import dev.oneforallsurvival.medical.InfectionRules;
import dev.oneforallsurvival.medical.PartState;
import dev.oneforallsurvival.medical.Wound;
import dev.oneforallsurvival.medical.WoundKind;
import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class OperationRulesTest {

    private static ResourceLocation h(String item) {
        return new ResourceLocation("hospitals", item);
    }

    /** Les trois fichiers livrés, lus tels que le jeu les lit. */
    private static List<OperationType> shipped() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        for (String name : List.of("internal_bleeding", "open_fracture", "severe_infection")) {
            var stream = Objects.requireNonNull(OperationRulesTest.class.getResourceAsStream(
                    "/data/oneforallsurvival/hospital/operations/" + name + ".json"), name);
            files.put(new ResourceLocation("oneforallsurvival", name),
                    JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)));
        }
        List<String> errors = new ArrayList<>();
        List<OperationType> types = OperationTypes.parse(files, errors);
        assertEquals(List.of(), errors);
        return types;
    }

    private static OperationType type(String name) {
        return shipped().stream().filter(t -> t.id().getPath().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void lesTroisOperationsDeDepart() {
        assertEquals(List.of("internal_bleeding", "open_fracture", "severe_infection"),
                shipped().stream().map(t -> t.id().getPath()).toList());
        assertEquals(List.of(h("surgicalmarker"), h("scalpel"), h("retractor"), h("forceps"), h("surgicalscissors")),
                type("internal_bleeding").steps());
        assertEquals(List.of(h("tourniquet"), h("surgicalmarker"), h("scalpel"), h("retractor"), h("forceps")),
                type("open_fracture").steps());
        assertEquals(List.of(h("surgicalmarker"), h("scalpel"), h("retractor"), h("surgicalscissors"), h("forceps")),
                type("severe_infection").steps());
    }

    @Test
    void lesBonsInstrumentsDansLOrdreFinissentLOperation() {
        for (OperationType type : shipped()) {
            int last = type.steps().size() - 1;
            for (int i = 0; i <= last; i++) {
                assertEquals(i == last ? DONE : RIGHT, OperationRules.step(type, i, type.steps().get(i)),
                        type.id() + " étape " + i);
            }
        }
    }

    @Test
    void unMauvaisInstrumentEstFauxMemeSIlViendraPlusTard() {
        OperationType type = type("internal_bleeding");
        assertEquals(WRONG, OperationRules.step(type, 0, h("scalpel")));
        assertEquals(WRONG, OperationRules.step(type, 1, h("surgicalmarker")));
        assertEquals(WRONG, OperationRules.step(type, 4, h("percussionhammer")));
    }

    @Test
    void pasDInstrumentRienDeCompte() {
        assertEquals(NOT_AN_INSTRUMENT, OperationRules.step(type("internal_bleeding"), 0, null));
        assertThrows(IllegalArgumentException.class,
                () -> OperationRules.step(type("internal_bleeding"), 5, h("scalpel")));
        assertThrows(IllegalArgumentException.class,
                () -> OperationRules.step(type("internal_bleeding"), -1, h("scalpel")));
    }

    @Test
    void lInstrumentQuiRevientSeCompteAChaqueFois() {
        OperationType twice = new OperationType(new ResourceLocation("test", "deux"),
                OperationType.Treats.INTERNAL_BLEEDING, List.of(h("scalpel"), h("scalpel")), null);
        assertEquals(RIGHT, OperationRules.step(twice, 0, h("scalpel")));
        assertEquals(DONE, OperationRules.step(twice, 1, h("scalpel")));
    }

    @Test
    void leCoutNeDescendJamaisSousLePlancher() {
        assertEquals(1f, OperationRules.cost(6f, 2f, 1f), 1e-6);
        assertEquals(0.5f, OperationRules.cost(2.5f, 2f, 1f), 1e-6);
        assertEquals(0f, OperationRules.cost(2f, 2f, 1f), 1e-6);
        assertEquals(0f, OperationRules.cost(1f, 2f, 100f), 1e-6);
        assertEquals(4f, OperationRules.cost(6f, 2f, 100f), 1e-6);
        assertEquals(0f, OperationRules.cost(6f, 2f, -3f), 1e-6);
        for (float health = 0f; health <= 12f; health += 0.25f) {
            for (float cost : new float[] {0f, 0.5f, 1f, 7f, 1000f}) {
                float after = health - OperationRules.cost(health, 2f, cost);
                assertTrue(after >= Math.min(health, 2f) - 1e-6, health + " - " + cost + " -> " + after);
            }
        }
    }

    private static Wound wound(EnumPlayerPart part, WoundKind kind, int a, int b) {
        return new Wound(part, kind, 0L, a, b);
    }

    private static List<String> needs(List<Wound> wounds) {
        return OperationRules.needed(wounds, shipped()).stream()
                .map(n -> n.type().id().getPath() + " " + n.part()).toList();
    }

    @Test
    void seulesLesBlessuresOperablesDemandentUneOperation() {
        InfectionRules.State fever = new InfectionRules.State(InfectionRules.Stage.FEVER, 0, 0, 0);
        assertEquals(List.of(), needs(List.of(wound(EnumPlayerPart.LEFT_ARM, WoundKind.BLEED_SEVERE, 0, 0),
                wound(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.HIDDEN, 0),
                wound(EnumPlayerPart.RIGHT_LEG, WoundKind.INFECTION, fever.a(), fever.b()))));
    }

    @Test
    void laPlusUrgenteDAbord() {
        InfectionRules.State severe = new InfectionRules.State(InfectionRules.Stage.SEVERE, 0, 0, 0);
        assertEquals(List.of("internal_bleeding BODY", "open_fracture LEFT_LEG", "severe_infection RIGHT_ARM"),
                needs(List.of(wound(EnumPlayerPart.RIGHT_ARM, WoundKind.INFECTION, severe.a(), severe.b()),
                        wound(EnumPlayerPart.LEFT_LEG, WoundKind.FRACTURE, FractureRules.OPEN, 0),
                        wound(EnumPlayerPart.BODY, WoundKind.BLEED_INTERNAL, 0, 0))));
    }

    @Test
    void laPartieLaPlusToucheeQuiPeutEncorePerdre() {
        List<PartState> parts = List.of(new PartState(EnumPlayerPart.HEAD, 2f, 4),
                new PartState(EnumPlayerPart.LEFT_ARM, 1f, 4), new PartState(EnumPlayerPart.RIGHT_ARM, 3f, 4),
                new PartState(EnumPlayerPart.BODY, 1f, 6));
        // Le torse est au plancher (1 sur 6) et ne peut plus perdre : le bras gauche (1 sur 4) est le plus touché.
        assertEquals(Optional.of(EnumPlayerPart.LEFT_ARM), OperationRules.worstPart(parts, 1f));
        assertEquals(Optional.empty(), OperationRules.worstPart(
                List.of(new PartState(EnumPlayerPart.HEAD, 1f, 4), new PartState(EnumPlayerPart.LEFT_ARM, 0f, 4)),
                1f));
    }

    @Test
    void unFichierMalFormeEstIgnoreLesAutresServent() {
        Map<ResourceLocation, JsonElement> files = new LinkedHashMap<>();
        files.put(new ResourceLocation("a", "vide"), JsonParser.parseString(
                "{\"treats\": \"open_fracture\", \"steps\": []}"));
        files.put(new ResourceLocation("a", "inconnu"), JsonParser.parseString(
                "{\"treats\": \"nothing\", \"steps\": [\"a:b\"]}"));
        files.put(new ResourceLocation("a", "bon"), JsonParser.parseString(
                "{\"treats\": \"open_fracture\", \"steps\": [\"a:b\"], \"wrong_cost\": 2.5}"));
        List<String> errors = new ArrayList<>();
        List<OperationType> types = OperationTypes.parse(files, errors);
        assertEquals(2, errors.size(), errors.toString());
        assertEquals(1, types.size());
        assertEquals(2.5f, types.get(0).wrongCost(), 1e-6);
    }
}
