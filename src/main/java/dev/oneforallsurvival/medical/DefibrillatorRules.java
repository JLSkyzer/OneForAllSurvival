package dev.oneforallsurvival.medical;

/**
 * Ce qui décide d'un choc de défibrillateur (cahier du médecin, 39 ; lot M2, tâche 6). Règle pure : le serveur lui
 * donne la charge, le coût, le délai et l'état du patient, et agit selon la réponse. Un refus ne dépense rien.
 */
public final class DefibrillatorRules {

    /** Pourquoi le choc est refusé. */
    public enum Refusal { NONE, EMPTY, COOLDOWN, NOT_DOWNED }

    private DefibrillatorRules() {}

    /**
     * Le choc est-il permis ? Un patient qui n'est pas à terre passe avant tout (rien à relever, donc rien à dire
     * d'autre) ; puis la charge, puis le délai entre deux chocs.
     *
     * @param stored FE contenus dans la batterie
     * @param cost FE que coûte un choc
     * @param onCooldown vrai si le délai du dernier choc court encore
     * @param patientDowned vrai si le patient est à terre
     */
    public static Refusal canShock(int stored, int cost, boolean onCooldown, boolean patientDowned) {
        if (!patientDowned) {
            return Refusal.NOT_DOWNED;
        }
        if (stored < cost) {
            return Refusal.EMPTY;
        }
        if (onCooldown) {
            return Refusal.COOLDOWN;
        }
        return Refusal.NONE;
    }
}
