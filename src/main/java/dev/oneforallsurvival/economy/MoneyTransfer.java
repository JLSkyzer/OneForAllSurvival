package dev.oneforallsurvival.economy;

import java.util.Locale;

/**
 * Les mouvements d'argent entre deux personnes (ou vers le trésor) : ni création ni destruction, donc ni
 * {@link MoneySource} ni {@link MoneySink}. Chaque genre a son total dans le registre.
 */
public enum MoneyTransfer {
    /** Pièces échangées entre deux joueurs dans la fenêtre d'échange. */
    TRADE,
    /** Achat à un étal : le prix, moins la taxe, va à la caisse de l'étal. */
    STALL_SALE,
    /** Taxe sur les ventes, versée au compte du trésor. */
    SALES_TAX,
    /** Rachat par un étal : la caisse paie le joueur qui vend. */
    STALL_BUYBACK,
    /** Pièces retirées d'une caisse ou d'un compte par l'équipe. */
    STAFF_WITHDRAW,
    /** Facture payée. */
    INVOICE,
    /** Pièces versées par l'équipe dans la caisse d'un étal qui n'est pas le sien. */
    STAFF_DEPOSIT,
    /** Pièces déposées au trésor par le maire ou l'équipe. */
    TREASURY_DEPOSIT,
    /** Dépense publique : pièces retirées du trésor par le maire ou l'équipe. */
    TREASURY_SPEND,
    /** Salaire versé par le trésor à un joueur. */
    SALARY,
    /** Facture publique prélevée (inventaire, attente ou coffre-fort du débiteur) et versée à son créancier. */
    PUBLIC_BILL,
    /**
     * Taxe sur l'électricité : la part d'une facture d'électricité prélevée qui va au trésor au lieu de la caisse du
     * poste. Elle est comprise dans le {@link #PUBLIC_BILL} de la même facture (ce n'est pas un second paiement).
     */
    POWER_TAX,
    /**
     * Taxe sur le téléphone : la part d'une facture d'abonnement prélevée qui va au trésor au lieu de la caisse de
     * l'opérateur. Comprise, comme {@link #POWER_TAX}, dans le {@link #PUBLIC_BILL} de la même facture.
     */
    PHONE_TAX,
    /** Impôt sur les coffres-forts et les pièces portées (lot M2) : d'un joueur au compte du trésor. */
    WEALTH_TAX,
    /** Rachat d'un dépôt au grenier communal : du compte du trésor au déposant. */
    GRANARY_BUY;

    /** Genre de la ligne du registre pour un transfert : {@code transfer.trade}. */
    public String kind() {
        return "transfer." + name().toLowerCase(Locale.ROOT);
    }

    /** Clé de langue du nom du genre. */
    public String langKey() {
        return "economy.oneforallsurvival.kind." + kind();
    }
}
