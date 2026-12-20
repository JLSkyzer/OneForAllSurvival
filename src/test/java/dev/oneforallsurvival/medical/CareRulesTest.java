package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * Règles chiffrées du soin ciblé ({@link CareRules}) : plafond des premiers secours à ses bornes, aucune baisse d'une
 * partie déjà au-dessus, soin médical jusqu'au maximum, valeurs invalides refusées, tolérance de mouvement, conversion
 * des valeurs de Medical Remedies.
 */
class CareRulesTest {

    private static final float EPS = 1e-5f;

    @Test
    void parDefautLesPremiersSecoursSArretentALaMoitie() {
        assertEquals(0.5, MedicalConfig.DEFAULT_FIRST_AID_CAP, "plafond par défaut : 50 % de la partie");
        assertEquals(0.5f, MedicalConfig.firstAidCap(), "même sans fichier de réglages chargé");
        net.minecraftforge.common.ForgeConfigSpec.ValueSpec reglage = MedicalConfig.SPEC.getSpec().get("medical.firstAidCeiling");
        assertEquals(0.5, reglage.getDefault(), "clé firstAidCeiling, défaut 0,5");
        float plafond = MedicalConfig.firstAidCap();
        assertEquals(2f, CareRules.healed(1f, 4, 8f, plafond, CareLevel.FIRST_AID), EPS, "un bandage s'arrête à la moitié");
        assertEquals(2f, CareRules.healed(1.5f, 4, 2f, plafond, CareLevel.FIRST_AID), EPS, "1,5 + 2 : plafonné à 2");
        assertEquals(2.5f, CareRules.healed(2.5f, 4, 2f, plafond, CareLevel.FIRST_AID), EPS, "au-dessus : aucune baisse");
        assertTrue(CareRules.brings(1.5f, 4, 2f, plafond, CareLevel.FIRST_AID, false), "à 37 % : encore utile");
        assertFalse(CareRules.brings(2f, 4, 2f, plafond, CareLevel.FIRST_AID, false), "à la moitié : rien à rendre");
        assertEquals(4f, CareRules.healed(1f, 4, 8f, plafond, CareLevel.MEDICAL), EPS, "le médecin n'est pas plafonné");
    }

    @Test
    void unPremierSecoursSArreteAuPlafond() {
        // Partie de 4 points, plafond 50 % = 2 points.
        assertEquals(2f, CareRules.healed(1.96f, 4, 2f, 0.5f, CareLevel.FIRST_AID), EPS, "partie à 49 % : jusqu'au plafond");
        assertEquals(2f, CareRules.healed(0f, 4, 2f, 0.5f, CareLevel.FIRST_AID), EPS, "partie vide : +2 = plafond");
        assertEquals(1.5f, CareRules.healed(0.5f, 4, 1f, 0.5f, CareLevel.FIRST_AID), EPS, "sous le plafond : soin entier");
        assertEquals(2f, CareRules.healed(2f, 4, 2f, 0.5f, CareLevel.FIRST_AID), EPS, "partie à 50 % : rien de plus");
        assertEquals(4f, CareRules.healed(4f, 4, 2f, 0.5f, CareLevel.FIRST_AID), EPS, "partie à 100 % : aucune baisse");
        assertEquals(3.5f, CareRules.healed(3.5f, 4, 2f, 0.75f, CareLevel.FIRST_AID), EPS,
                "déjà au-dessus du plafond de 75 % : aucune baisse");
        assertEquals(3f, CareRules.healed(1f, 4, 4f, 0.75f, CareLevel.FIRST_AID), EPS, "plafond de 75 % : 3 points");
        assertEquals(4.5f, CareRules.healed(0f, 6, 6f, 0.75f, CareLevel.FIRST_AID), EPS, "torse de 6 : 4,5 points");
    }

    @Test
    void unSoinMedicalVaJusquAuMaximum() {
        assertEquals(4f, CareRules.healed(1f, 4, 8f, 1f, CareLevel.MEDICAL), EPS);
        assertEquals(3f, CareRules.healed(1f, 4, 2f, 1f, CareLevel.MEDICAL), EPS);
        assertEquals(4f, CareRules.healed(1f, 4, 8f, 0.5f, CareLevel.MEDICAL), EPS, "le plafond ne vaut pas pour le médecin");
        assertEquals(4f, CareRules.healed(4f, 4, 2f, 1f, CareLevel.MEDICAL), EPS, "pleine : reste pleine");
        assertEquals(2f, CareRules.healed(2f, 4, 0f, 1f, CareLevel.MEDICAL), EPS, "soin nul : rien");
    }

    @Test
    void lesValeursInvalidesSontRefusees() {
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, -1f, 0.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, Float.NaN, 0.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(Float.NaN, 4, 1f, 0.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(-1f, 4, 1f, 0.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 0, 1f, 0.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, 1f, Float.NaN, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, 1f, 0f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, 1f, 1.5f, CareLevel.FIRST_AID));
        assertThrows(IllegalArgumentException.class, () -> CareRules.healed(1f, 4, Float.POSITIVE_INFINITY, 1f,
                CareLevel.MEDICAL));
        assertThrows(NullPointerException.class, () -> CareRules.healed(1f, 4, 1f, 1f, null));
    }

    @Test
    void laToleranceDeMouvementASesBornes() {
        Vec3 depart = new Vec3(10, 64, 10);
        assertFalse(CareRules.interrupted(depart, depart, 0.5), "immobile");
        assertFalse(CareRules.interrupted(depart, depart.add(0.5, 0, 0), 0.5), "0,5 bloc : toléré");
        assertTrue(CareRules.interrupted(depart, depart.add(0.501, 0, 0), 0.5), "au-delà de 0,5 : interrompu");
        assertTrue(CareRules.interrupted(depart, depart.add(0.3, 0.3, 0.3), 0.5), "distance en trois dimensions");
        assertTrue(CareRules.interrupted(depart, new Vec3(Double.NaN, 64, 10), 0.5), "position invalide : interrompu");
        assertThrows(IllegalArgumentException.class, () -> CareRules.interrupted(depart, depart, -0.1));
        assertThrows(IllegalArgumentException.class, () -> CareRules.interrupted(depart, depart, Double.NaN));
    }

    /** Un soin de Medical Remedies (points de vie vanilla) rend la même part d'une partie de 4 points que de la vie. */
    @Test
    void laConversionDesValeursDeMedicalRemedies() {
        assertEquals(2.4f, CareRules.fromVanilla(12f), EPS, "bandages : 12 de 20 → 60 % d'une partie de 4");
        assertEquals(4f, CareRules.fromVanilla(20f), EPS, "vie pleine → partie pleine");
        assertEquals(0f, CareRules.fromVanilla(0f), EPS);
        assertThrows(IllegalArgumentException.class, () -> CareRules.fromVanilla(-1f));
    }

    /**
     * Tâche 4 : un soin apporte-t-il quelque chose à cette partie ? Même règle pour le refus du serveur ({@code no_need})
     * et pour la partie grisée de l'écran : la partie monte, ou l'objet donne ou retire un effet.
     */
    @Test
    void unSoinApporteQuelqueChoseOuNon() {
        assertTrue(CareRules.brings(1f, 4, 2f, 0.75f, CareLevel.FIRST_AID, false), "sous le plafond : la partie monte");
        assertFalse(CareRules.brings(3f, 4, 2f, 0.75f, CareLevel.FIRST_AID, false), "au plafond de 75 % : rien");
        assertFalse(CareRules.brings(3.5f, 4, 2f, 0.75f, CareLevel.FIRST_AID, false), "au-dessus du plafond : rien");
        assertTrue(CareRules.brings(3f, 4, 2f, 1f, CareLevel.MEDICAL, false), "soin médical : jusqu'au maximum");
        assertFalse(CareRules.brings(4f, 4, 2f, 1f, CareLevel.MEDICAL, false), "pleine : rien");
        assertTrue(CareRules.brings(4f, 4, 2f, 1f, CareLevel.MEDICAL, true), "pleine, mais un effet : utile");
        assertTrue(CareRules.brings(3f, 4, 0f, 0.75f, CareLevel.FIRST_AID, true), "effet seul : utile");
        assertFalse(CareRules.brings(1f, 4, 0f, 0.75f, CareLevel.FIRST_AID, false), "ni soin ni effet : rien");
    }
}
