package dev.oneforallsurvival.townhall;

import javax.annotation.Nullable;

/**
 * Ce qu'une ligne du registre public raconte. Sauvegardé par nom : tout ajout se fait <b>à la fin</b> ; une ligne
 * écrite par une version plus récente, au nom inconnu, est gardée avec son nom brut ({@link TownRecord.Entry#subject()}
 * est une chaîne), jamais perdue.
 */
public enum RecordSubject {
    SALES_TAX,
    POWER_TAX,
    PHONE_TAX,
    POWER_CAP,
    PHONE_CAP,
    POWER_PRICE,
    POWER_SUBSCRIPTION,
    PHONE_TARIFF,
    POWER_OWNER,
    PHONE_OWNER,
    POWER_REMOVE,
    PHONE_REMOVE,
    TREASURY_SPEND,
    TREASURY_INJECT,
    TREASURY_TAKE,
    MAYOR_APPOINTED,
    MAYOR_REMOVED,
    ANNOUNCEMENT,
    CORRECTION,
    WEALTH_TAX,
    FINE_SCALE,
    FIELD_ACTION,
    /** Mandat de perquisition délivré ; {@code before} vaut « zone » ou « player », le montant est son numéro. */
    WARRANT,
    WARRANT_REVOKED,
    /** Prix de rachat du grenier : la cible est l'objet, le montant la quantité voulue. */
    GRANARY_PRICE;

    /** Le sujet de ce nom, ou nul s'il est inconnu de cette version. */
    @Nullable
    public static RecordSubject byName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        for (RecordSubject subject : values()) {
            if (subject.name().equals(name)) {
                return subject;
            }
        }
        return null;
    }
}
