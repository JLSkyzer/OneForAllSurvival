package dev.oneforallsurvival.medical;

import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/** Qui tire d'un support de potions un objet réservé au médecin. Règle pure. */
public final class BrewingRules {

    private BrewingRules() {}

    /**
     * Un résultat non réservé sort pour tout le monde ; un résultat réservé seulement si le dernier joueur à avoir ouvert
     * le support est médecin. Un support jamais ouvert (rempli par des entonnoirs) ne le produit pas.
     */
    public static boolean mayBrew(@Nullable UUID lastOpener, boolean resultReserved, Predicate<UUID> isDoctor) {
        return !resultReserved || (lastOpener != null && isDoctor.test(lastOpener));
    }
}
