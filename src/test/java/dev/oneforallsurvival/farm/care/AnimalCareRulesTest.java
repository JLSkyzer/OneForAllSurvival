package dev.oneforallsurvival.farm.care;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.farm.care.AnimalCareRules.Hunger;
import org.junit.jupiter.api.Test;

class AnimalCareRulesTest {

    private static final AnimalCareRules.Settings S = AnimalCareRules.DEFAULTS;

    @Test
    void unAnimalJamaisVuPartNormalPasAffame() {
        long depart = AnimalCareRules.initial(S);
        assertEquals(Hunger.NORMAL, AnimalCareRules.raw(depart, S));
        assertTrue(AnimalCareRules.canBreed(AnimalCareRules.effective(depart, true, true, S)));
    }

    @Test
    void lesTroisEtatsSuiventLeTempsVecuDepuisLeRepas() {
        assertEquals(Hunger.SATED, AnimalCareRules.raw(0, S));
        assertEquals(Hunger.SATED, AnimalCareRules.raw(S.satedTicks() - 1, S));
        assertEquals(Hunger.NORMAL, AnimalCareRules.raw(S.satedTicks(), S));
        assertEquals(Hunger.NORMAL, AnimalCareRules.raw(S.hungryTicks() - 1, S));
        assertEquals(Hunger.HUNGRY, AnimalCareRules.raw(S.hungryTicks(), S));
    }

    @Test
    void lAvanceNeDependQueDesTicksVecus() {
        long faim = 0;
        // 20 ticks par tick d'animal chargé, 10 000 fois : l'horloge du monde n'entre pas dans le calcul.
        for (int i = 0; i < 10_000; i++) {
            faim = AnimalCareRules.advance(faim, 20);
        }
        assertEquals(200_000L, faim);
        assertEquals(Hunger.NORMAL, AnimalCareRules.raw(faim, S));
        // Un animal déchargé ne reçoit aucun tick : son compteur reste celui d'avant.
        assertEquals(faim, AnimalCareRules.advance(faim, 0));
        assertEquals(faim, AnimalCareRules.advance(faim, -5));
    }

    @Test
    void lAvanceNeDebordeJamais() {
        long enorme = AnimalCareRules.advance(Long.MAX_VALUE / 2, 1_000_000);
        assertEquals(Hunger.HUNGRY, AnimalCareRules.raw(enorme, S));
        assertTrue(enorme > 0);
    }

    @Test
    void sansEauOuALEtroitOnNeDepassePasNormal() {
        assertEquals(Hunger.SATED, AnimalCareRules.effective(0, true, true, S));
        assertEquals(Hunger.NORMAL, AnimalCareRules.effective(0, false, true, S));
        assertEquals(Hunger.NORMAL, AnimalCareRules.effective(0, true, false, S));
        assertEquals(Hunger.NORMAL, AnimalCareRules.effective(0, false, false, S));
    }

    @Test
    void sansEauOuALEtroitOnNeDescendJamaisSousNormal() {
        // Un animal nourri et normal reste normal sans eau ; un animal affamé reste affamé, jamais pire.
        assertEquals(Hunger.NORMAL, AnimalCareRules.effective(S.satedTicks() + 5, false, false, S));
        assertEquals(Hunger.HUNGRY, AnimalCareRules.effective(S.hungryTicks() + 5, true, true, S));
    }

    @Test
    void lEspaceSeCompteAuDelaDeLaLimite() {
        assertFalse(AnimalCareRules.crowded(12, S));
        assertTrue(AnimalCareRules.crowded(13, S));
    }

    @Test
    void affameOnNeSeReproduitNiNeProduit() {
        assertFalse(AnimalCareRules.canBreed(Hunger.HUNGRY));
        assertFalse(AnimalCareRules.canProduce(Hunger.HUNGRY));
        assertTrue(AnimalCareRules.canBreed(Hunger.NORMAL));
        assertTrue(AnimalCareRules.canProduce(Hunger.SATED));
    }

    @Test
    void laMangeoireServtUnAnimalQuiNEstPlusRassasie() {
        assertFalse(AnimalCareRules.wantsToEat(10, S));
        assertTrue(AnimalCareRules.wantsToEat(S.satedTicks(), S));
        assertTrue(AnimalCareRules.wantsToEat(S.hungryTicks() + 1, S));
    }

    @Test
    void uneMangeoirePleineTientDesSessionsEtNEstPasUneCorvee() {
        // Un repas par heure vécue et par animal ; 27 cases de 64 pour 12 animaux.
        assertEquals(1.0D, AnimalCareRules.mealsPerHour(S), 1e-9);
        double heures = AnimalCareRules.hoursPerStock(27 * 64, 12, S);
        assertTrue(heures >= 100, "une mangeoire pleine tient des dizaines de sessions : " + heures + " h");
        // Une seule pile de 64 pour 12 animaux tient déjà plus de cinq heures.
        assertTrue(AnimalCareRules.hoursPerStock(64, 12, S) > 5);
    }

    @Test
    void desSeuilsIncoherentsSontRefuses() {
        assertThrows(IllegalArgumentException.class, () -> new AnimalCareRules.Settings(100, 100, 12));
        assertThrows(IllegalArgumentException.class, () -> new AnimalCareRules.Settings(0, 100, 12));
        assertThrows(IllegalArgumentException.class, () -> new AnimalCareRules.Settings(10, 100, 0));
    }
}
