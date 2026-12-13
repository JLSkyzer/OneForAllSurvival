package dev.oneforallsurvival.hospital.pharmacy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.oneforallsurvival.hospital.pharmacy.PharmacyData.Family;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyData.Ingredient;
import dev.oneforallsurvival.hospital.pharmacy.PharmacyRules.Content;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** La pesée : ce qu'il y a dans les cases contre la composition d'une famille (lot M6). */
class PharmacyRulesTest {

    private static ResourceLocation rl(String id) {
        return new ResourceLocation(id);
    }

    private static Ingredient item(String id, int count) {
        return new Ingredient(rl(id), null, count);
    }

    private static Ingredient tag(String id, int count) {
        return new Ingredient(null, rl(id), count);
    }

    private static Content stack(String id, int count, String... tags) {
        return new Content(rl(id), java.util.Arrays.stream(tags).map(PharmacyRulesTest::rl)
                .collect(java.util.stream.Collectors.toSet()), count);
    }

    private static final Content EMPTY = new Content(rl("minecraft:air"), Set.of(), 0);

    private static final Family ANTALGIC = new Family("antalgic",
            List.of(tag("minecraft:flowers", 2), item("minecraft:honey_bottle", 1), item("x:salt", 1)));
    private static final Family OPIOID = new Family("opioid",
            List.of(item("minecraft:poppy", 3), item("minecraft:bone_meal", 1), item("x:salt", 1)));
    private static final Family CORTICOID = new Family("corticoid",
            List.of(item("minecraft:bone_meal", 2), tag("minecraft:flowers", 1), item("x:salt", 1)));

    @Test
    void laCompositionExacteEstAcceptee() {
        assertEquals(PharmacyRules.Match.OK, PharmacyRules.matches(ANTALGIC, List.of(
                stack("minecraft:dandelion", 2, "minecraft:flowers"), stack("minecraft:honey_bottle", 1),
                stack("x:salt", 1))));
    }

    @Test
    void lOrdreDesCasesNeCompteParEtLeSurplusReste() {
        assertEquals(PharmacyRules.Match.OK, PharmacyRules.matches(ANTALGIC, List.of(
                stack("x:salt", 40), stack("minecraft:dandelion", 64, "minecraft:flowers"),
                stack("minecraft:honey_bottle", 3))));
    }

    @Test
    void unIngredientEnQuantiteTropPetiteEstSignale() {
        assertEquals(PharmacyRules.Match.MISSING, PharmacyRules.matches(ANTALGIC, List.of(
                stack("minecraft:dandelion", 1, "minecraft:flowers"), stack("minecraft:honey_bottle", 1),
                stack("x:salt", 1))));
        assertEquals(PharmacyRules.Match.MISSING, PharmacyRules.matches(ANTALGIC,
                List.of(stack("minecraft:honey_bottle", 1), EMPTY, stack("x:salt", 1))));
    }

    @Test
    void deuxCasesDuMemeIngredientSAdditionnent() {
        assertEquals(PharmacyRules.Match.OK, PharmacyRules.matches(
                new Family("other", List.of(item("minecraft:sugar", 2), item("x:salt", 1))),
                List.of(stack("minecraft:sugar", 1), stack("minecraft:sugar", 1), stack("x:salt", 1))));
    }

    @Test
    void unObjetEtrangerFaitRefuserLaPesee() {
        assertEquals(PharmacyRules.Match.WRONG, PharmacyRules.matches(
                new Family("other", List.of(item("minecraft:sugar", 2), item("x:salt", 1))),
                List.of(stack("minecraft:sugar", 2), stack("x:salt", 1), stack("minecraft:dirt", 1))));
    }

    @Test
    void laPlusExigeanteLEmporteQuandDeuxFamillesConviennent() {
        List<Content> slots = List.of(stack("minecraft:poppy", 3, "minecraft:flowers"),
                stack("minecraft:bone_meal", 2), stack("x:salt", 1));
        assertEquals(Optional.of(OPIOID), PharmacyRules.find(List.of(CORTICOID, OPIOID, ANTALGIC), slots));
        assertEquals(Optional.of(CORTICOID), PharmacyRules.find(List.of(CORTICOID, OPIOID, ANTALGIC), List.of(
                stack("minecraft:poppy", 1, "minecraft:flowers"), stack("minecraft:bone_meal", 2),
                stack("x:salt", 1))));
    }

    @Test
    void desCasesVidesNeDonnentRien() {
        assertEquals(Optional.empty(), PharmacyRules.find(List.of(ANTALGIC, OPIOID), List.of(EMPTY, EMPTY, EMPTY)));
    }

    @Test
    void lesQuantitesASortirDeChaqueCase() {
        int[] taken = PharmacyRules.take(new Family("other", List.of(item("minecraft:sugar", 2), item("x:salt", 1))),
                List.of(stack("minecraft:sugar", 1), stack("x:salt", 5), stack("minecraft:sugar", 7)));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {1, 1, 1}, taken);
    }
}
