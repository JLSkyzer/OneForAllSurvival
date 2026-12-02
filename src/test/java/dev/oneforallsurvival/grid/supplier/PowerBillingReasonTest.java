package dev.oneforallsurvival.grid.supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Le motif de la taxe d'électricité au registre du trésor est lu par l'équipe : accents français (il s'écrivait « electricite »). */
class PowerBillingReasonTest {

    @Test
    void laTaxeDElectriciteDitElectriciteAvecSesAccents() {
        assertEquals("taxe sur l'électricité, facture 1a2b3c4d (Lagon)",
                PowerBilling.treasuryTaxReason("1a2b3c4d", "Lagon"));
    }
}
