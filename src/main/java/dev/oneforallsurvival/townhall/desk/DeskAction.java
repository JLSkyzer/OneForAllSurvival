package dev.oneforallsurvival.townhall.desk;

/**
 * Les gestes du bureau du maire (lot M2). Chaque geste dit ce que portent {@code target}, {@code value} et {@code text}
 * dans {@link TownDesk#apply}. Tout ajout se fait <b>à la fin</b>.
 */
public enum DeskAction {
    /** Verser {@code value} cuivres du trésor au joueur nommé {@code target}. */
    PAY_PLAYER,
    /** Taux du lendemain, {@code value} en pour cent. */
    SALES_TAX,
    POWER_TAX,
    PHONE_TAX,
    WEALTH_TAX,
    /** Plafond du lendemain, {@code value} en cuivres. */
    POWER_CAP,
    PHONE_CAP,
    /** Montant du lendemain ({@code value}) du motif d'amende {@code target}. */
    FINE,
    /** Prix ou abonnement ({@code value}) du fournisseur {@code target}. */
    SUPPLIER_PRICE,
    SUPPLIER_SUBSCRIPTION,
    /** Le fournisseur {@code target} passe au joueur nommé {@code text}. */
    SUPPLIER_OWNER,
    SUPPLIER_REMOVE_ASK,
    SUPPLIER_REMOVE_CONFIRM,
    /** Tarif ({@code value}) de l'opérateur {@code target}. */
    OPERATOR_TARIFF,
    /** L'opérateur {@code target} passe au joueur nommé {@code text}. */
    OPERATOR_OWNER,
    OPERATOR_REMOVE_ASK,
    OPERATOR_REMOVE_CONFIRM,
    /** Publier l'annonce de titre {@code target} et de texte {@code text} ; seul geste sans motif. */
    ANNOUNCE,
    /** Mandat de perquisition sur les serrures du joueur nommé {@code target} (police, lot P3). */
    WARRANT_PLAYER,
    /** Mandat sur la zone {@code target} (« x z ») de rayon {@code value}. */
    WARRANT_ZONE,
    /** Annule le mandat {@code value}. */
    WARRANT_REVOKE,
    /** Un papier de plus du mandat {@code value} ; sans motif. */
    WARRANT_COPY
}
