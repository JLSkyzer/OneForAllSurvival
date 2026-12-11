package dev.oneforallsurvival.medical;

import java.util.Locale;
import java.util.Optional;

/** Les règles pures des pilules (lot M4, tâche 7) : les quatre familles utiles et la prise trop rapprochée. */
public final class PillRules {

    /** Une famille de médicaments ; le nom écrit dans les données est celui de la constante en minuscules. */
    public enum Family {
        ANTALGIC, OPIOID, ANTIBIOTIC, CORTICOID;

        static Optional<Family> named(String name) {
            for (Family family : values()) {
                if (family.id().equals(name)) {
                    return Optional.of(family);
                }
            }
            return Optional.empty();
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** La prise agit, ou ne fait rien de plus qu'une nausée. */
    public enum Outcome { EFFECT, NOTHING_NAUSEA }

    private PillRules() {}

    /**
     * Ce que fait une prise.
     *
     * @param lastTaken     temps du monde de la dernière prise qui a agi dans la même famille, négatif si aucune
     * @param now           temps du monde
     * @param repeatSeconds écart sous lequel la même famille ne fait rien de plus
     */
    public static Outcome apply(long lastTaken, long now, int repeatSeconds) {
        if (repeatSeconds < 0) {
            throw new IllegalArgumentException("écart invalide : " + repeatSeconds);
        }
        long since = now - lastTaken;
        return lastTaken >= 0 && since >= 0 && since < repeatSeconds * 20L ? Outcome.NOTHING_NAUSEA : Outcome.EFFECT;
    }
}
