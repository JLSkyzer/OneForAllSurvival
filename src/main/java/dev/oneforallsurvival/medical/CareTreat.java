package dev.oneforallsurvival.medical;

import java.util.Locale;
import java.util.Optional;

/**
 * Ce qu'un objet de soin traite parmi les blessures durables (champ {@code treats} de {@code medical_items}, lot M4) :
 * le nom écrit dans les données est celui de la constante en minuscules.
 */
public enum CareTreat {
    BLEED_LIGHT,
    BLEED_SEVERE,
    TOURNIQUET,
    FRACTURE_SPLINT,
    FRACTURE_CAST;

    static Optional<CareTreat> named(String name) {
        for (CareTreat treat : values()) {
            if (treat.name().toLowerCase(Locale.ROOT).equals(name)) {
                return Optional.of(treat);
            }
        }
        return Optional.empty();
    }
}
