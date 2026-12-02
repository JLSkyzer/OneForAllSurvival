package dev.oneforallsurvival.economy.stall;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Les motifs des taxes versées au trésor sont lus par l'équipe et le maire : français, avec leurs accents (ils
 * s'écrivait « etal »).
 */
class TreasuryTaxReasonTest {

    @Test
    void laTaxeDeVenteDitEtalAvecSonAccent() {
        assertEquals("taxe sur la vente à un étal", StallTrade.TAX_REASON);
    }
}
