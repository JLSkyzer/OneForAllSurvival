package dev.oneforallsurvival.medical;

import dev.oneforallsurvival.medical.InfectionRules.Stage;

/**
 * La guérison naturelle (demande de Killian du 19/12/2026 : « on peut se guérir quasiment solo, passivement ou avec
 * un item ») : ce qui s'arrête ou guérit sans médecin, par le temps, le sommeil ou la régénération lente. Règles
 * pures ; les services les appellent. Un délai de 0 coupe la règle correspondante.
 */
public final class NaturalHealingRules {

    /** Ce qu'une nuit dormie fait à une infection : la guérir, la faire retomber d'un stade, ou rien. */
    public enum SleepEffect { CURE, EASE, NONE }

    /** Délais d'arrêt des saignements : léger (secondes connecté), interne ralenti et garrot (minutes). */
    public record BleedTimes(int lightSeconds, int internalMinutes, int tourniquetMinutes) {
    }

    /** Délais de guérison d'une infection, en minutes connecté passées dans le stade. */
    public record InfectionTimes(int localMinutes, int feverMinutes, int severeMinutes) {
    }

    private NaturalHealingRules() {}

    /**
     * Le saignement s'arrête-t-il de lui-même ? Léger : après {@code lightSeconds} connecté. Interne : seulement
     * ralenti par un premier secours, après {@code internalMinutes} connecté. Grave sous garrot : après
     * {@code tourniquetMinutes} de temps du monde. Un grave sans garrot ne s'arrête jamais seul (garrot ou médecin).
     *
     * @param connectedTicks tics connectés depuis le début du saignement
     * @param worldTicks     tics du monde depuis le début du saignement
     */
    public static boolean bleedStops(WoundKind kind, boolean slowed, boolean tourniquet, long connectedTicks,
            long worldTicks, BleedTimes t) {
        if (t.lightSeconds() < 0 || t.internalMinutes() < 0 || t.tourniquetMinutes() < 0) {
            throw new IllegalArgumentException("délai négatif");
        }
        return switch (kind) {
            case BLEED_LIGHT -> !tourniquet && t.lightSeconds() > 0 && connectedTicks >= t.lightSeconds() * 20L;
            case BLEED_INTERNAL -> slowed && t.internalMinutes() > 0 && connectedTicks >= t.internalMinutes() * 1200L;
            case BLEED_SEVERE -> tourniquet && t.tourniquetMinutes() > 0 && worldTicks >= t.tourniquetMinutes() * 1200L;
            default -> throw new IllegalArgumentException("pas un saignement : " + kind);
        };
    }

    /** Raccourci du saignement léger. */
    public static boolean lightBleedStops(long connectedTicks, int seconds) {
        if (seconds < 0) {
            throw new IllegalArgumentException("délai négatif : " + seconds);
        }
        return bleedStops(WoundKind.BLEED_LIGHT, false, false, connectedTicks, 0, new BleedTimes(seconds, 0, 0));
    }

    /** Une nuit dormie : l'infection locale guérit, la fièvre et le stade grave retombent d'un stade. */
    public static SleepEffect sleepOnInfection(Stage stage, boolean enabled) {
        if (!enabled) {
            return SleepEffect.NONE;
        }
        return stage == Stage.LOCAL ? SleepEffect.CURE : SleepEffect.EASE;
    }

    /** Le stade d'après une nuit qui fait retomber l'infection. */
    public static Stage eased(Stage stage) {
        return switch (stage) {
            case SEVERE -> Stage.FEVER;
            case FEVER, LOCAL -> Stage.LOCAL;
        };
    }

    /**
     * L'infection s'efface-t-elle avec le temps ? Locale ou fiévreuse : seulement si la plaie n'est plus ouverte
     * (propre). Grave : le temps seul suffit, très lent. {@code ticksInStage} compte les tics connectés du stade.
     */
    public static boolean infectionFades(Stage stage, long ticksInStage, boolean openWound, InfectionTimes t) {
        if (t.localMinutes() < 0 || t.feverMinutes() < 0 || t.severeMinutes() < 0) {
            throw new IllegalArgumentException("délai négatif");
        }
        return switch (stage) {
            case LOCAL -> !openWound && t.localMinutes() > 0 && ticksInStage >= t.localMinutes() * 1200L;
            case FEVER -> !openWound && t.feverMinutes() > 0 && ticksInStage >= t.feverMinutes() * 1200L;
            case SEVERE -> t.severeMinutes() > 0 && ticksInStage >= t.severeMinutes() * 1200L;
        };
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

    /** La vie d'une partie après un pas de régénération : jamais au-dessus du maximum. */
    public static float regenerated(float current, int max, float points) {
        if (!(current >= 0f) || !(points >= 0f) || max <= 0) {
            throw new IllegalArgumentException("partie invalide : " + current + ", " + max + ", " + points);
        }
        return Math.min(max, current + points);
    }
}
