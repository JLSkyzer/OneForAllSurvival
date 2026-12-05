package dev.oneforallsurvival.phone.net;

import java.util.UUID;

/**
 * Les règles pures de l'abonnement (lot T6, tâche 2) : quel régime a une carte, et faut-il la facturer à une clôture.
 * Rien n'est figé sur la carte : le régime se lit avec le fondateur en vigueur à l'instant de la clôture.
 */
public final class PhoneBillingRules {

    /** Facturée à son titulaire, prépayée (SIM sans nom), ou gratuite (carte du fondateur de son opérateur). */
    public enum Regime { BILLED, PREPAID, FOUNDER }

    private PhoneBillingRules() {}

    public static Regime regime(SimCard card, UUID currentFounder) {
        if (card.holder() == null) {
            return Regime.PREPAID;
        }
        return card.holder().equals(currentFounder) ? Regime.FOUNDER : Regime.BILLED;
    }

    /**
     * Faut-il émettre à cette clôture la facture du jour de cette carte ? Seulement pour une carte {@code BILLED} et
     * active, à un tarif non nul, un jour où le réseau de son opérateur a tourné.
     */
    public static boolean bills(SimCard card, UUID currentFounder, long tariff, boolean networkRan) {
        return networkRan && tariff > 0L && card.state() == SimCard.State.ACTIVE
                && regime(card, currentFounder) == Regime.BILLED;
    }
}
