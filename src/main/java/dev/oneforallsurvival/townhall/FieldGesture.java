package dev.oneforallsurvival.townhall;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * Un geste du maire (ou de l'équipe) sur le réseau d'un autre, tel que le registre public le raconte (lot maire M3).
 * Le nom est enregistré dans la ligne du registre : tout ajout se fait <b>à la fin</b>.
 */
public enum FieldGesture {
    ACCEPT_CLIENT,
    REFUSE_CLIENT,
    CUT,
    RESTORE,
    DETACH,
    PAIR_METER,
    PAIR_BREAKER,
    BREAKER_OPEN,
    BREAKER_CLOSE,
    BREAK_STATION,
    BREAK_METER,
    BREAK_BREAKER,
    BREAK_ANTENNA,
    PLACE_STATION,
    PLACE_ANTENNA,
    FOUND_SUPPLIER,
    FOUND_OPERATOR;

    /** Le geste de ce nom, ou nul s'il est inconnu de cette version. */
    @Nullable
    public static FieldGesture byName(@Nullable String name) {
        for (FieldGesture gesture : values()) {
            if (gesture.name().equals(name)) {
                return gesture;
            }
        }
        return null;
    }

    /** La fin de la clé de langue de son avis. */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Vrai : le réseau touché est un opérateur de téléphone, sinon un fournisseur d'électricité. */
    boolean phone() {
        return this == BREAK_ANTENNA || this == PLACE_ANTENNA || this == FOUND_OPERATOR;
    }

    /** Vrai : le geste dit déjà quelque chose au client connecté (pas de second message pour lui). */
    boolean tellsClient() {
        return switch (this) {
            case ACCEPT_CLIENT, REFUSE_CLIENT, CUT, RESTORE, DETACH, PAIR_METER, BREAK_METER -> true;
            default -> false;
        };
    }
}
