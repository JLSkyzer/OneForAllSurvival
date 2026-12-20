package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/**
 * Le médecin n'est pas plafonné (Killian, 21/12/2026) : le plafond des premiers secours ne vaut que pour les citoyens,
 * un objet qui arrête le léger arrête le grave entre ses mains, son plâtre retire la fracture aussitôt.
 */
class MedecinSansPlafondTest {

    private static final float EPS = 1e-4f;

    private static CareItem bandage(float cap, Set<CareTreat> treats) {
        return new CareItem(new ResourceLocation("firstaid", "bandage"), CareLevel.FIRST_AID, 4f, 50, cap, List.of(),
                List.of(), false, null, treats);
    }

    @Test
    void lePlafondNeVautQuePourUnCitoyen() {
        assertEquals(0.5f, CareRules.capFor(0.5f, false), EPS, "citoyen : le plafond de l'objet (50 %)");
        assertEquals(1f, CareRules.capFor(0.5f, true), EPS, "médecin : aucun plafond");
        assertEquals(1f, CareRules.capFor(1f, false), EPS, "objet sans plafond");
        assertThrows(IllegalArgumentException.class, () -> CareRules.capFor(0f, true));
        assertThrows(IllegalArgumentException.class, () -> CareRules.capFor(1.5f, false));
        assertThrows(IllegalArgumentException.class, () -> CareRules.capFor(Float.NaN, true));
    }

    @Test
    void unMedecinRamenePartieA100ParCentUnCitoyenALaMoitie() {
        CareItem objet = bandage(0.5f, Set.of(CareTreat.BLEED_LIGHT));
        CareItem citoyen = objet.forHands(false);
        CareItem medecin = objet.forHands(true);
        assertEquals(2f, CareRules.healed(0.5f, 4, citoyen.heal(), citoyen.capFraction(), citoyen.level()), EPS,
                "citoyen : bandage de 4 points arrêté à 2");
        assertEquals(4f, CareRules.healed(0.5f, 4, medecin.heal(), medecin.capFraction(), medecin.level()), EPS,
                "médecin : jusqu'au maximum (4)");
        assertEquals(4f, CareRules.healed(3.9f, 4, 1f, medecin.capFraction(), medecin.level()), EPS, "jusqu'à 100 %");
        assertFalse(CareRules.brings(2f, 4, 4f, citoyen.capFraction(), citoyen.level(), false), "citoyen : rien à 50 %");
        assertTrue(CareRules.brings(2f, 4, 4f, medecin.capFraction(), medecin.level(), false), "médecin : encore utile");
    }

    @Test
    void unCitoyenGardeLObjetTelQuel() {
        CareItem objet = bandage(0.5f, Set.of(CareTreat.BLEED_LIGHT));
        assertSame(objet, objet.forHands(false), "aucun changement pour un citoyen");
        assertEquals(0.5f, objet.capFraction(), EPS);
        assertEquals(Set.of(CareTreat.BLEED_LIGHT), objet.forHands(false).treats());
    }

    @Test
    void entreLesMainsDUnMedecinUnObjetDuLegerArreteAussiLeGrave() {
        Set<CareTreat> leger = Set.of(CareTreat.BLEED_LIGHT);
        assertEquals(leger, BleedingRules.treatsFor(leger, false), "citoyen : liste de l'objet");
        assertEquals(Set.of(CareTreat.BLEED_LIGHT, CareTreat.BLEED_SEVERE), BleedingRules.treatsFor(leger, true));
        assertSame(leger, BleedingRules.treatsFor(leger, false));
        Set<CareTreat> garrot = Set.of(CareTreat.TOURNIQUET);
        assertSame(garrot, BleedingRules.treatsFor(garrot, true), "un garrot n'arrête pas le sang : inchangé");
        Set<CareTreat> deja = Set.of(CareTreat.BLEED_LIGHT, CareTreat.BLEED_SEVERE);
        assertSame(deja, BleedingRules.treatsFor(deja, true));

        CareItem objet = bandage(0.5f, leger);
        Set<CareTreat> citoyen = objet.forHands(false).treats();
        Set<CareTreat> medecin = objet.forHands(true).treats();
        assertEquals(BleedingRules.TreatResult.NOTHING,
                BleedingRules.treat(WoundKind.BLEED_SEVERE, false, false, true, citoyen, false), "citoyen : grave non fermé");
        assertEquals(BleedingRules.TreatResult.NOTHING,
                BleedingRules.treat(WoundKind.BLEED_SEVERE, false, false, true, citoyen, true),
                "même un soin de médecin : l'objet du citoyen ne traite que le léger");
        assertEquals(BleedingRules.TreatResult.STOPPED,
                BleedingRules.treat(WoundKind.BLEED_SEVERE, false, false, true, medecin, true), "médecin : grave fermé");
        assertEquals(BleedingRules.TreatResult.STOPPED,
                BleedingRules.treat(WoundKind.BLEED_LIGHT, false, false, true, medecin, true), "médecin : léger fermé");
        assertEquals(BleedingRules.TreatResult.STOPPED,
                BleedingRules.treat(WoundKind.BLEED_LIGHT, false, false, true, citoyen, false), "citoyen : léger fermé");
        assertEquals(BleedingRules.TreatResult.SLOWED,
                BleedingRules.treat(WoundKind.BLEED_INTERNAL, false, false, false, medecin, true),
                "interne : ralenti par l'objet, fermé par l'opération");
    }

    @Test
    void lePlatreDuMedecinRetireLaFractureAussitot() {
        assertTrue(FractureRules.castHealsAtOnce(true, true), "médecin, réglage par défaut");
        assertFalse(FractureRules.castHealsAtOnce(true, false), "pas un médecin : la consolidation court");
        assertFalse(FractureRules.castHealsAtOnce(false, true), "réglage coupé : ancienne consolidation");
        assertFalse(FractureRules.castHealsAtOnce(false, false));
        assertTrue(MedicalConfig.doctorCastAtOnce(), "vrai sans fichier de réglages chargé");
    }
}
