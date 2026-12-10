package dev.oneforallsurvival.medical;

import ichttt.mods.firstaid.api.enums.EnumPlayerPart;
import java.util.Objects;

/**
 * Une blessure durable d'une partie du corps.
 *
 * @param part          la partie
 * @param kind          le genre
 * @param sinceGameTime le temps du monde où l'état a commencé
 * @param a             champ numérique réservé au genre (jamais négatif) ; le saignement (tâche 2), la fracture
 *                      (tâche 4) et l'infection (tâche 6) documentent ici le sens qu'ils lui donnent ; 0 par défaut
 * @param b             second champ réservé au genre, mêmes règles
 */
public record Wound(EnumPlayerPart part, WoundKind kind, long sinceGameTime, int a, int b) {

    public Wound {
        Objects.requireNonNull(part, "part");
        Objects.requireNonNull(kind, "kind");
        sinceGameTime = Math.max(0L, sinceGameTime);
        a = Math.max(0, a);
        b = Math.max(0, b);
    }

    /** Une blessure neuve, champs du genre à zéro. */
    public static Wound of(EnumPlayerPart part, WoundKind kind, long sinceGameTime) {
        return new Wound(part, kind, sinceGameTime, 0, 0);
    }
}
