package dev.oneforallsurvival.medical;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.medical.InfectionRules.Stage;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Locale;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;

/**
 * La guérison naturelle (demande de Killian du 19/12/2026) : le saignement léger s'arrête seul, la régénération lente
 * est plafonnée à la moitié de chaque partie, l'infection et le saignement grave ou interne exigent un médecin. Règles
 * pures.
 */
class NaturalHealingRulesTest {

    private static final long ENORME = 100_000_000L;

    @Test
    void unSaignementLegerSArreteApresSonDelaiEtPasAvant() {
        assertFalse(NaturalHealingRules.lightBleedStops(0, 150));
        assertFalse(NaturalHealingRules.lightBleedStops(150 * 20 - 1, 150), "une seconde de moins : il coule encore");
        assertTrue(NaturalHealingRules.lightBleedStops(150 * 20, 150));
        assertTrue(NaturalHealingRules.lightBleedStops(150 * 20 + 7, 150));
    }

    @Test
    void zeroDesactiveLArretDuSaignementLegerEtUnDelaiNegatifEstRefuse() {
        assertFalse(NaturalHealingRules.lightBleedStops(1_000_000, 0));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.lightBleedStops(1, -1));
        assertThrows(IllegalArgumentException.class,
                () -> NaturalHealingRules.bleedStops(WoundKind.BLEED_LIGHT, 1, -1));
    }

    @Test
    void leSaignementLegerSArreteSeulParLeGenreDeBlessure() {
        assertTrue(NaturalHealingRules.bleedStops(WoundKind.BLEED_LIGHT, 150 * 20, 150));
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_LIGHT, 150 * 20 - 1, 150));
    }

    @Test
    void leSaignementGraveNeSArretteJamaisSeulMemeApresUnTempsEnorme() {
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_SEVERE, ENORME, 150),
                "grave : seul le médecin le ferme (le garrot le retient, la plaie reste)");
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_SEVERE, Long.MAX_VALUE / 40, 3600));
    }

    @Test
    void leSaignementInterneNeSArretteJamaisSeulMemeApresUnTempsEnorme() {
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, ENORME, 150),
                "interne : jamais seul, même ralenti par un premier secours");
        assertFalse(NaturalHealingRules.bleedStops(WoundKind.BLEED_INTERNAL, Long.MAX_VALUE / 40, 3600));
    }

    @Test
    void cePasEstPasUnSaignementEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.bleedStops(WoundKind.FRACTURE, 1, 150));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.bleedStops(WoundKind.INFECTION, 1, 150));
    }

    /** L'infection ne guérit seule à aucun stade : ni par le temps ni par une nuit ; rien dans les règles ne le permet. */
    @Test
    void uneInfectionNeGueritJamaisSeuleAAucunStade() {
        InfectionRules.Config config = new InfectionRules.Config(0.1, 2, 2, 24_000, 24_000, 3, 600);
        for (Stage depart : Stage.values()) {
            InfectionRules.State etat = new InfectionRules.State(depart, 0, 0, 0);
            for (int i = 0; i < 200_000; i++) {
                etat = InfectionRules.tick(etat, config);
            }
            assertEquals(Stage.SEVERE, etat.stage(), "depuis " + depart + " : le temps ne fait qu'aggraver");
        }
        for (Stage stade : Stage.values()) {
            InfectionRules.State etat = new InfectionRules.State(stade, Integer.MAX_VALUE - 5, 0, 0);
            assertNotNull(InfectionRules.tick(etat, config), "un compte énorme ne guérit pas");
        }
        boolean regleDeGuerisonNaturelle = Arrays.stream(NaturalHealingRules.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers()) || !Modifier.isPrivate(m.getModifiers()))
                .map(m -> m.getName().toLowerCase(Locale.ROOT))
                .anyMatch(n -> n.contains("infection") || n.contains("sleep") || n.contains("eased"));
        assertFalse(regleDeGuerisonNaturelle, "plus aucune règle d'infection ni de sommeil dans les règles naturelles");
        assertTrue(Arrays.stream(NaturalHealingRules.class.getDeclaredClasses()).noneMatch(
                c -> c.getSimpleName().contains("Infection") || c.getSimpleName().contains("Sleep")),
                "ni type de délais d'infection, ni effet de sommeil");
    }

    @Test
    void laRegenerationNeDepassePasLaMoitieDeLaPartie() {
        assertEquals(2f, NaturalHealingRules.regenCap(4, 0.5), 1e-6f, "une partie à 4 points : 2 au plus");
        assertEquals(2f, NaturalHealingRules.regenerated(1.5f, 4, 0.5f, 0.5), 1e-6f, "1,5 + 0,5 = 2 : pile le plafond");
        assertEquals(2f, NaturalHealingRules.regenerated(1.8f, 4, 0.5f, 0.5), 1e-6f, "1,8 + 0,5 : arrêtée à 2");
        assertEquals(2f, NaturalHealingRules.regenerated(2f, 4, 0.5f, 0.5), 1e-6f, "au plafond : ne monte plus");
        assertTrue(NaturalHealingRules.atRegenCap(2f, 4, 0.5));
        assertFalse(NaturalHealingRules.atRegenCap(1.99f, 4, 0.5));
    }

    @Test
    void uneAuDessusDuPlafondNEstPasAbaisseElleNeMontePlus() {
        assertEquals(3f, NaturalHealingRules.regenerated(3f, 4, 0.5f, 0.5), 1e-6f, "un lit d'hôpital l'a montée : elle reste");
        assertEquals(3.9f, NaturalHealingRules.regenerated(3.9f, 4, 0.5f, 0.5), 1e-6f);
        assertTrue(NaturalHealingRules.atRegenCap(3f, 4, 0.5));
    }

    @Test
    void uneFractionDeUnNeMetPlusDePlafondEtLaFractionSuitLeMaximum() {
        assertEquals(4f, NaturalHealingRules.regenCap(4, 1.0), 1e-6f);
        assertEquals(4f, NaturalHealingRules.regenerated(3.9f, 4, 0.5f, 1.0), 1e-6f, "1,0 : jusqu'au maximum");
        assertEquals(1f, NaturalHealingRules.regenCap(4, 0.25), 1e-6f);
        assertEquals(3f, NaturalHealingRules.regenCap(6, 0.5), 1e-6f, "le plafond suit le maximum de la partie");
        assertEquals(0.2f, NaturalHealingRules.regenCap(4, 0.05), 1e-6f);
    }

    @Test
    void laFractionDuPlafondEstBornee() {
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.regenCap(4, 0.0));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.regenCap(4, 1.01));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.regenCap(4, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> NaturalHealingRules.regenCap(0, 0.5));
    }

    @Test
    void laRegenerationEstLenteEveilleeEtPlusRapideAuLit() {
        assertEquals(900, NaturalHealingRules.regenInterval(45, false, 3));
        assertEquals(300, NaturalHealingRules.regenInterval(45, true, 3));
        assertEquals(-1, NaturalHealingRules.regenInterval(0, true, 3), "0 : coupée");
        assertTrue(NaturalHealingRules.mayRegenerate(400, 20, 18, 6));
        assertFalse(NaturalHealingRules.mayRegenerate(399, 20, 18, 6), "un coup récent suspend la régénération");
        assertFalse(NaturalHealingRules.mayRegenerate(4000, 20, 5, 6), "le ventre vide aussi");
        assertEquals(3f, NaturalHealingRules.regenerated(2.5f, 4, 0.5f, 1.0), 1e-6f);
    }

    /** La configuration : la nouvelle clé existe (0,5 ; 0,05 à 1,0), les six clés sans objet ont disparu. */
    @Test
    void laConfigurationPorteLePlafondEtNePorteQueLesClesUtiles() {
        ForgeConfigSpec.ValueSpec plafond = MedicalConfig.SPEC.getSpec().get("natural.regenCapFraction");
        assertNotNull(plafond, "natural.regenCapFraction");
        assertEquals(0.5, plafond.getDefault());
        assertTrue(plafond.test(0.05) && plafond.test(1.0) && plafond.test(0.5));
        assertFalse(plafond.test(0.04));
        assertFalse(plafond.test(1.01));
        assertFalse(plafond.test(0.0));
        assertFalse(plafond.test(1.5));
        for (String cle : new String[] {"bleedInternalNaturalMinutes", "tourniquetNaturalMinutes", "infectionSleepCures",
                "infectionLocalNaturalMinutes", "infectionFeverNaturalMinutes", "infectionSevereNaturalMinutes"}) {
            assertNull(MedicalConfig.SPEC.getSpec().get("natural." + cle), "clé supprimée : " + cle);
        }
        assertNotNull(MedicalConfig.SPEC.getSpec().get("natural.bleedLightNaturalSeconds"));
        ForgeConfigSpec.ValueSpec leger = MedicalConfig.SPEC.getSpec().get("natural.bleedLightNaturalSeconds");
        assertEquals(150, leger.getDefault());
        assertNotNull(MedicalConfig.SPEC.getSpec().get("natural.fractureSleepBonusMinutes"));
    }
}
