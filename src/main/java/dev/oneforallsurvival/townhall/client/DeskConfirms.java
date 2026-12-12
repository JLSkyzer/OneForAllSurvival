package dev.oneforallsurvival.townhall.client;

import dev.oneforallsurvival.townhall.desk.DeskAction;

/**
 * Les décisions que le bureau fait confirmer avant de les envoyer, sans rien du jeu (testé) : monter un taux, baisser un
 * plafond (des réseaux seront ramenés), changer le responsable d'un réseau (effet immédiat). Le serveur, lui, juge
 * chaque geste comme tout autre : la confirmation évite une fausse manœuvre.
 */
public final class DeskConfirms {

    private DeskConfirms() {}

    /** {@code effective} : la valeur à laquelle le changement se compare ; {@code wanted} : celle qui est saisie. */
    public static boolean needed(DeskAction action, long effective, long wanted) {
        return switch (action) {
            case SALES_TAX, POWER_TAX, PHONE_TAX, WEALTH_TAX -> wanted > effective;
            case POWER_CAP, PHONE_CAP -> wanted < effective;
            case SUPPLIER_OWNER, OPERATOR_OWNER -> true;
            default -> false;
        };
    }
}
