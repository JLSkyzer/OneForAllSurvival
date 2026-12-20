package dev.oneforallsurvival.medical;

/**
 * La guérison naturelle (demandes de Killian du 19/12/2026, précisées le même jour) : ce qui guérit sans médecin.
 * Seuls le saignement léger (il s'arrête seul), les fractures (elles se ressoudent, voir {@link ConsolidationRules}) et
 * la régénération lente, plafonnée à une fraction du maximum de chaque partie, guérissent seuls. L'infection (à aucun
 * stade, ni par le temps ni par une nuit dormie) et le saignement grave ou interne ne s'arrêtent jamais seuls : il
 * faut un médecin ou un traitement. Règles pures ; les services les appellent. Un délai de 0 coupe la règle.
 */
public final class NaturalHealingRules {

    private NaturalHealingRules() {}

    /**
     * Le saignement s'arrête-t-il de lui-même ? Seul le saignement léger : après {@code lightSeconds} secondes
     * connecté. Le grave (même sous garrot, qui le retient sans refermer la plaie) et l'interne (même ralenti par un
     * premier secours) ne s'arrêtent jamais seuls.
     *
     * @param connectedTicks tics connectés depuis le début du saignement
     */
    public static boolean bleedStops(WoundKind kind, long connectedTicks, int lightSeconds) {
        if (kind.family() != WoundKind.Family.BLEEDING) {
            throw new IllegalArgumentException("pas un saignement : " + kind);
        }
        if (lightSeconds < 0) {
            throw new IllegalArgumentException("délai négatif : " + lightSeconds);
        }
        return kind == WoundKind.BLEED_LIGHT && lightSeconds > 0 && connectedTicks >= lightSeconds * 20L;
    }

    /** Raccourci du saignement léger. */
    public static boolean lightBleedStops(long connectedTicks, int seconds) {
        return bleedStops(WoundKind.BLEED_LIGHT, connectedTicks, seconds);
    }

    /**
     * La régénération lente : tics entre deux pas, plus courts au lit (endormi ou allongé). 0 seconde : coupée
     * (-1).
     */
    public static int regenInterval(int seconds, boolean resting, int restFactor) {
        if (seconds < 0 || restFactor < 1) {
            throw new IllegalArgumentException("réglage invalide : " + seconds + ", " + restFactor);
        }
        if (seconds == 0) {
            return -1;
        }
        return Math.max(1, seconds * 20 / (resting ? restFactor : 1));
    }

    /** La régénération est-elle permise : pas de coup récent, assez mangé. */
    public static boolean mayRegenerate(long ticksSinceDamage, int pauseSeconds, int foodLevel, int minFood) {
        return ticksSinceDamage >= pauseSeconds * 20L && foodLevel >= minFood;
    }

    /**
     * Le plafond de la régénération lente : {@code max * fraction} points (une partie à 4 points, 0,5 : 2 points).
     * La fraction va de 0 (exclu) à 1 ; 1 = pas de plafond avant le maximum.
     */
    public static float regenCap(int max, double fraction) {
        if (max <= 0 || !(fraction > 0.0 && fraction <= 1.0)) {
            throw new IllegalArgumentException("plafond invalide : " + max + ", " + fraction);
        }
        return (float) (max * fraction);
    }

    /** La partie a-t-elle atteint (ou dépassé) son plafond de régénération ? Elle ne monte alors plus d'elle-même. */
    public static boolean atRegenCap(float current, int max, double fraction) {
        return current >= regenCap(max, fraction);
    }

    /**
     * La vie d'une partie après un pas de régénération : jamais au-dessus du plafond. Une partie déjà au-dessus (lit
     * d'hôpital, objet de soin) n'est pas abaissée : elle ne monte simplement plus.
     */
    public static float regenerated(float current, int max, float points, double fraction) {
        if (!(current >= 0f) || !(points >= 0f)) {
            throw new IllegalArgumentException("partie invalide : " + current + ", " + max + ", " + points);
        }
        float cap = regenCap(max, fraction);
        return current >= cap ? current : Math.min(cap, current + points);
    }
}
