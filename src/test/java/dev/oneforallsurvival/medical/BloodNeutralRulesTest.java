package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.BloodNeutralRules.Slot;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.OptionalInt;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Lot M3, tâche 5 : quelle poche le kit de perfusion reçoit, et un seul fichier qui nomme Hospitals. */
class BloodNeutralRulesTest {

    private static final String CANON = "hospitals:bloodbagonegative";

    private static Slot vide() {
        return new Slot("minecraft:air", 0, false);
    }

    @Test
    void leGroupeCommunEstOMoins() {
        assertEquals("O-", BloodNeutralRules.CANONICAL);
        assertEquals(CANON, BloodNeutralRules.bagId("O-"));
        assertEquals("hospitals:bloodbagabpositive", BloodNeutralRules.bagId("AB+"));
        assertEquals(8, BloodNeutralRules.TYPES.size());
        assertTrue(BloodNeutralRules.TYPES.stream().allMatch(t -> BloodNeutralRules.isBag(BloodNeutralRules.bagId(t))));
    }

    @Test
    void sansPocheRienAChoisir() {
        assertEquals(OptionalInt.empty(), BloodNeutralRules.pickBag(List.of(), CANON));
        assertEquals(OptionalInt.empty(), BloodNeutralRules.pickBag(List.of(vide(),
                new Slot("hospitals:bloodbagused", 3, false), new Slot("hospitals:bloodbagempty", 5, false)), CANON));
    }

    @Test
    void nImporteQuellePocheConvientLaPlusGrossePileDAbord() {
        assertEquals(OptionalInt.of(2), BloodNeutralRules.pickBag(List.of(vide(),
                new Slot("hospitals:bloodbagapositive", 1, false),
                new Slot("hospitals:bloodbagabnegative", 4, false),
                new Slot("hospitals:bloodbagbpositive", 4, false)), CANON));
    }

    @Test
    void unePocheDejaCommunePasseAvantUneGrossePileAutre() {
        assertEquals(OptionalInt.of(1), BloodNeutralRules.pickBag(List.of(
                new Slot("hospitals:bloodbagapositive", 8, false), new Slot(CANON, 1, false)), CANON));
        // Renommée à l'enclume, le kit ne la reconnaîtrait pas : elle ne vaut pas mieux qu'une autre.
        assertEquals(OptionalInt.of(0), BloodNeutralRules.pickBag(List.of(
                new Slot("hospitals:bloodbagapositive", 8, false), new Slot(CANON, 1, true)), CANON));
    }

    @Test
    void seulHospitalsBloodNommeHospitals() throws IOException {
        try (Stream<Path> fichiers = Files.walk(Path.of("src/main/java"))) {
            List<String> nomment = fichiers.filter(p -> p.toString().endsWith(".java")).filter(p -> {
                try {
                    return Files.readString(p, StandardCharsets.UTF_8).contains("net.derpymeow");
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }).map(p -> p.getFileName().toString()).toList();
            assertEquals(List.of("HospitalsBlood.java"), nomment);
        }
    }
}
