package dev.oneforallsurvival.phone.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.oneforallsurvival.phone.net.PhoneBillingRules.Regime;
import java.util.UUID;
import javax.annotation.Nullable;
import org.junit.jupiter.api.Test;

/** Qui paie l'abonnement (lot T6, tâche 2, décisions de Killian du 04/12/2026). */
class PhoneBillingRulesTest {

    private static final UUID FONDATEUR = UUID.fromString("00000000-0000-0000-0000-00000000000f");
    private static final UUID ABONNE = UUID.fromString("00000000-0000-0000-0000-00000000000a");

    private static SimCard carte(@Nullable UUID titulaire, SimCard.State etat) {
        return new SimCard(UUID.randomUUID(), "0612345678", "abcdef123456", titulaire, titulaire == null ? "" : "nom",
                etat, UUID.randomUUID(), null, 0L);
    }

    @Test
    void leRegimeSeLitAvecLeFondateurDuMoment() {
        SimCard abonne = carte(ABONNE, SimCard.State.ACTIVE);
        assertEquals(Regime.BILLED, PhoneBillingRules.regime(abonne, FONDATEUR));
        assertEquals(Regime.FOUNDER, PhoneBillingRules.regime(abonne, ABONNE), "le même, devenu fondateur");
        assertEquals(Regime.FOUNDER, PhoneBillingRules.regime(carte(FONDATEUR, SimCard.State.ACTIVE), FONDATEUR));
        assertEquals(Regime.BILLED, PhoneBillingRules.regime(carte(FONDATEUR, SimCard.State.ACTIVE), ABONNE));
        assertEquals(Regime.PREPAID, PhoneBillingRules.regime(carte(null, SimCard.State.ACTIVE), FONDATEUR));
        assertEquals(Regime.PREPAID, PhoneBillingRules.regime(carte(null, SimCard.State.ACTIVE), ABONNE));
    }

    @Test
    void seuleUneCarteActiveAbonneeEstFactureeQuandLeReseauATourne() {
        SimCard active = carte(ABONNE, SimCard.State.ACTIVE);
        assertTrue(PhoneBillingRules.bills(active, FONDATEUR, 10L, true));
        assertFalse(PhoneBillingRules.bills(carte(null, SimCard.State.ACTIVE), FONDATEUR, 10L, true), "prépayée");
        assertFalse(PhoneBillingRules.bills(active, ABONNE, 10L, true), "carte du fondateur");
        assertFalse(PhoneBillingRules.bills(carte(ABONNE, SimCard.State.SUSPENDED), FONDATEUR, 10L, true));
        assertFalse(PhoneBillingRules.bills(carte(ABONNE, SimCard.State.DEACTIVATED), FONDATEUR, 10L, true));
        assertFalse(PhoneBillingRules.bills(active, FONDATEUR, 0L, true), "tarif nul");
        assertFalse(PhoneBillingRules.bills(active, FONDATEUR, 10L, false), "réseau arrêté");
    }
}
